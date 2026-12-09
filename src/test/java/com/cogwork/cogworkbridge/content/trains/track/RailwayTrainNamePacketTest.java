package com.cogwork.cogworkbridge.content.trains.track;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RailwayTrainNamePacketTest {
    @Test void acceptsPlainTextAndRejectsEmptyOrOverlongNames() {
        assertEquals("北线快车", RailwayTrainNamePacket.validName("  北线快车  "));
        assertEquals("AB", RailwayTrainNamePacket.validName("A\u00a7\nB"));
        assertNull(RailwayTrainNamePacket.validName("\t \u3000"));
        assertNull(RailwayTrainNamePacket.validName("012345678901234567890123456789012345"));
    }

    @Test void sendsTheStationAndSpecificTrainWithAnUtf8Name() {
        BlockPos station = new BlockPos(-149, 65, 29);
        UUID train = UUID.randomUUID();
        ByteBuf original = Unpooled.buffer(), result = Unpooled.buffer();
        try {
            new RailwayTrainNamePacket(station, train, "齿轮快车").toBytes(original);
            RailwayTrainNamePacket copy = new RailwayTrainNamePacket();
            copy.fromBytes(original.duplicate());
            copy.toBytes(result);
            assertEquals(original, result);
        } finally {
            original.release();
            result.release();
        }
    }
}
