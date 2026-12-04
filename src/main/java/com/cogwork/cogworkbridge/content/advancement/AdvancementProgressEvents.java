package com.cogwork.cogworkbridge.content.advancement;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import com.cogwork.cogworkbridge.Reference;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class AdvancementProgressEvents {
    private AdvancementProgressEvents() { }
    @SubscribeEvent
    public static void attach(net.minecraftforge.event.AttachCapabilitiesEvent<net.minecraft.tileentity.TileEntity> event) {
        if (event.getObject().getClass().getName().startsWith("com.cogwork.cogworkbridge."))
            event.addCapability(new ResourceLocation(Reference.MOD_ID, "advancement_owner"), new AdvancementOwnerData());
    }

    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.PlaceEvent event) {
        ResourceLocation name = event.getPlacedBlock().getBlock().getRegistryName();
        if (name != null && Reference.MOD_ID.equals(name.getNamespace()))
            AllAdvancements.registerOwner(event.getWorld(), event.getPos(), event.getPlayer());
        Block placedCandidate = event.getPlacedBlock().getBlock();
        if (placedCandidate instanceof com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelBlock) {
            com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelBlock placed = (com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelBlock) placedCandidate;
            net.minecraft.util.EnumFacing.Axis axis = placed.getAxis(event.getPlacedBlock());
            for (net.minecraft.util.EnumFacing a : net.minecraft.util.EnumFacing.VALUES) for (net.minecraft.util.EnumFacing b : net.minecraft.util.EnumFacing.VALUES) {
                if (a.getAxis() == axis || b.getAxis() == axis || a.getAxis() == b.getAxis()) continue;
                IBlockState other = event.getWorld().getBlockState(event.getPos().offset(a).offset(b));
                Block cogCandidate = other.getBlock();
                if (cogCandidate instanceof com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelBlock
                        && ((com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelBlock) cogCandidate).isLarge() != placed.isLarge() && ((com.cogwork.cogworkbridge.content.kinetics.cogwheel.CogwheelBlock) cogCandidate).getAxis(other) == axis)
                    AllAdvancements.award(event.getPlayer(), "shifting_gears");
            }
        }
    }

    @SubscribeEvent
    public static void onMount(net.minecraftforge.event.entity.EntityMountEvent event) {
        Entity playerCandidate = event.getEntityMounting();
        Entity seatCandidate;
        if (!(playerCandidate instanceof EntityPlayer) || ((EntityPlayer) playerCandidate).world.isRemote
                || !((seatCandidate = event.getEntityBeingMounted()) instanceof com.cogwork.cogworkbridge.content.decoration.SeatEntity)
                || ((com.cogwork.cogworkbridge.content.decoration.SeatEntity) seatCandidate).getBoundContraption() == null) return;
        EntityPlayer player = (EntityPlayer) playerCandidate;
        if (event.isMounting()) player.getEntityData().setTag("CogworkMountLocation", net.minecraft.nbt.NBTUtil.createPosTag(new net.minecraft.util.math.BlockPos(player)));
        else if (player.getEntityData().hasKey("CogworkMountLocation")) {
            net.minecraft.util.math.BlockPos start = net.minecraft.nbt.NBTUtil.getPosFromTag(player.getEntityData().getCompoundTag("CogworkMountLocation"));
            player.getEntityData().removeTag("CogworkMountLocation");
            if (player.getDistanceSq(start) >= 25000000D) AllAdvancements.award(player, "long_travel");
        }
    }
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.world.isRemote)
            AllAdvancements.checkPlayerEquipment(event.player);
    }
}
