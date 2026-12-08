package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.Reference;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity;
import com.cogwork.cogworkbridge.content.decoration.SeatEntity;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class RailwaySeatClientEvents {
    private static final List<SeatEntity> SEATS = new ArrayList<>();
    private static final List<RenderHistory> CORRECTED = new ArrayList<>();

    private RailwaySeatClientEvents() { }

    static void updateSeats(@Nullable World world) {
        SEATS.clear();
        if (world != null) SeatEntity.finishRailwaySeatUpdates(world, SEATS::add);
    }

    @SubscribeEvent
    public static void renderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            for (RenderHistory history : CORRECTED) history.restore();
            CORRECTED.clear();
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        float partialTicks = event.renderTickTime;
        double remaining = 1D - partialTicks;
        if (mc.world == null || mc.isGamePaused() || partialTicks <= 0F || remaining < 1.0E-5D) return;
        for (SeatEntity seat : SEATS) {
            if (seat.isDead || seat.world != mc.world) continue;
            BearingContraptionEntity parent = seat.getBoundContraption();
            if (parent == null || !parent.hasContraptionData() || !parent.hasRailwayMotionPose()) continue;
            Vec3d foot = parent.railwayBlockPointToRenderWorld(seat.localPosition(), 0D, partialTicks);
            for (Entity rider : seat.getPassengers()) {
                // Vanilla lerps between tick positions (a chord). A seat takes the
                // same arc as its rotating carriage. Correct both render histories
                // just for this frame, leaving gameplay positions and bounds alone.
                double x = rider.posX + (foot.x - rider.posX) / remaining;
                double y = rider.posY + (foot.y + seat.getMountedYOffset() + rider.getYOffset() - rider.posY) / remaining;
                double z = rider.posZ + (foot.z - rider.posZ) / remaining;
                if (Math.abs(x - rider.lastTickPosX) < 1.0E-6D
                        && Math.abs(y - rider.lastTickPosY) < 1.0E-6D
                        && Math.abs(z - rider.lastTickPosZ) < 1.0E-6D
                        && rider.lastTickPosX == rider.prevPosX && rider.lastTickPosY == rider.prevPosY
                        && rider.lastTickPosZ == rider.prevPosZ) continue;
                CORRECTED.add(new RenderHistory(rider));
                rider.prevPosX = rider.lastTickPosX = x;
                rider.prevPosY = rider.lastTickPosY = y;
                rider.prevPosZ = rider.lastTickPosZ = z;
            }
        }
    }

    private static final class RenderHistory {
        private final Entity rider;
        private final double x, y, z, lastX, lastY, lastZ;

        private RenderHistory(Entity rider) {
            this.rider = rider;
            x = rider.prevPosX;
            y = rider.prevPosY;
            z = rider.prevPosZ;
            lastX = rider.lastTickPosX;
            lastY = rider.lastTickPosY;
            lastZ = rider.lastTickPosZ;
        }

        private void restore() {
            rider.prevPosX = x;
            rider.prevPosY = y;
            rider.prevPosZ = z;
            rider.lastTickPosX = lastX;
            rider.lastTickPosY = lastY;
            rider.lastTickPosZ = lastZ;
        }
    }
}
