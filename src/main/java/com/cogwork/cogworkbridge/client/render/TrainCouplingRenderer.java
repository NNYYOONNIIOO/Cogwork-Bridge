package com.cogwork.cogworkbridge.client.render;

import com.cogwork.cogworkbridge.Reference;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity;
import com.cogwork.cogworkbridge.content.trains.track.RailwayCarriageEntity;
import com.cogwork.cogworkbridge.content.trains.track.TrainCoupling;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Draw one link per adjacent pair, using the same interpolated pose as the bogey meshes. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class TrainCouplingRenderer {
    private TrainCouplingRenderer() { }

    @SubscribeEvent public static void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) return;
        Map<UUID, BearingContraptionEntity> bodies = new HashMap<>();
        Map<UUID, TrainCoupling> links = new HashMap<>();
        for (Entity entity : mc.world.loadedEntityList) {
            if (entity.isDead) continue;
            if (entity instanceof BearingContraptionEntity) {
                BearingContraptionEntity body = (BearingContraptionEntity) entity;
                UUID cart = body.mountedCartId();
                if (cart != null && body.hasRailwayMotionPose() && body.hasContraptionData()) bodies.put(cart, body);
            } else if (entity instanceof RailwayCarriageEntity) {
                TrainCoupling link = ((RailwayCarriageEntity) entity).coupling();
                if (link != null) links.put(entity.getUniqueID(), link);
            }
        }
        if (links.isEmpty()) return;
        RenderManager manager = mc.getRenderManager();
        Vec3d camera = new Vec3d(manager.viewerPosX, manager.viewerPosY, manager.viewerPosZ);
        float partialTicks = event.getPartialTicks();
        float oldLightX = OpenGlHelper.lastBrightnessX, oldLightY = OpenGlHelper.lastBrightnessY;
        mc.entityRenderer.enableLightmap();
        try {
            for (Map.Entry<UUID, TrainCoupling> entry : links.entrySet()) {
                TrainCoupling link = entry.getValue();
                BearingContraptionEntity first = bodies.get(entry.getKey()), next = bodies.get(link.nextCarriage);
                if (first == null || next == null || !first.isRailwayBlockVisible(link.trailingBogey())
                        || !next.isRailwayBlockVisible(BlockPos.ORIGIN)
                        || !first.isRailwayBlockVisible(link.startAnchor()) || !next.isRailwayBlockVisible(link.endAnchor())) continue;
                Vec3d start = first.railwayBlockPointToRenderWorld(link.startAnchor(), TrainCoupling.ANCHOR_HEIGHT, partialTicks);
                Vec3d end = next.railwayBlockPointToRenderWorld(link.endAnchor(), TrainCoupling.ANCHOR_HEIGHT, partialTicks);
                if (Math.min(start.squareDistanceTo(camera), end.squareDistanceTo(camera)) <= 64D * 64D) {
                    draw(mc, start, end, camera, link.cableSegments());
                }
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            mc.entityRenderer.disableLightmap();
        }
    }

    private static void draw(Minecraft mc, Vec3d start, Vec3d end, Vec3d camera, int segments) {
        Vec3d delta = end.subtract(start);
        double length = delta.length();
        if (length < 1E-4D || length > 127D) return;
        float yaw = (float) Math.toDegrees(Math.atan2(delta.x, delta.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(start.x - camera.x, start.y - camera.y, start.z - camera.z);
            GlStateManager.rotate(yaw, 0F, 1F, 0F);
            GlStateManager.rotate(pitch, 1F, 0F, 0F);
            lightAt(mc, start);
            GlStateManager.pushMatrix();
            GlStateManager.rotate(180F, 0F, 1F, 0F);
            BogeyRenderer.part("coupling_head");
            GlStateManager.popMatrix();

            double cableLength = length - 2D * TrainCoupling.HEAD_MARGIN;
            if (cableLength > 0D) {
                GlStateManager.pushMatrix();
                double segmentLength = cableLength / segments;
                GlStateManager.translate(0D, 0D, TrainCoupling.HEAD_MARGIN + segmentLength * .5D);
                GlStateManager.scale(1D, 1D, segmentLength * 4D); // Upstream cable mesh is a quarter block long.
                for (int i = 0; i < segments; i++) {
                    BogeyRenderer.part("coupling_cable");
                    GlStateManager.translate(0D, 0D, .25D);
                }
                GlStateManager.popMatrix();
            }
            GlStateManager.translate(0D, 0D, length);
            lightAt(mc, end);
            BogeyRenderer.part("coupling_head");
        } finally {
            GlStateManager.popMatrix();
        }
    }

    private static void lightAt(Minecraft mc, Vec3d pos) {
        int light = mc.world.getCombinedLight(new BlockPos(pos), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 65535, light >>> 16);
    }
}
