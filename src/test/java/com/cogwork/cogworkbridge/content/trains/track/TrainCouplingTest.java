package com.cogwork.cogworkbridge.content.trains.track;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TrainCouplingTest {
    private final UUID next = UUID.randomUUID();

    @Test void fromTrailingBogeyToNextLeadingBogeyInAssemblyOrder() {
        BlockPos leading = new BlockPos(12, 7, -4);
        TrainCoupling link = TrainCoupling.between(next, leading, 4, leading.west(9));
        assertNotNull(link);
        assertEquals(BlockPos.ORIGIN.west(4), link.trailingBogey());
        assertEquals(BlockPos.ORIGIN.west(5), link.startAnchor());
        assertEquals(BlockPos.ORIGIN.east(), link.endAnchor());
        assertEquals(11, link.cableSegments());
    }

    @Test void singleBogeyLinksAndBothTrackAxes() {
        for (BlockPos direction : new BlockPos[]{BlockPos.ORIGIN.east(), BlockPos.ORIGIN.west(),
                BlockPos.ORIGIN.north(), BlockPos.ORIGIN.south()}) {
            TrainCoupling link = TrainCoupling.between(next, BlockPos.ORIGIN, 0,
                    new BlockPos(direction.getX() * 3, 0, direction.getZ() * 3));
            assertNotNull(link);
            assertEquals(BlockPos.ORIGIN, link.trailingBogey());
            assertEquals(direction, link.startAnchor());
            assertEquals(BlockPos.ORIGIN.subtract(direction), link.endAnchor());
            assertTrue(link.cableSegments() > 0);
        }
    }

    @Test void reconstructedLinksSurvivePersistenceAndSync() {
        TrainCoupling link = TrainCoupling.between(next, BlockPos.ORIGIN, 4, BlockPos.ORIGIN.south(11));
        assertNotNull(link);
        TrainCoupling restored = TrainCoupling.read(link.write());
        assertNotNull(restored);
        assertEquals(next, restored.nextCarriage);
        assertEquals(link.startAnchor(), restored.startAnchor());
        assertEquals(link.endAnchor(), restored.endAnchor());
        assertEquals(link.cableSegments(), restored.cableSegments());
        assertNull(TrainCoupling.read(new NBTTagCompound()));
    }

    @Test void skipLinksThatCannotExistInAStationConsist() {
        assertNull(TrainCoupling.between(next, BlockPos.ORIGIN, 4, BlockPos.ORIGIN.west(5)));
        assertNull(TrainCoupling.between(next, BlockPos.ORIGIN, 0, BlockPos.ORIGIN.west(3).north()));
        assertNull(TrainCoupling.between(next, BlockPos.ORIGIN, 0, BlockPos.ORIGIN.west(3).up()));
        assertNull(TrainCoupling.between(next, BlockPos.ORIGIN, 0, BlockPos.ORIGIN.west(128)));
    }
}
