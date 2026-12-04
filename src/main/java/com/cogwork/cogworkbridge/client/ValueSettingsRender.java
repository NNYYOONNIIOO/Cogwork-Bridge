package com.cogwork.cogworkbridge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;

/** Drawing and LWJGL 2 cursor helpers shared by the value-settings screens. */
final class ValueSettingsRender {
    private static final ResourceLocation TEXTURE = new ResourceLocation("create", "textures/gui/value_settings.png");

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
        int rawY = toWindowCoordinate(guiHeight - 1 - guiY, guiHeight, mc.displayHeight);
        Mouse.setCursorPosition(rawX, rawY);
        Mouse.poll();
    }

    static int toWindowCoordinate(int coordinate, int guiExtent, int windowExtent) {
        int extent = Math.max(1, guiExtent);
        int clamped = Math.max(0, Math.min(extent - 1, coordinate));
        return Math.max(0, Math.min(windowExtent - 1, (clamped * windowExtent + extent - 1) / extent));
    }
}
