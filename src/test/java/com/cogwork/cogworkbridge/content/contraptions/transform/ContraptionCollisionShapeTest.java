package com.cogwork.cogworkbridge.content.contraptions.transform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContraptionCollisionShapeTest {

    @Test
    void localAndWorldBoxesShareTheSameRotationPivot() {
        ContraptionTransform.Point pivot = new ContraptionTransform.Point(
                4.5D, 64.5D, -2.5D);
        ContraptionTransform.Box local = new ContraptionTransform.Box(5D, 64D, -2D, 6D, 65D, -1D);
        ContraptionCollisionShape shape = ContraptionCollisionShape.of(
                local, pivot, ContraptionTransform.Axis.Y, 90D);
        assertEquals(local, shape.local());
        assertEquals(new ContraptionTransform.Box(5D, 64D, -4D, 6D, 65D, -3D), shape.world());
    }
}
