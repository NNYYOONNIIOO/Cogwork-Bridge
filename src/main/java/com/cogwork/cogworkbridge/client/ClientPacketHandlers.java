package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionAnglePacket;
import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionBlockChangedPacket;
import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionForgeGuiPacket;
import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionMiningProgressPacket;
import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionSnapshotPacket;
import com.cogwork.cogworkbridge.content.contraptions.glue.GlueAreaRemovedPacket;
import com.cogwork.cogworkbridge.content.contraptions.glue.GlueAreaUpdatePacket;
import com.cogwork.cogworkbridge.content.contraptions.mounted.MinecartCouplingSyncPacket;
import com.cogwork.cogworkbridge.content.equipment.ToolboxSyncPacket;
import com.cogwork.cogworkbridge.content.kinetics.config.KineticConfigOpenPacket;
import com.cogwork.cogworkbridge.content.logistics.packager.StockTickerDataPacket;
import com.cogwork.cogworkbridge.content.schematics.SchematicDownloadPacket;
import com.cogwork.cogworkbridge.content.trains.track.TrainControlClientPacket;
import com.google.common.collect.ImmutableMap;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Client handlers are linked only when the physical client receives a packet. */
@SideOnly(Side.CLIENT)
public final class ClientPacketHandlers {
    private static final Map<Class<?>, BiFunction<IMessage, MessageContext, IMessage>> HANDLERS = buildHandlers();

    private static Map<Class<?>, BiFunction<IMessage, MessageContext, IMessage>> buildHandlers() {
        ImmutableMap.Builder<Class<?>, BiFunction<IMessage, MessageContext, IMessage>> handlers = ImmutableMap.builder();
        bind(handlers, GlueAreaUpdatePacket.class, new GlueAreaUpdatePacket.Handler());
        bind(handlers, GlueAreaRemovedPacket.class, new GlueAreaRemovedPacket.Handler());
        bind(handlers, ContraptionAnglePacket.class, new ContraptionAnglePacket.Handler());
        bind(handlers, ContraptionSnapshotPacket.class, new ContraptionSnapshotPacket.Handler());
        bind(handlers, ContraptionBlockChangedPacket.class, new ContraptionBlockChangedPacket.Handler());
        bind(handlers, ContraptionMiningProgressPacket.class, new ContraptionMiningProgressPacket.Handler());
        bind(handlers, KineticConfigOpenPacket.class, new KineticConfigOpenPacket.Handler());
        bind(handlers, ContraptionForgeGuiPacket.class, new ContraptionForgeGuiPacket.Handler());
        bind(handlers, StockTickerDataPacket.class, new StockTickerDataPacket.Handler());
        bind(handlers, ToolboxSyncPacket.class, new ToolboxSyncPacket.Handler());
        bind(handlers, SchematicDownloadPacket.class, new SchematicDownloadPacket.Handler());
        bind(handlers, MinecartCouplingSyncPacket.class, new MinecartCouplingSyncPacket.Handler());
        bind(handlers, TrainControlClientPacket.class, new TrainControlClientPacket.Handler());
        return handlers.build();
    }

    private ClientPacketHandlers() { }

    private static <T extends IMessage> void bind(
            ImmutableMap.Builder<Class<?>, BiFunction<IMessage, MessageContext, IMessage>> handlers,
            Class<T> type, IMessageHandler<T, IMessage> handler) {
        handlers.put(type, (message, context) -> handler.onMessage(type.cast(message), context));
    }

    public static IMessage handle(IMessage message, MessageContext context) {
        return HANDLERS.get(message.getClass()).apply(message, context);
    }
}
