package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.content.trains.track.RailwayCarriageEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** The speed portion of Create's driving HUD, using its runtime resource pack. */
final class TrainSpeedHud {
    private static final ResourceLocation WIDGETS = new ResourceLocation("create", "textures/gui/widgets.png");
    private static final int WIDTH = 182;
    private static final int HEIGHT = 5;
    private static final int SEGMENTS = 18;
    private float previousFill;
    private float fill;

    void tick(float speed) {
        previousFill = fill;
        fill += (targetFill(speed) - fill) * .5F;
    }

    void reset() {
        previousFill = fill = 0F;
    }

    static float targetFill(float speed) {
        if (!Float.isFinite(speed)) return 0F;
        double fraction = Math.abs(speed) / RailwayCarriageEntity.MAX_STRAIGHT_SPEED;
        // Match the 18 steps in the original atlas; reverse motion fills the same bar.
        return (int) (Math.min(1D, fraction + .05D) * SEGMENTS) / (float) SEGMENTS;
    }

    int filledWidth(float partialTicks) {
        return Math.round(WIDTH * (previousFill + (fill - previousFill) * partialTicks));
    }

    void render(Minecraft mc, ScaledResolution resolution, float partialTicks) {
        int x = resolution.getScaledWidth() / 2 - WIDTH / 2;
        int y = resolution.getScaledHeight() - 29;
        mc.getTextureManager().bindTexture(WIDGETS);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableAlpha();
        Gui.drawModalRectWithCustomSizedTexture(x - 2, y + 1, 0, 200, WIDTH + 4, 7, 256, 256);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 190, WIDTH, HEIGHT, 256, 256);
        int filled = filledWidth(partialTicks);
        if (filled > 0) {
            Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 185, filled, HEIGHT, 256, 256);
        }
    }
}
