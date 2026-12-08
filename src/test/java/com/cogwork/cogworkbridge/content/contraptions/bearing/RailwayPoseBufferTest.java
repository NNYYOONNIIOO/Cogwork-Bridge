package com.cogwork.cogworkbridge.content.contraptions.bearing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RailwayPoseBufferTest {
    @Test
    void feedsPairedPacketsAtOnePosePerTick() {
        RailwayPoseBuffer buffer = atRest();
        buffer.receive(pose(1));
        buffer.tick(); // Keep one sample in reserve while starting.
        assertPose(0, 0, buffer);
        for (int i = 1; i <= 9; i += 2) {
            buffer.receive(pose(i + 1));
            buffer.receive(pose(i + 2));
            assertFalse(buffer.tick());
            assertPose(i - 1, i, buffer);
            assertFalse(buffer.tick()); // No packet arrived this tick.
            assertPose(i, i + 1, buffer);
        }
        assertFalse(buffer.tick());
        assertPose(10, 11, buffer);
        assertFalse(buffer.tick());
        assertPose(11, 11, buffer);
    }

    @Test
    void appliesTheLastPoseAndHoldsItWithoutExtrapolating() {
        RailwayPoseBuffer buffer = atRest();
        buffer.receive(pose(1));
        buffer.tick();
        buffer.tick();
        assertPose(0, 1, buffer);
        for (int i = 0; i < 10; i++) {
            buffer.tick();
            assertPose(1, 1, buffer);
        }
        buffer.receive(pose(0)); // The next movement can be in reverse.
        buffer.tick();
        buffer.tick();
        assertPose(1, 0, buffer);
    }

    @Test
    void resetsBothEndpointsOnRepositionAndKeepsSubsequentMotion() {
        RailwayPoseBuffer buffer = atRest();
        buffer.receive(pose(1));
        RailwayPoseBuffer.Pose teleported = new RailwayPoseBuffer.Pose(1, 200F, 12F, -80F, 95F);
        RailwayPoseBuffer.Pose moved = new RailwayPoseBuffer.Pose(1, 201F, 12F, -80F, 96F);
        buffer.receive(teleported);
        buffer.receive(moved);
        assertTrue(buffer.tick());
        assertSame(teleported, buffer.previous());
        assertSame(teleported, buffer.current());
        buffer.tick();
        buffer.tick();
        assertSame(teleported, buffer.previous());
        assertSame(moved, buffer.current());
    }

    @Test
    void boundsTheBacklogInsteadOfDraggingBehindTheServerIndefinitely() {
        RailwayPoseBuffer buffer = atRest();
        for (int i = 1; i <= 6; i++) buffer.receive(pose(i));
        assertTrue(buffer.tick());
        assertPose(6, 6, buffer);
    }

    @Test
    void repeatedTrackingMetadataDoesNotAddAStationarySample() {
        RailwayPoseBuffer buffer = atRest();
        buffer.receive(pose(1));
        buffer.receive(pose(1));
        buffer.receive(pose(2));
        buffer.tick();
        assertPose(0, 1, buffer);
        buffer.tick();
        assertPose(1, 2, buffer);
    }

    @Test
    void metadataCarriesTranslationAndHeadingTogether() {
        RailwayPoseBuffer.Pose pose = new RailwayPoseBuffer.Pose(2, -12.125F, 5F, 3.75F, -179F);
        assertTrue(pose.samePose(RailwayPoseBuffer.Pose.read(pose.write())));
    }

    private static RailwayPoseBuffer atRest() {
        RailwayPoseBuffer buffer = new RailwayPoseBuffer();
        buffer.receive(pose(0));
        assertTrue(buffer.tick());
        assertPose(0, 0, buffer);
        return buffer;
    }

    private static RailwayPoseBuffer.Pose pose(int n) {
        return new RailwayPoseBuffer.Pose(0, n * 1.05F, n * .25F, -n * .5F, 170F + n * 5F);
    }

    private static void assertPose(int previous, int current, RailwayPoseBuffer buffer) {
        assertEquals(pose(previous).x, buffer.previous().x);
        assertTrue(pose(current).samePose(buffer.current()));
    }
}
