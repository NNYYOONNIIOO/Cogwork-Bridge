package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.content.trains.track.RailwayCarriageEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

/** Create's speed and direction displays, using its runtime resource pack. */
final class TrainSpeedHud {
    private static final ResourceLocation WIDGETS = new ResourceLocation("create", "textures/gui/widgets.png");
    private static final int WIDTH = 182;
    private static final int HEIGHT = 5;
    private static final int SEGMENTS = 18;
    private static final int DIRECTION_WIDTH = 28;
    private static final int DIRECTION_HEIGHT = 20;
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

    static int directionFrame(float forwardYaw, float cameraYaw, int inputMask) {
        boolean reverse = (inputMask & 2) != 0;
        float relativeYaw = MathHelper.wrapDegrees(forwardYaw - cameraYaw + (reverse ? 180F : 0F));
        // Keep the arrow centred while the driver is looking down the track.
        if (Math.abs(relativeYaw) < 60F) relativeYaw = 0F;
        int steering = ((inputMask & 8) != 0 ? 45 : 0) - ((inputMask & 4) != 0 ? 45 : 0);
        return Math.floorMod(Math.round((relativeYaw + (reverse ? -steering : steering)) / 22.5F), 16);
    }

    void render(Minecraft mc, ScaledResolution resolution, float partialTicks, int directionFrame) {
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

        int centre = x + WIDTH / 2;
        Gui.drawModalRectWithCustomSizedTexture(centre - DIRECTION_WIDTH / 2, y - DIRECTION_HEIGHT,
                77, 165, DIRECTION_WIDTH, DIRECTION_HEIGHT, 256, 256);
        KineticPlacementClientEvents.drawIndicator(mc, centre, y - 9, directionFrame, 1F, .925F);
    }
}
