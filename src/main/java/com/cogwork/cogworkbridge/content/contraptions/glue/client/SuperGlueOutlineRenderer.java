package com.cogwork.cogworkbridge.content.contraptions.glue.client;

import com.cogwork.cogworkbridge.content.contraptions.glue.ClientGlueAreas;
import com.cogwork.cogworkbridge.content.contraptions.glue.GlueBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

import java.nio.FloatBuffer;
import java.util.List;
import java.util.Map;

/** Depth-tested textured glue overlay with solid-color edges. */
public final class SuperGlueOutlineRenderer {

    private static final ResourceLocation GLUE_TEXTURE =
            new ResourceLocation("create", "textures/special/glue.png");
    private static final float[] PASSIVE = rgb(0x4D9162);
    private static final float[] HIGHLIGHT = rgb(0x68C586);
    private static final float[] FAIL = rgb(0xC5B548);
    private static final float SELECTED_EDGE_THICKNESS = 1.0F / 16.0F;
    private static final float PASSIVE_EDGE_THICKNESS = 1.0F / 48.0F;
    private static final float SURFACE_OFFSET = 1.0F / 128.0F;
    private static final FloatBuffer COLOR_SCRATCH = BufferUtils.createFloatBuffer(16);

    private SuperGlueOutlineRenderer() {
    }

    /** Draws camera-relative cuboid edges with the same geometry as glue. */
    public static void renderFrame(AxisAlignedBB box, float red, float green, float blue,
                                   float alpha, float thickness) {
        boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        try {
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.disableCull();
            GlStateManager.depthMask(false);
            float[] color = {red, green, blue};
            drawFrameGeometry(box, color, alpha, thickness);
        } finally {
            GlStateManager.depthMask(depthMask);
            if (texture) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            if (lighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            if (cull) GlStateManager.enableCull(); else GlStateManager.disableCull();
            if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            GlStateManager.color(1, 1, 1, 1);
        }
    }

    public static void render(SuperGlueSelectionHandler handler, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!holdingGlue(mc)) {
            return;
        }
        Entity view = mc.getRenderViewEntity();
        if (view == null) {
            return;
        }
        GlueBox selection = handler.getSelectionBox();
        GlueBox confirmed = handler.getConfirmedBox();
        List<Map.Entry<Integer, GlueBox>> areas = ClientGlueAreas.snapshot();
        if (selection == null && confirmed == null && areas.isEmpty()) {
            return;
        }

        // Use the same origin as Forge's world pass. Its model-view matrix already
        // includes the eye height and any third-person camera offset.
        double ox = -(view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks);
        double oy = -(view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks);
        double oz = -(view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks);
        try (GlueRenderState state = new GlueRenderState()) {
            state.prepare(mc);
            for (Map.Entry<Integer, GlueBox> area : areas) {
                drawGlueBox(area.getValue(), ox, oy, oz,
                        PASSIVE, 0.22F, PASSIVE_EDGE_THICKNESS, 0.53F);
            }
            if (selection != null) {
                drawGlueBox(selection, ox, oy, oz,
                        HIGHLIGHT, 0.42F, SELECTED_EDGE_THICKNESS, 0.92F);
            }
            if (confirmed != null) {
                drawGlueBox(confirmed, ox, oy, oz,
                        FAIL, 0.42F, SELECTED_EDGE_THICKNESS, 0.92F);
            }
        }
    }

    /** Uses the caller's contraption transform; the box coordinates are anchor-local. */
    public static void renderContraptionFrame(List<GlueBox> boxes) {
        Minecraft mc = Minecraft.getMinecraft();
        if (boxes == null || boxes.isEmpty() || !holdingGlue(mc)) {
            return;
        }
        try (GlueRenderState state = new GlueRenderState()) {
            state.prepare(mc);
            for (GlueBox box : boxes) {
                drawGlueBox(box, 0.0D, 0.0D, 0.0D,
                        PASSIVE, 0.22F, PASSIVE_EDGE_THICKNESS, 0.53F);
            }
        }
    }

    private static boolean holdingGlue(Minecraft mc) {
        return mc.player != null
                && SuperGlueSelectionHandler.isGlue(mc.player.getHeldItemMainhand());
    }

    private static void drawGlueBox(GlueBox box, double ox, double oy, double oz,
                                    float[] color, float faceAlpha, float thickness,
                                    float frameAlpha) {
        GlStateManager.enableTexture2D();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        drawFaces(buffer, box, ox, oy, oz, color, faceAlpha);
        tessellator.draw();

        // POSITION_COLOR has no UVs: the edge must not sample the translucent
        // (and partly transparent) glue face texture using a stale coordinate.
        GlStateManager.disableTexture2D();
        drawFrameGeometry(centeredFrameBounds(box, ox, oy, oz, thickness),
                color, frameAlpha, thickness);
    }

    static AxisAlignedBB centeredFrameBounds(GlueBox box, double ox, double oy, double oz,
                                             float thickness) {
        // The inset frame bars straddle the padded boundary instead of sitting
        // almost entirely inside glued full cubes, where terrain hides them.
        double padding = SURFACE_OFFSET + thickness / 2.0D;
        return new AxisAlignedBB(box.minX() + ox - padding, box.minY() + oy - padding,
                box.minZ() + oz - padding, box.maxX() + ox + padding,
                box.maxY() + oy + padding, box.maxZ() + oz + padding);
    }

    private static void drawFaces(BufferBuilder buffer, GlueBox box,
                                  double ox, double oy, double oz,
                                  float[] color, float alpha) {
        double x0 = box.minX() + ox - SURFACE_OFFSET * 1.5D;
        double y0 = box.minY() + oy - SURFACE_OFFSET * 1.5D;
        double z0 = box.minZ() + oz - SURFACE_OFFSET * 1.5D;
        double x1 = box.maxX() + ox + SURFACE_OFFSET * 1.5D;
        double y1 = box.maxY() + oy + SURFACE_OFFSET * 1.5D;
        double z1 = box.maxZ() + oz + SURFACE_OFFSET * 1.5D;
        double xs = Math.max(1.0D, x1 - x0);
        double ys = Math.max(1.0D, y1 - y0);
        double zs = Math.max(1.0D, z1 - z0);

        texturedFace(buffer, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0,
                0.0D, xs, 0.0D, zs, color, alpha);
        texturedFace(buffer, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                0.0D, xs, 0.0D, zs, color, alpha);
        texturedFace(buffer, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0,
                0.0D, xs, 0.0D, ys, color, alpha);
        texturedFace(buffer, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1,
                0.0D, xs, 0.0D, ys, color, alpha);
        texturedFace(buffer, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1,
                0.0D, zs, 0.0D, ys, color, alpha);
        texturedFace(buffer, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0,
                0.0D, zs, 0.0D, ys, color, alpha);
    }

    private static void texturedFace(BufferBuilder buffer,
                                     double x0, double y0, double z0,
                                     double x1, double y1, double z1,
                                     double x2, double y2, double z2,
                                     double x3, double y3, double z3,
                                     double minU, double maxU,
                                     double minV, double maxV,
                                     float[] color, float alpha) {
        addTexturedVertex(buffer, x0, y0, z0, maxU, minV, color, alpha);
        addTexturedVertex(buffer, x1, y1, z1, minU, minV, color, alpha);
        addTexturedVertex(buffer, x2, y2, z2, minU, maxV, color, alpha);
        addTexturedVertex(buffer, x3, y3, z3, maxU, maxV, color, alpha);
    }

    private static void addTexturedVertex(BufferBuilder buffer,
                                          double x, double y, double z,
                                          double u, double v, float[] color,
                                          float alpha) {
        buffer.pos(x, y, z).tex(u, v)
                .color(color[0], color[1], color[2], alpha).endVertex();
    }

    private static void drawFrameGeometry(AxisAlignedBB box, float[] color,
                                          float alpha, float thickness) {
        double x0 = box.minX, y0 = box.minY, z0 = box.minZ;
        double x1 = box.maxX, y1 = box.maxY, z1 = box.maxZ;
        double tx = Math.min(thickness, (x1 - x0) / 2D);
        double ty = Math.min(thickness, (y1 - y0) / 2D);
        double tz = Math.min(thickness, (z1 - z0) / 2D);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        edgeBar(buffer, x0, y0, z0, x1, y0 + ty, z0 + tz, color, alpha);
        edgeBar(buffer, x0, y0, z1 - tz, x1, y0 + ty, z1, color, alpha);
        edgeBar(buffer, x0, y1 - ty, z0, x1, y1, z0 + tz, color, alpha);
        edgeBar(buffer, x0, y1 - ty, z1 - tz, x1, y1, z1, color, alpha);
        edgeBar(buffer, x0, y0, z0, x0 + tx, y0 + ty, z1, color, alpha);
        edgeBar(buffer, x1 - tx, y0, z0, x1, y0 + ty, z1, color, alpha);
        edgeBar(buffer, x0, y1 - ty, z0, x0 + tx, y1, z1, color, alpha);
        edgeBar(buffer, x1 - tx, y1 - ty, z0, x1, y1, z1, color, alpha);
        edgeBar(buffer, x0, y0, z0, x0 + tx, y1, z0 + tz, color, alpha);
        edgeBar(buffer, x1 - tx, y0, z0, x1, y1, z0 + tz, color, alpha);
        edgeBar(buffer, x0, y0, z1 - tz, x0 + tx, y1, z1, color, alpha);
        edgeBar(buffer, x1 - tx, y0, z1 - tz, x1, y1, z1, color, alpha);
        tessellator.draw();
    }

    private static void edgeBar(BufferBuilder buffer,
                                double x0, double y0, double z0,
                                double x1, double y1, double z1,
                                float[] color, float alpha) {
        if (x1 <= x0 || y1 <= y0 || z1 <= z0) {
            return;
        }
        colFace(buffer, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, color, alpha);
        colFace(buffer, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, color, alpha);
        colFace(buffer, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, color, alpha);
        colFace(buffer, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, color, alpha);
        colFace(buffer, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, color, alpha);
        colFace(buffer, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, color, alpha);
    }

    private static void colFace(BufferBuilder buffer,
                                double x0, double y0, double z0,
                                double x1, double y1, double z1,
                                double x2, double y2, double z2,
                                double x3, double y3, double z3,
                                float[] color, float alpha) {
        addColorVertex(buffer, x0, y0, z0, color, alpha);
        addColorVertex(buffer, x1, y1, z1, color, alpha);
        addColorVertex(buffer, x2, y2, z2, color, alpha);
        addColorVertex(buffer, x3, y3, z3, color, alpha);
    }

    private static void addColorVertex(BufferBuilder buffer,
                                       double x, double y, double z,
                                       float[] color, float alpha) {
        buffer.pos(x, y, z).color(color[0], color[1], color[2], alpha).endVertex();
    }

    /** Restore through GlStateManager as well as GL, including in the entity pass. */
    private static final class GlueRenderState implements AutoCloseable {
        private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        private final boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        private final boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        private final boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        private final int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        private final int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        private final boolean texture;
        private final int textureBinding;
        private final boolean lightmap;
        private final float red, green, blue, opacity;

        private GlueRenderState() {
            try {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
                texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
                textureBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
                lightmap = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            } finally {
                GlStateManager.setActiveTexture(activeTexture);
            }
            COLOR_SCRATCH.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR_SCRATCH);
            red = COLOR_SCRATCH.get(0);
            green = COLOR_SCRATCH.get(1);
            blue = COLOR_SCRATCH.get(2);
            opacity = COLOR_SCRATCH.get(3);
        }

        private void prepare(Minecraft mc) {
            GlStateManager.disableLighting();
            // Low-alpha glue face texels should blend, not fail vanilla's alpha test.
            GlStateManager.disableAlpha();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableCull();
            // Existing glue, previews and moving glue all respect opaque terrain and
            // the camera near plane. They must not write to the world's depth buffer.
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(false);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            mc.getTextureManager().bindTexture(GLUE_TEXTURE);
        }

        @Override
        public void close() {
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            if (lightmap) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.bindTexture(textureBinding);
            if (texture) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(activeTexture);
            GlStateManager.depthMask(depthMask);
            GlStateManager.depthFunc(depthFunc);
            if (depthTest) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
            if (cull) GlStateManager.enableCull(); else GlStateManager.disableCull();
            GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            if (alphaTest) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
            if (lighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            GlStateManager.resetColor();
            GlStateManager.color(red, green, blue, opacity);
        }
    }

    private static float[] rgb(int color) {
        return new float[]{
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F
        };
    }
}
