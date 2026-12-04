package com.cogwork.cogworkbridge.compat.ponder;

import com.google.common.collect.ImmutableSet;
import com.cogwork.cogworkbridge.kinetic.KineticTileEntity;
import com.cogwork.cogworkbridge.content.logistics.packagebox.PackageItem;
import com.cogwork.cogworkbridge.content.display.DisplayBoardTileEntity;
import net.createmod.ponder.api.element.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.properties.IProperty;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraftforge.items.ItemStackHandler;
import java.util.*;
import static com.cogwork.cogworkbridge.compat.ponder.PonderValues.*;

/** Create-specific instructions implemented on the port's real tiles in an isolated Ponder world. */
final class PonderInstructions {
    private static final Set<String> WORLD = ImmutableSet.of(
            "setKineticSpeed", "multiplyKineticSpeed", "modifyKineticSpeed", "modifyBlockEntity", "modifyBlockEntityNBT",
            "createItemOnBelt", "createItemOnBeltLike", "removeItemsFromBelt", "stallBeltItem", "changeBeltItemTo",
            "rotateBearing", "movePulley", "moveDeployer", "animateBogey", "instructArm", "setFilterData", "setCraftingResult",
            "connectCrafterInvs", "flapFunnel", "propagatePipeChange", "toggleControls", "animateTrainStation",
            "conductorBlaze", "changeSignalState", "setDisplayBoardText", "dyeDisplayBoard", "flashDisplayLink",
            "modifyBlock", "modifyBlocks", "cycleBlockProperty", "toggleRedstonePower", "createEntity", "incrementBlockBreakingProgress",
            "modifyEntity", "modifyEntities", "modifyEntitiesInside", "showSectionAndMerge", "glueBlockOnto");
    static boolean handles(String op) { return WORLD.contains(op); }
    static boolean handlesEffect(String op) { return ImmutableSet.of("rotationDirectionIndicator", "rotationSpeedIndicator", "superGlue", "simpleParticleEmitter", "particleEmitterWithinBlockSpace").contains(op); }
    static boolean handlesSpecial(String op) { return ImmutableSet.of("createBirb", "changeBirbPose", "conductorBirb", "createCart").contains(op); }
    private static boolean accepts(Class<?> type, TileEntity tile) {
        return type.isInstance(tile) || type == com.cogwork.cogworkbridge.content.kinetics.waterwheel.WaterWheelTileEntity.class
                && tile instanceof com.cogwork.cogworkbridge.content.kinetics.waterwheel.LargeWaterWheelTileEntity;
    }
    static Object world(PonderProgram p, String op, Object[] a) {
        switch (op) {
            case "showSectionAndMerge": case "glueBlockOnto":
                p.scene.world().showSection(p.selection(a[0]), direction(a[1]));
                if (op.equals("glueBlockOnto")) effect(p, "superGlue", a);
                p.unsupported(op, "Blocks are revealed in place; the native builder cannot merge them into a moving section");
                break;
            case "incrementBlockBreakingProgress":
                p.scene.world().incrementBlockBreakingProgress(pos(a[0]));
                break;
            case "createEntity": {
                Entity entity = (Entity) ((PonderValues.Callback) a[0]).apply(p.world());
                if (entity instanceof EntityItem) {
                    return p.scene.world().createItemEntity(new Vec3d(entity.posX, entity.posY, entity.posZ),
                            new Vec3d(entity.motionX, entity.motionY, entity.motionZ), ((EntityItem) entity).getItem());
                }
                p.unsupported(op, "Native Ponder does not record arbitrary non-item entity factories");
                break;
            }
            case "modifyEntity": case "modifyEntities": case "modifyEntitiesInside":
                p.unsupported(op, "Native Ponder does not replay general entity callbacks");
                break;
            case "setKineticSpeed":
            case "multiplyKineticSpeed":
            case "modifyKineticSpeed":
                p.run(op, () -> p.tiles(a[0], tile -> {
                    if (!(tile instanceof KineticTileEntity)) return;
                    KineticTileEntity kinetic = (KineticTileEntity) tile;
                    float speed = (float) (op.equals("setKineticSpeed") ? num(a[1]) : op.equals("multiplyKineticSpeed") ? kinetic.getSpeed() * num(a[1]) : num(((PonderValues.Callback) a[1]).apply(kinetic.getSpeed())));
                    p.mutate(tile, nbt -> { nbt.setFloat("Speed", speed); nbt.setBoolean("Overstressed", false); });
                }));
                break;
            case "modifyBlockEntityNBT":
                p.run(op, () -> p.tiles(a[0], tile -> {
                    if (accepts((Class<?>) a[1], tile)) p.mutate(tile, nbt -> ((PonderValues.Callback) a[2]).apply(nbt));
                }));
                break;
            case "modifyBlockEntity":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> {
                    if (!accepts((Class<?>) a[1], tile)) return;
                    if (a[2] instanceof PonderValues.Callback) ((PonderValues.Callback) a[2]).apply(tile);
                    else if (a[2] instanceof Construct) PonderTile.methodReference(p, tile, (Construct) a[2]);
                    else throw new IllegalArgumentException("Unsupported block callback");
                }));
                break;
            case "modifyBlock":
            case "modifyBlocks":
                p.run(op, () -> {
                    for (BlockPos pos : p.selection(a[0])) {
                        IBlockState before = p.world().getBlockState(pos);
                        p.editingPos = pos;
                        try {
                            Object result = ((PonderValues.Callback) a[1]).apply(before);
                            if (!(result instanceof IBlockState)) throw new IllegalArgumentException("Block callback did not return state");
                            IBlockState state = (IBlockState) result;
                            if (state != before) p.setBlock(pos, state);
                        } finally { p.editingPos = null; }
                    }
                });
                break;
            case "cycleBlockProperty":
                p.run(op, () -> {
                    BlockPos at = pos(a[0]); IBlockState state = p.world().getBlockState(at);
                    String property = tail(String.valueOf(a[1])).toLowerCase(Locale.ROOT);
                    boolean found = false;
                    for (IProperty<?> candidate : state.getPropertyKeys()) if (candidate.getName().equals(property)) { p.setBlock(at, cycle(state, candidate)); found = true; break; }
                    if (!found) p.tiles(at, tile -> new PonderTile(p, tile).cycle(property));
                });
                break;
            case "toggleRedstonePower": {
                p.scene.world().toggleRedstonePower(p.selection(a[0]));
                p.run(op, () -> p.tiles(a[0], tile -> { PonderTile access = new PonderTile(p, tile); if (access.hasField("powered")) access.assign("powered", !truth(access.field("powered"))); }));
                break;
            }
            case "createItemOnBelt":
                p.unsupported(op, "Belt transport is approximated by a stationary preview item");
                return p.scene.world().createItemEntity(new Vec3d(pos(a[0])).add(.5, .65, .5), Vec3d.ZERO, stack(a[2]));
            case "createItemOnBeltLike":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).insert(stack(a[2]), direction(a[1]))));
                break;
            case "removeItemsFromBelt":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).clearItems()));
                p.unsupported(op, "Native Ponder cannot remove approximated belt item actors");
                break;
            case "stallBeltItem": case "changeBeltItemTo":
                p.unsupported(op, "Native Ponder does not model Create belt item state");
                break;
            case "rotateBearing":
            case "movePulley":
            case "moveDeployer":
            case "animateBogey": {
                String field;
                    switch (op) {
                        case "rotateBearing": field = "angleDegrees"; break;
                        case "movePulley": field = "cableOffset"; break;
                        case "moveDeployer": field = "renderExtension"; break;
                        default: field = "wheelAngle";
                    }
                if (num(a[2]) > 1) p.unsupported(op, "Native Ponder tile animations show the final pose only");
                p.run(op, () -> p.tiles(pos(a[0]), tile -> {
                    if (op.equals("animateBogey") && tile instanceof com.cogwork.cogworkbridge.content.trains.track.BogeyTile) {
                        com.cogwork.cogworkbridge.content.trains.track.BogeyTile bogey = (com.cogwork.cogworkbridge.content.trains.track.BogeyTile) tile;
                        bogey.animateTutorialWheels(-(float) num(a[1])); return;
                    }
                    PonderTile access = new PonderTile(p, tile);
                    if (op.equals("moveDeployer")) {
                        NBTTagCompound data = tile.getTileData();
                        float before = data.hasKey("TutorialDeployerExtension") ? data.getFloat("TutorialDeployerExtension") : (float) num(access.field(field));
                        data.setFloat("TutorialDeployerPrevious", before);
                        data.setFloat("TutorialDeployerExtension", before + (float) num(a[1]));
                        return;
                    }
                    float before = (float) num(access.field(field)), value = before + (float) num(a[1]);
                    access.assign(field, value);
                    if (op.equals("movePulley") && tile instanceof com.cogwork.cogworkbridge.content.contraptions.pulley.RopePulleyTileEntity)
                        access.assign("running", true);
                    if (op.equals("movePulley") && access.hasField("previousCableOffset")) access.assign("previousCableOffset", before);
                    if (op.equals("rotateBearing") && access.hasField("previousAngleDegrees")) access.assign("previousAngleDegrees", before);
                }));
                break;
            }
            case "instructArm":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> {
                    PonderTile access = new PonderTile(p, tile);
                    int phase = PonderTile.ordinal(String.valueOf(a[1])), target = (int) num(a[3]);
                    int before = (int) num(access.field("target"));
                    if (before >= 0) { access.assign("previousTarget", before); access.assign("startingAtRest", false); }
                    else access.assign("startingAtRest", true);
                    if (target >= 0 && phase >= 2) {
                        net.minecraft.nbt.NBTTagList points = tile.writeToNBT(new NBTTagCompound()).getTagList("Points", 10);
                        for (int i = 0; i < points.tagCount(); i++) if (!points.getCompoundTagAt(i).getBoolean("Output")) target++;
                    }
                    access.assign("held", stack(a[2]).copy()); access.assign("phase", phase);
                    access.assign("target", target); access.assign("previousProgress", 0); access.assign("progress", 0);
                }));
                break;
            case "setFilterData":
                p.run(op, () -> p.tiles(a[0], tile -> new PonderTile(p, tile).call("setFilter", a[2])));
                break;
            case "flapFunnel":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).flap(truth(a[1]))));
                break;
            case "setCraftingResult":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).assign("scriptedResult", a[1])));
                break;
            case "connectCrafterInvs":
                p.run(op, () -> {
                    p.tiles(pos(a[0]), tile -> PonderTile.connectCrafters(p, pos(a[0]), pos(a[1])));
                    p.tiles(pos(a[1]), tile -> {});
                });
                break;
            case "propagatePipeChange":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).call("onSpeedChanged", 0)));
                break;
            case "toggleControls":
                p.unsupported(op, "Native Ponder has no per-frame Cogwork render-state hook");
                break;
            case "animateTrainStation":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).assign("trainPresent", a[1])));
                break;
            case "conductorBlaze":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).assign("tutorialConductor", a[1])));
                break;
            case "changeSignalState":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).signal(String.valueOf(a[1]))));
                break;
            case "setDisplayBoardText":
            case "dyeDisplayBoard":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> {
                    if (!(tile instanceof DisplayBoardTileEntity)) return;
                    DisplayBoardTileEntity display = (DisplayBoardTileEntity) tile;
                    if (op.equals("setDisplayBoardText")) display.setManualText(String.valueOf(a[2]), (int) num(a[1]));
                    else display.setRowColor(net.minecraft.item.EnumDyeColor.valueOf(tail(String.valueOf(a[2])).toUpperCase(Locale.ROOT)), (int) num(a[1]));
                }));
                break;
            case "flashDisplayLink":
                p.run(op, () -> p.tiles(pos(a[0]), tile -> new PonderTile(p, tile).call("pulse")));
                break;
            default:
                throw new IllegalArgumentException("Missing instruction " + op);
        }
        return null;
    }
    @SuppressWarnings({"rawtypes", "unchecked"}) private static IBlockState cycle(IBlockState state, IProperty property) { return state.cycleProperty(property); }
    static Object effect(PonderProgram p, String op, Object[] args) {
        if (op.equals("simpleParticleEmitter") || op.equals("particleEmitterWithinBlockSpace")) {
            Object type = args[0];
            EnumParticleTypes particle = type instanceof Construct && ((Construct) type).name().equals("FluidParticle")
                    ? EnumParticleTypes.WATER_SPLASH : particle(String.valueOf(type));
            return op.equals("simpleParticleEmitter") ? p.scene.effects().simpleParticleEmitter(particle, vec(args[1]))
                    : p.scene.effects().particleEmitterWithinBlockSpace(particle, vec(args[1]));
        }
        BlockPos at = pos(args[0]);
        EnumParticleTypes particle = op.equals("superGlue") ? EnumParticleTypes.SLIME : EnumParticleTypes.CRIT;
        p.scene.effects().emitParticles(new Vec3d(at).add(.5, .5, .5),
                p.scene.effects().simpleParticleEmitter(particle, Vec3d.ZERO), 4, 10);
        if (!op.equals("superGlue")) p.unsupported(op, "Rotation indicators use a generic particle effect");
        return null;
    }
    static EnumParticleTypes particle(String id) {
        switch (tail(id).toLowerCase(Locale.ROOT)) {
            case "poof":
                return EnumParticleTypes.EXPLOSION_NORMAL;
            case "cloud":
                return EnumParticleTypes.CLOUD;
            case "splash":
                return EnumParticleTypes.WATER_SPLASH;
            case "bubble":
                return EnumParticleTypes.WATER_BUBBLE;
            case "item_slime":
                return EnumParticleTypes.SLIME;
            case "dust":
            case "redstone":
                return EnumParticleTypes.REDSTONE;
            case "happy_villager":
                return EnumParticleTypes.VILLAGER_HAPPY;
            case "smoke":
                return EnumParticleTypes.SMOKE_NORMAL;
            default: {
                try { return EnumParticleTypes.valueOf(tail(id).toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return EnumParticleTypes.CRIT; }
            }
        }
    }
    static Object special(PonderProgram p, String op, Object[] a) {
        if (op.equals("createBirb")) return p.scene.special().createBirb(vec(a[0]), () -> pose(p, a[1]));
        if (op.equals("changeBirbPose")) { p.scene.special().changeBirbPose((ElementLink<ParrotElement>) a[0], () -> pose(p, a[1])); return null; }
        if (op.equals("conductorBirb")) {
            p.unsupported(op, "Native Ponder has no conductor parrot accessory hook");
            return null;
        }
        if (op.equals("createCart")) {
            return p.scene.special().createCart(vec(a[0]), (float) num(a[1]), (world, x, y, z) -> {
                String description = String.valueOf(a[2]);
                return description.contains("Furnace") ? new net.minecraft.entity.item.EntityMinecartFurnace(world, x, y, z)
                        : description.contains("Chest") ? new net.minecraft.entity.item.EntityMinecartChest(world, x, y, z) : new net.minecraft.entity.item.EntityMinecartEmpty(world, x, y, z);
            });
        }
        throw new IllegalArgumentException(op);
    }
    private static ParrotPose pose(PonderProgram p, Object value) {
        if (value instanceof PonderValues.Callback) {
            PonderValues.Callback callback = (PonderValues.Callback) value;
            value = callback.apply();
        }
        if (value instanceof Construct && ((Construct) value).name().equals("methodref")) {
            Construct ref = (Construct) value;
            value = p.values.methodReference(ref);
        }
        if (value instanceof ParrotPose) {
            ParrotPose pose = (ParrotPose) value;
            return pose;
        }
        String name = String.valueOf(value);
        if (name.contains("Flappy")) p.unsupported("FlappyPose", "Using the native point-of-interest pose");
        return name.contains("Dance") ? new ParrotPose.DancePose() : new ParrotPose.FacePointOfInterestPose();
    }
    static ItemStack parcel(Object[] contents) {
        ItemStackHandler items = new ItemStackHandler(9); int slot = 0;
        Object listCandidate;
        List<Object> stacks = contents.length == 1 && (listCandidate = contents[0]) instanceof List<?> ? new ArrayList<>(((List<?>) listCandidate)) : Arrays.asList(contents);
        for (Object content : stacks) if (content instanceof ItemStack && slot < 9) {
            ItemStack stack = (ItemStack) content;
            items.setStackInSlot(slot++, stack.copy());
        }
        return PackageItem.create(items, "", new Random(1));
    }
}
