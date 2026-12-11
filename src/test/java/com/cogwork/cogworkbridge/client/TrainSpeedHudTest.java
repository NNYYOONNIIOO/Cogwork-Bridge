package com.cogwork.cogworkbridge.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainSpeedHudTest {
    @Test void stationaryIsEmptyAndReverseUsesTheSameScale() {
        assertEquals(0F, TrainSpeedHud.targetFill(0F));
        assertEquals(.5F, TrainSpeedHud.targetFill(.525F));
        assertEquals(.5F, TrainSpeedHud.targetFill(-.525F));
    }

    @Test void fillIsSegmentedAndCannotExceedTheBar() {
        assertEquals(1F / 18F, TrainSpeedHud.targetFill(.06F));
        assertEquals(1F, TrainSpeedHud.targetFill(1.05F));
        assertEquals(1F, TrainSpeedHud.targetFill(-2F));
        assertEquals(0F, TrainSpeedHud.targetFill(Float.NaN));
    }

    @Test void fillInterpolatesAndResetsBetweenDrivers() {
        TrainSpeedHud hud = new TrainSpeedHud();
        hud.tick(1.05F);
        assertEquals(0, hud.filledWidth(0F));
        assertEquals(46, hud.filledWidth(.5F));
        assertEquals(91, hud.filledWidth(1F));

        hud.tick(0F);
        assertEquals(91, hud.filledWidth(0F));
        assertEquals(46, hud.filledWidth(1F));
        hud.reset();
        assertEquals(0, hud.filledWidth(.5F));
    }

    @Test void arrowUsesTheCabHeadingRelativeToTheCamera() {
        assertEquals(0, TrainSpeedHud.directionFrame(45F, 0F, 0));
        assertEquals(4, TrainSpeedHud.directionFrame(90F, 0F, 0));
        assertEquals(12, TrainSpeedHud.directionFrame(0F, 90F, 0));
        assertEquals(0, TrainSpeedHud.directionFrame(179F, -179F, 0));
    }

    @Test void arrowShowsSteeringAndReversesSteeringWhenBackingUp() {
        assertEquals(14, TrainSpeedHud.directionFrame(0F, 0F, 4));
        assertEquals(2, TrainSpeedHud.directionFrame(0F, 0F, 8));
        assertEquals(8, TrainSpeedHud.directionFrame(0F, 0F, 2));
        assertEquals(10, TrainSpeedHud.directionFrame(0F, 0F, 2 | 4));
        assertEquals(6, TrainSpeedHud.directionFrame(0F, 0F, 2 | 8));
    }
}
