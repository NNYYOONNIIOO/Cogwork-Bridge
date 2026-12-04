package com.cogwork.cogworkbridge.content.contraptions.glue.client;

import com.cogwork.cogworkbridge.content.contraptions.glue.GlueBox;
import net.minecraft.util.math.AxisAlignedBB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SuperGlueOutlineRendererTest {

    @Test
    void passiveFrameExtendsHalfItsThicknessOutsideThePaddedBoxOnEverySide() {
        GlueBox glue = GlueBox.of(0, 0, 0, 1, 1, 1);
        float thickness = 1.0F / 48.0F;
        double padding = 1.0D / 128.0D + thickness / 2.0D;
        AxisAlignedBB frame = SuperGlueOutlineRenderer.centeredFrameBounds(glue, 0, 0, 0, thickness);

        assertEquals(-padding, frame.minX, 1.0E-8);
        assertEquals(-padding, frame.minY, 1.0E-8);
        assertEquals(-padding, frame.minZ, 1.0E-8);
        assertEquals(1 + padding, frame.maxX, 1.0E-8);
        assertEquals(1 + padding, frame.maxY, 1.0E-8);
        assertEquals(1 + padding, frame.maxZ, 1.0E-8);
    }

    @Test
    void selectionFrameKeepsSubBlockPrecisionRelativeToTheViewOrigin() {
        GlueBox glue = GlueBox.of(20_000_000, 70, -29_990_000, 20_000_003, 71, -29_989_999);
        double padding = 5.0D / 128.0D;
        AxisAlignedBB frame = SuperGlueOutlineRenderer.centeredFrameBounds(glue,
                -20_000_000.125D, -70.5D, 29_990_000.75D, 1.0F / 16.0F);

        assertEquals(-0.125D - padding, frame.minX, 0.0D);
        assertEquals(-0.5D - padding, frame.minY, 0.0D);
        assertEquals(0.75D - padding, frame.minZ, 0.0D);
        assertEquals(2.875D + padding, frame.maxX, 0.0D);
        assertEquals(0.5D + padding, frame.maxY, 0.0D);
        assertEquals(1.75D + padding, frame.maxZ, 0.0D);
    }
}
