package com.cogwork.cogworkbridge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;

/** Drawing and LWJGL 2 cursor helpers shared by the value-settings screens. */
final class ValueSettingsRender {
    private static final ResourceLocation TEXTURE = new ResourceLocation("create", "textures/gui/value_settings.png");

    private static final boolean TOP_ORIGIN_SETTER = usesGlfwCursor(Mouse.class);

    // Cleanroom can remap LWJGLXX back to org.lwjgl.input.Mouse at launch.
    // Identify its GLFW cursor callback rather than the runtime package name.
    static boolean usesGlfwCursor(Class<?> mouse) {
        try {
            mouse.getMethod("addMoveEvent", double.class, double.class);
            return true;
        } catch (NoSuchMethodException | SecurityException ignored) {
            return false;
        }
    }

    private ValueSettingsRender() { }

    static void begin(Minecraft mc) {
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        bind(mc);
    }

    static void bind(Minecraft mc) {
        // The 1.12 FontRenderer leaves the last glyph's color in GL state.
        // A texture bind alone does not restore white modulation for GUI sprites.
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(TEXTURE);
    }

    static void warpCursor(Minecraft mc, int guiWidth, int guiHeight, int guiX, int guiY) {
        // GuiScreen flips Y and rounds down when converting from LWJGL 2 to GUI coordinates.
        int rawX = toWindowCoordinate(guiX, guiWidth, mc.displayWidth);
        int rawY = cursorWindowY(guiY, guiHeight, mc.displayHeight, TOP_ORIGIN_SETTER);
        Mouse.setCursorPosition(rawX, rawY);
        Mouse.poll();
    }

    static int cursorWindowY(int guiY, int guiHeight, int windowHeight, boolean lwjglX) {
        int bottomY = toWindowCoordinate(guiHeight - 1 - guiY, guiHeight, windowHeight);
        // LWJGLX forwards the setter to GLFW (top origin), but its move event
        // reports displayHeight - y. Native LWJGL 2 uses bottom origin for both.
        return lwjglX ? Math.min(windowHeight - 1, windowHeight - bottomY) : bottomY;
    }

    static int toWindowCoordinate(int coordinate, int guiExtent, int windowExtent) {
        int extent = Math.max(1, guiExtent);
        int clamped = Math.max(0, Math.min(extent - 1, coordinate));
        return Math.max(0, Math.min(windowExtent - 1, (clamped * windowExtent + extent - 1) / extent));
    }
}
