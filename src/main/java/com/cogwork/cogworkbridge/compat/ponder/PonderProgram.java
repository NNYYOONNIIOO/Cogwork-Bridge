package com.cogwork.cogworkbridge.compat.ponder;

import com.google.common.collect.ImmutableSet;
import com.cogwork.cogworkbridge.CogworkBridge;
import com.google.gson.*;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.*;
import net.createmod.ponder.api.element.*;
import net.createmod.ponder.foundation.PonderSchematic;
import net.createmod.ponder.foundation.ui.DetachedPonderWorld;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;

/** Executes the compiled upstream scene DSL against Ponder's native, resettable timeline. */
final class PonderProgram {
    final SceneBuilder scene;
    final SceneBuildingUtil util;
    final PonderValues values;
    final String name;
    final String registeredId;
    final Map<Integer, Object> links = new HashMap<>();
    final Set<String> unsupported = new LinkedHashSet<>();
    private final DetachedPonderWorld preview = new DetachedPonderWorld();
    private final PonderSchematic schematic;
    private final Map<BlockPos, NBTTagCompound> recordedTiles = new HashMap<>();
    private final NavigableMap<Integer, List<Runnable>> timeline = new TreeMap<>();
    private final Map<BlockPos, Integer> pressStarts = new HashMap<>();
    private int cursor;
    String sceneId;
    BlockPos editingPos;
    int duration;
    private int textIndex = 1;
    PonderProgram(SceneBuilder scene, SceneBuildingUtil util, String name, String registeredId) {
        this.scene = scene; this.util = util; this.name = name; this.registeredId = registeredId; values = new PonderValues(this);
        schematic = scene.getScene().getSchematic();
        preview.setBlocks(schematic.getBlocks(), schematic.getBlockEntityNbtCopies());
    }
    void build(JsonObject program) {
        sceneId = program.get("id").getAsString();
        duration = program.get("duration").getAsInt();
        for (JsonElement element : program.getAsJsonArray("actions")) {
            JsonObject action = element.getAsJsonObject();
            int tick = action.get("at").getAsInt();
            advanceTo(tick);
            try {
                String group = action.get("group").getAsString(), op = action.get("op").getAsString();
                // Upstream may mark completion before its final idle/animation. Legacy's
                // instruction stops ticking immediately, so finish only at the resolved end.
                if (group.equals("scene") && op.equals("markAsFinished")) continue;
                Object[] args = values.arguments(action.getAsJsonArray("args"));
                Object result;
                if (group.equals("world") && PonderInstructions.handles(op)) result = PonderInstructions.world(this, op, args);
                else if (group.equals("effects") && PonderInstructions.handlesEffect(op)) result = PonderInstructions.effect(this, op, args);
                else if (group.equals("special") && PonderInstructions.handlesSpecial(op)) result = PonderInstructions.special(this, op, args);
                else {
                    Object target;
                    switch (group) {
                        case "world":
                            target = scene.world();
                            break;
                        case "effects":
                            target = scene.effects();
                            break;
                        case "overlay":
                            target = scene.overlay();
                            break;
                        case "special":
                            target = scene.special();
                            break;
                        case "debug":
                            target = scene.debug();
                            break;
                        default:
                            target = scene;
                            break;
                    }
                    if (op.equals("title")) {
                        args[0] = registeredId;
                        args[1] = PonderText.get("create.ponder." + sceneId + ".header", String.valueOf(args[1]));
                    }
                    result = invoke(target, op, args);
                    if (group.equals("world")) synchronizeBlocks(op, args);
                }
                if (action.has("result")) links.put(action.get("result").getAsInt(), result);
                if (group.equals("world") && ImmutableSet.of("setBlock", "setBlocks", "replaceBlocks").contains(op)) {
                    JsonElement raw = action.getAsJsonArray("args").get(1);
                    if (raw.isJsonObject() && raw.getAsJsonObject().has("properties")) {
                        JsonObject properties = raw.getAsJsonObject().getAsJsonObject("properties");
                        run("visual state", () -> tiles(args[0], tile -> properties.entrySet().forEach(e ->
                                PonderData.visualProperty(this, tile, e.getKey(), values.value(e.getValue())))));
                    }
                }
                if (action.has("chain")) for (JsonElement entry : action.getAsJsonArray("chain")) {
                    JsonArray chain = entry.getAsJsonArray();
                    String method = chain.get(0).getAsString();
                    if ("showing".equals(method) && result instanceof InputElementBuilder) {
                        unsupported("overlay.showing", "Native Ponder does not draw custom alpha input icons");
                        continue;
                    }
                    Object[] arguments = values.arguments(chain.get(1).getAsJsonArray());
                    if (method.equals("text") && arguments.length > 0) arguments[0] = PonderText.get(
                            "create.ponder." + sceneId + ".text_" + textIndex++, String.valueOf(arguments[0]));
                    // Upstream shared strings remain in the original resource namespace.
                    Object keyCandidate;
                    if (method.equals("sharedText") && arguments.length > 0 && (keyCandidate = arguments[0]) instanceof String)
                        {
                            String key = (String) keyCandidate;
                            arguments[0] = key.contains(":") ? key.replace("create:", "cogworkbridge:") : key;
                        }
                    invoke(result, method, arguments);
                }
            } catch (RuntimeException failure) { report(action.get("group").getAsString() + "." + action.get("op").getAsString(), failure); }
        }
        advanceTo(timeline.isEmpty() ? duration : Math.max(duration, timeline.lastKey()));
        if (!unsupported.isEmpty()) {
            scene.overlay().showText(120).colored(PonderPalette.RED).independent(0)
                    .text(PonderText.get("cogworkbridge.ponder.incomplete", "Some demonstration operations are not supported in this version.")
                            + " [" + String.join(", ", unsupported) + "]");
            scene.idle(120);
        }
        scene.markAsFinished();
    }
    private void advanceTo(int tick) {
        while (!timeline.isEmpty() && timeline.firstKey() <= tick) {
            Map.Entry<Integer, List<Runnable>> next = timeline.pollFirstEntry();
            idleTo(next.getKey());
            for (Runnable event : next.getValue()) run("press preview", event);
        }
        idleTo(tick);
    }
    private void idleTo(int tick) {
        if (tick > cursor) { scene.idle(tick - cursor); cursor = tick; }
    }
    /** Record one fixed press cycle without ticking Cogwork's tile or touching a live world. */
    void press(TileEntity tile, boolean worldMode) {
        BlockPos pos = tile.getPos();
        int start = cursor;
        pressStarts.put(pos, start);
        mutate(tile, nbt -> {
            nbt.setBoolean("PressRunning", true);
            nbt.setBoolean("PressWorld", worldMode);
            nbt.setFloat("PressProgress", 0);
        });
        // Scripted particle cues arrive 30 ticks into a stroke; reach the lowest pose there.
        int cycle = 60;
        for (int offset = 3; offset <= cycle; offset += 3) {
            final int elapsed = offset;
            timeline.computeIfAbsent(start + elapsed, ignored -> new ArrayList<>()).add(() -> {
                if (!Objects.equals(pressStarts.get(pos), start) || world().getTileEntity(pos) != tile) return;
                mutate(tile, nbt -> {
                    nbt.setFloat("PressProgress", elapsed == cycle ? 0 : 2000F * elapsed / cycle);
                    nbt.setBoolean("PressRunning", elapsed != cycle);
                });
            });
        }
    }
    void report(String operation, RuntimeException failure) {
        if (unsupported.add(operation)) CogworkBridge.LOGGER.warn("Ponder {}: {}: {}", name, operation, failure.toString());
    }
    void run(String operation, Runnable action) {
        try { action.run(); }
        catch (RuntimeException failure) { report(operation, failure); }
    }
    void unsupported(String operation, String detail) {
        report(operation, new UnsupportedOperationException(detail));
    }
    // Keep stock calls on a Minecraft owner so ForgeGradle can reobfuscate them.
    World world() { return preview; }
    void setBlock(BlockPos pos, IBlockState state) {
        scene.world().setBlock(pos, state, false);
        previewBlock(pos, state, null);
    }
    private void previewBlock(BlockPos pos, IBlockState state, NBTTagCompound nbt) {
        if (world().getBlockState(pos) != state || nbt != null) {
            IBlockState before = world().getBlockState(pos);
            if (nbt == null && before.getBlock() == state.getBlock()) {
                TileEntity tile = world().getTileEntity(pos);
                if (tile != null) nbt = tile.writeToNBT(new NBTTagCompound());
            }
            preview.putBlock(pos, state, nbt);
            recordedTiles.remove(pos);
        }
    }
    private void synchronizeBlocks(String operation, Object[] args) {
        switch (operation) {
            case "setBlock": case "setBlocks": case "replaceBlocks":
                for (BlockPos pos : selection(args[0])) previewBlock(pos, (IBlockState) args[1], null);
                break;
            case "destroyBlock":
                previewBlock((BlockPos) args[0], Blocks.AIR.getDefaultState(), null);
                break;
            case "restoreBlocks":
                for (BlockPos pos : selection(args[0])) {
                    IBlockState state = schematic.getBlocks().getOrDefault(pos, Blocks.AIR.getDefaultState());
                    preview.putBlock(pos, Blocks.AIR.getDefaultState(), null);
                    preview.putBlock(pos, state, schematic.getBlockEntityNbt(pos));
                    recordedTiles.remove(pos);
                }
                break;
            default:
                break;
        }
    }
    Selection selection(Object value) {
        if (value instanceof Selection) {
            Selection selected = (Selection) value;
            return selected;
        }
        if (value instanceof BlockPos) {
            BlockPos pos = (BlockPos) value;
            return util.select().position(pos);
        }
        throw new IllegalArgumentException("Expected selection: " + value);
    }
    void tiles(Object selected, Consumer<TileEntity> action) {
        for (BlockPos pos : selection(selected)) {
            TileEntity tile = world().getTileEntity(pos);
            if (tile != null) {
                action.accept(tile);
                if (world().getTileEntity(pos) == tile) publish(tile);
            }
        }
    }
    private void publish(TileEntity tile) {
        NBTTagCompound snapshot = tile.writeToNBT(new NBTTagCompound());
        BlockPos pos = tile.getPos();
        if (snapshot.equals(recordedTiles.get(pos))) return;
        scene.world().modifyBlockEntityNBT(util.select().position(pos), TileEntity.class, nbt -> {
            for (String key : new ArrayList<>(nbt.getKeySet())) nbt.removeTag(key);
            nbt.merge(snapshot);
        }, true);
        recordedTiles.put(pos, snapshot);
    }
    void mutate(TileEntity tile, Consumer<NBTTagCompound> action) {
        NBTTagCompound nbt = tile.writeToNBT(new NBTTagCompound());
        action.accept(nbt); PonderData.convertNested(nbt);
        PonderData.aliases(nbt, tile.getBlockType().getRegistryName().getPath());
        if (tile instanceof com.cogwork.cogworkbridge.content.logistics.arm.MechanicalArmTileEntity)
            PonderData.armPointSides(tile.getWorld(), tile.getPos(), nbt);
        tile.readFromNBT(nbt);
        publish(tile);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    Object convert(Object value, Class<?> type) {
        if (value == null) { if (type.isPrimitive()) throw new IllegalArgumentException("null primitive"); return null; }
        if (type.isInstance(value)) return value;
        if (value instanceof Number) {
            Number n = (Number) value;
            if (type == int.class || type == Integer.class) return n.intValue();
            if (type == float.class || type == Float.class) return n.floatValue();
            if (type == double.class || type == Double.class) return n.doubleValue();
            if (type == long.class || type == Long.class) return n.longValue();
            if (type == byte.class || type == Byte.class) return n.byteValue();
        }
        if ((type == boolean.class || type == Boolean.class) && value instanceof Boolean) return value;
        if (value instanceof PonderValues.Symbol) {
            PonderValues.Symbol symbol = (PonderValues.Symbol) value;
            String last = symbol.last();
            if (type == net.minecraft.item.EnumDyeColor.class && last.equalsIgnoreCase("light_gray")) return net.minecraft.item.EnumDyeColor.SILVER;
            if (type.isEnum()) return Enum.valueOf((Class) type, last.toUpperCase(Locale.ROOT));
            if (type == String.class) return last.toLowerCase(Locale.ROOT);
        }
        if (value instanceof PonderValues.Callback) {
            PonderValues.Callback callback = (PonderValues.Callback) value;
            if (type == Consumer.class) return (Consumer) v -> callback.apply(v);
            if (type == Function.class) return (Function) v -> callback.apply(v);
            if (type == UnaryOperator.class) return (UnaryOperator) v -> callback.apply(v);
            if (type == Supplier.class) return (Supplier) () -> callback.apply();
        }
        if (value instanceof PonderValues.Construct && ((PonderValues.Construct) value).name().equals("methodref")) {
            PonderValues.Construct reference = (PonderValues.Construct) value;
            if (type == Consumer.class) return (Consumer) v -> values.methodReference(reference, v);
            if (type == Supplier.class) return (Supplier) () -> values.methodReference(reference);
        }
        if (value instanceof String) {
            String string = (String) value;
            if (type == net.minecraft.util.ResourceLocation.class) return new net.minecraft.util.ResourceLocation(string);
            if (type.isEnum()) return Enum.valueOf((Class) type, string.toUpperCase(Locale.ROOT));
        }
        if (type == String.class) return String.valueOf(value);
        if (type == BlockPos.class && value instanceof Vec3d) {
            Vec3d vec = (Vec3d) value;
            return new BlockPos(vec);
        }
        if (type == Vec3d.class && value instanceof Vec3i) {
            Vec3i pos = (Vec3i) value;
            return new Vec3d(pos.getX(), pos.getY(), pos.getZ());
        }
        if (type == Vec3i.class && value instanceof Vec3d) {
            Vec3d vec = (Vec3d) value;
            return new BlockPos(vec);
        }
        throw new IllegalArgumentException("Cannot convert " + value + " to " + type.getSimpleName());
    }
    Object invoke(Object target, String method, Object... args) {
        if (target == null) throw new IllegalArgumentException("No target for " + method);
        List<Method> methods = new ArrayList<>(Arrays.asList(target.getClass().getMethods()));
        methods.sort(Comparator.comparing(Method::isVarArgs));
        for (Method candidate : methods) {
            if (!candidate.getName().equals(method)) continue;
            Class<?>[] types = candidate.getParameterTypes();
            int fixed = candidate.isVarArgs() ? types.length - 1 : types.length;
            if (args.length < fixed || !candidate.isVarArgs() && args.length != fixed) continue;
            Object[] converted = new Object[types.length];
            try {
                for (int i = 0; i < fixed; i++) converted[i] = convert(args[i], types[i]);
                if (candidate.isVarArgs()) {
                    Class<?> component = types[fixed].getComponentType();
                    Object array = Array.newInstance(component, args.length - fixed);
                    for (int i = fixed; i < args.length; i++) Array.set(array, i - fixed, convert(args[i], component));
                    converted[fixed] = array;
                }
            } catch (IllegalArgumentException incompatible) { continue; }
            try { candidate.setAccessible(true); return candidate.invoke(target, converted); }
            catch (InvocationTargetException e) { throw new IllegalStateException(method + ": " + e.getCause(), e.getCause()); }
            catch (ReflectiveOperationException e) { throw new IllegalStateException(method, e); }
        }
        throw new IllegalArgumentException("Unsupported call " + target.getClass().getSimpleName() + "." + method + "/" + args.length);
    }
}
