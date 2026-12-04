package com.cogwork.cogworkbridge.compat.ponder;

import com.cogwork.cogworkbridge.Reference;
import com.google.gson.*;
import net.createmod.ponder.foundation.PonderSchematic;
import net.createmod.ponder.foundation.ui.DetachedPonderWorld;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.nbt.*;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Converts registered Create structures to local states; the preview never loads Create classes. */
final class UpstreamPonderStructures {
    private static final long MAX_NBT_BYTES = 64L * 1024 * 1024;
    private final Set<String> paths = new HashSet<>();
    private final Map<ResourceLocation, PonderSchematic> converted = new HashMap<>();

    UpstreamPonderStructures(JsonObject catalog) {
        for (JsonElement element : catalog.getAsJsonArray("catalog"))
            paths.add(element.getAsJsonObject().get("structure").getAsString());
    }

    synchronized void invalidate() { converted.clear(); }

    synchronized PonderSchematic load(ResourceLocation location) throws IOException {
        if (!Reference.MOD_ID.equals(location.getNamespace()) || !paths.contains(location.getPath()))
            throw new IOException("Not a registered Cogwork Ponder structure: " + location);
        PonderSchematic cached = converted.get(location);
        if (cached != null) return cached;
        PonderSchematic schematic = read(location);
        converted.put(location, schematic);
        return schematic;
    }

    private static PonderSchematic read(ResourceLocation location) throws IOException {
        ResourceLocation sourcePath = new ResourceLocation("create", "ponder/" + location.getPath() + ".nbt");
        NBTTagCompound root;
        try (IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(sourcePath);
             DataInputStream input = new DataInputStream(new GZIPInputStream(resource.getInputStream()))) {
            root = CompressedStreamTools.read(input, new NBTSizeTracker(MAX_NBT_BYTES));
        }

        BlockPos size = coordinates(root, "size");
        if (size.getX() < 1 || size.getY() < 1 || size.getZ() < 1
                || size.getX() > PonderSchematic.MAX_EXTERNAL_AXIS || size.getY() > PonderSchematic.MAX_EXTERNAL_AXIS
                || size.getZ() > PonderSchematic.MAX_EXTERNAL_AXIS)
            throw new IOException("Invalid Ponder schematic dimensions: " + size);
        NBTTagList palette = root.getTagList("palette", 10);
        NBTTagList blocks = root.getTagList("blocks", 10);
        if (blocks.tagCount() == 0 || blocks.tagCount() > PonderSchematic.MAX_BLOCKS || palette.tagCount() == 0
                || palette.tagCount() > PonderSchematic.MAX_BLOCKS)
            throw new IOException("Empty or oversized Ponder block list / palette");
        List<IBlockState> states = new ArrayList<>(palette.tagCount());
        for (int i = 0; i < palette.tagCount(); i++) {
            try { states.add(PonderData.state(palette.getCompoundTagAt(i))); }
            catch (IllegalArgumentException missing) { throw new IOException(location + ": " + missing.getMessage(), missing); }
        }
        Map<BlockPos, IBlockState> blockStates = new LinkedHashMap<>();
        List<BlockPos> positions = new ArrayList<>(blocks.tagCount());
        for (int i = 0; i < blocks.tagCount(); i++) {
            NBTTagCompound entry = blocks.getCompoundTagAt(i);
            int index = entry.getInteger("state");
            if (!entry.hasKey("state", 3) || index < 0 || index >= states.size()) throw new IOException("Invalid Ponder palette index");
            BlockPos pos = coordinates(entry, "pos");
            if (pos.getX() < 0 || pos.getY() < 0 || pos.getZ() < 0
                    || pos.getX() >= size.getX() || pos.getY() >= size.getY() || pos.getZ() >= size.getZ())
                throw new IOException("Ponder position outside schematic: " + pos + " (size " + size + ")");
            if (blockStates.put(pos, states.get(index)) != null) throw new IOException("Duplicate Ponder block at " + pos);
            positions.add(pos);
        }
        Map<BlockPos, BeltShape> beltShapes = beltShapes(blocks, palette);
        Map<BlockPos, TankShape> tankShapes = new HashMap<>();
        for (int i = 0; i < blocks.tagCount(); i++) {
            NBTTagCompound entry = blocks.getCompoundTagAt(i);
            int stateIndex = entry.getInteger("state");
            if (stateIndex < 0 || stateIndex >= palette.tagCount()) continue;
            String path = palette.getCompoundTagAt(stateIndex).getString("Name");
            if (!path.endsWith(":fluid_tank") && !path.endsWith(":creative_fluid_tank")) continue;
            NBTTagCompound source = entry.getCompoundTag("nbt");
            BlockPos local = positions.get(i);
            BlockPos controller = controllerPos(source, local);
            if (controller.equals(local)) {
                tankShapes.put(controller, new TankShape(
                        Math.max(1, source.getInteger("Size")),
                        Math.max(1, source.getInteger("Height")),
                        !source.hasKey("Window", 1) || source.getBoolean("Window")));
            }
        }
        // Supply neighbouring states to tile constructors/serializers without touching the live world.
        DetachedPonderWorld conversionWorld = new DetachedPonderWorld();
        conversionWorld.setBlocks(blockStates, Collections.emptyMap());
        Map<BlockPos, NBTTagCompound> blockEntityNbt = new LinkedHashMap<>();
        for (int i = 0; i < blocks.tagCount(); i++) {
            NBTTagCompound entry = blocks.getCompoundTagAt(i);
            int index = entry.getInteger("state");
            BlockPos pos = positions.get(i);
            NBTTagCompound tile = PonderData.tile(conversionWorld, states.get(index), pos,
                    entry.getCompoundTag("nbt"), palette.getCompoundTagAt(index).getCompoundTag("Properties"));
            if (tile != null) {
                String path = states.get(index).getBlock().getRegistryName().getPath();
                BeltShape belt = beltShapes.get(pos);
                if (belt != null) {
                    tile.setInteger("StepX", belt.step().getX());
                    tile.setInteger("StepY", belt.step().getY());
                    tile.setInteger("StepZ", belt.step().getZ());
                    tile.setInteger("Index", belt.index());
                    tile.setInteger("Length", belt.length());
                }
                if (path.equals("fluid_tank") || path.equals("creative_fluid_tank")) {
                    NBTTagCompound source = entry.getCompoundTag("nbt");
                    BlockPos controller = controllerPos(source, pos);
                    com.cogwork.cogworkbridge.content.fluids.FluidTankTileEntity.setControllerOffset(tile, controller.subtract(pos));
                    TankShape shape = tankShapes.get(controller);
                    if (shape != null) {
                        tile.setInteger("TankWidth", shape.width());
                        tile.setInteger("TankHeight", shape.height());
                        tile.setBoolean("TankWindows", shape.windows());
                    }
                }
                blockEntityNbt.put(pos, tile);
            }
        }
        // Do not round-trip legacy block states through the modern decoder (e.g. half on doors).
        // Entities in the structure file are not spawned; storyboard instructions create display actors.
        return PonderSchematic.of(size, blockStates, blockEntityNbt);
    }

    private static BlockPos coordinates(NBTTagCompound entry, String key) throws IOException {
        NBTTagList data = entry.getTagList(key, 3);
        if (data.tagCount() != 3) throw new IOException("Invalid Ponder coordinate tag: " + key);
        return new BlockPos(data.getIntAt(0), data.getIntAt(1), data.getIntAt(2));
    }

    private static final class TankShape {
        private final int width;
        private final int height;
        private final boolean windows;

        private TankShape(int width, int height, boolean windows) {
            this.width = width;
            this.height = height;
            this.windows = windows;
        }

        public int width() { return width; }
        public int height() { return height; }
        public boolean windows() { return windows; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof TankShape)) return false;
            TankShape other = (TankShape) obj;
            return width == other.width
                    && height == other.height
                    && windows == other.windows;
        }

        @Override
        public int hashCode() {
            int result = width;
            result = 31 * result + height;
            return 31 * result + Boolean.hashCode(windows);
        }

        @Override
        public String toString() {
            return "TankShape[width=" + width + ", height=" + height + ", windows=" + windows + "]";
        }
    }
    private static final class BeltMember {
        private final BlockPos pos;
        private final int index;
        private final int length;

        private BeltMember(BlockPos pos, int index, int length) {
            this.pos = pos;
            this.index = index;
            this.length = length;
        }

        public BlockPos pos() { return pos; }
        public int index() { return index; }
        public int length() { return length; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BeltMember)) return false;
            BeltMember other = (BeltMember) obj;
            return Objects.equals(pos, other.pos)
                    && index == other.index
                    && length == other.length;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(pos);
            result = 31 * result + index;
            return 31 * result + length;
        }

        @Override
        public String toString() {
            return "BeltMember[pos=" + pos + ", index=" + index + ", length=" + length + "]";
        }
    }
    private static final class BeltShape {
        private final BlockPos step;
        private final int index;
        private final int length;

        private BeltShape(BlockPos step, int index, int length) {
            this.step = step;
            this.index = index;
            this.length = length;
        }

        public BlockPos step() { return step; }
        public int index() { return index; }
        public int length() { return length; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BeltShape)) return false;
            BeltShape other = (BeltShape) obj;
            return Objects.equals(step, other.step)
                    && index == other.index
                    && length == other.length;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(step);
            result = 31 * result + index;
            return 31 * result + length;
        }

        @Override
        public String toString() {
            return "BeltShape[step=" + step + ", index=" + index + ", length=" + length + "]";
        }
    }
    private static Map<BlockPos, BeltShape> beltShapes(NBTTagList blocks, NBTTagList palette) throws IOException {
        Map<BlockPos, List<BeltMember>> chains = new HashMap<>();
        for (int i = 0; i < blocks.tagCount(); i++) {
            NBTTagCompound entry = blocks.getCompoundTagAt(i);
            int state = entry.getInteger("state");
            if (state < 0 || state >= palette.tagCount() || !palette.getCompoundTagAt(state).getString("Name").equals("create:belt")) continue;
            NBTTagCompound nbt = entry.getCompoundTag("nbt");
            if (!nbt.hasKey("Controller")) continue;
            chains.computeIfAbsent(PonderData.modernPos(nbt.getTag("Controller")), key -> new ArrayList<>()).add(
                    new BeltMember(PonderData.modernPos(entry.getTag("pos")), nbt.getInteger("Index"), Math.max(1, nbt.getInteger("Length"))));
        }
        Map<BlockPos, BeltShape> result = new HashMap<>();
        for (List<BeltMember> members : chains.values()) {
            members.sort(Comparator.comparingInt(BeltMember::index));
            BeltMember first = members.get(0);
            if (members.size() < 2) continue;
            BeltMember second = members.get(1);
            int distance = second.index() - first.index();
            BlockPos delta = second.pos().subtract(first.pos());
            if (distance <= 0 || delta.getX() % distance != 0 || delta.getY() % distance != 0 || delta.getZ() % distance != 0)
                throw new IOException("Invalid Ponder belt indices at " + first.pos());
            BlockPos step = new BlockPos(delta.getX() / distance, delta.getY() / distance, delta.getZ() / distance);
            if (step.equals(BlockPos.ORIGIN) || Math.max(Math.abs(step.getX()), Math.max(Math.abs(step.getY()), Math.abs(step.getZ()))) > 1)
                throw new IOException("Invalid Ponder belt step at " + first.pos());
            for (BeltMember member : members) {
                int index = member.index() - first.index();
                if (!member.pos().equals(first.pos().add(step.getX() * index, step.getY() * index, step.getZ() * index)))
                    throw new IOException("Inconsistent Ponder belt chain at " + member.pos());
                result.put(member.pos(), new BeltShape(step, member.index(), member.length()));
            }
        }
        return result;
    }
    private static BlockPos controllerPos(NBTTagCompound source, BlockPos local) {
        if (!source.hasKey("Controller")) return local;
        BlockPos lastKnown = source.hasKey("LastKnownPos") ? PonderData.modernPos(source.getTag("LastKnownPos")) : local;
        return local.add(PonderData.modernPos(source.getTag("Controller")).subtract(lastKnown));
    }
}
