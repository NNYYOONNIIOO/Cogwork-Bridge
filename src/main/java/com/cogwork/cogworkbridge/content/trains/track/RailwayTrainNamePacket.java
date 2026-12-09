package com.cogwork.cogworkbridge.content.trains.track;

import com.cogwork.cogworkbridge.util.StringChecks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import javax.annotation.Nullable;
import java.util.UUID;

/** Rename the train shown by a station GUI, not whichever train is there later. */
public final class RailwayTrainNamePacket implements IMessage {
    public static final int MAX_LENGTH = 35;
    private BlockPos station;
    private UUID trainId;
    private String name;

    public RailwayTrainNamePacket() { }

    public RailwayTrainNamePacket(BlockPos station, UUID trainId, String name) {
        this.station = station.toImmutable();
        this.trainId = trainId;
        this.name = name;
    }

    @Override public void fromBytes(ByteBuf buf) {
        station = BlockPos.fromLong(buf.readLong());
        trainId = new UUID(buf.readLong(), buf.readLong());
        name = ByteBufUtils.readUTF8String(buf);
    }

    @Override public void toBytes(ByteBuf buf) {
        buf.writeLong(station.toLong());
        buf.writeLong(trainId.getMostSignificantBits());
        buf.writeLong(trainId.getLeastSignificantBits());
        ByteBufUtils.writeUTF8String(buf, name);
    }

    @Nullable static String validName(String raw) {
        if (raw == null || raw.length() > MAX_LENGTH) return null;
        String name = ChatAllowedCharacters.filterAllowedCharacters(raw).trim();
        return StringChecks.isBlank(name) ? null : name;
    }

    public static final class Handler implements IMessageHandler<RailwayTrainNamePacket, IMessage> {
        @Override public IMessage onMessage(RailwayTrainNamePacket msg, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            WorldServer world = player.getServerWorld();
            world.addScheduledTask(() -> {
                if (player.world != world || !player.isEntityAlive() || player.isSpectator()
                        || player.getDistanceSqToCenter(msg.station) > 64D || !world.isBlockLoaded(msg.station)
                        || !world.isBlockModifiable(player, msg.station)
                        || !player.canPlayerEdit(msg.station, EnumFacing.UP, player.getHeldItemMainhand())) return;
                TileEntity tile = world.getTileEntity(msg.station);
                if (tile instanceof RailwayTargetTile.Station) {
                    ((RailwayTargetTile.Station) tile).renameStoppedTrain(msg.trainId, msg.name);
                }
            });
            return null;
        }
    }
}
