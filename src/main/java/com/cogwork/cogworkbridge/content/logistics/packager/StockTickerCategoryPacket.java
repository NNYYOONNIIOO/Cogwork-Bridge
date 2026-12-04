package com.cogwork.cogworkbridge.content.logistics.packager;

import net.minecraft.inventory.Container;
import net.minecraft.tileentity.TileEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.items.ItemHandlerHelper;

public final class StockTickerCategoryPacket implements IMessage {
    private int window, index;
    public StockTickerCategoryPacket() { }
    public StockTickerCategoryPacket(int window, int index) { this.window = window; this.index = index; }
    @Override public void fromBytes(ByteBuf buf) { window = buf.readUnsignedByte(); index = buf.readByte(); }
    @Override public void toBytes(ByteBuf buf) { buf.writeByte(window); buf.writeByte(index); }
    public static final class Handler implements IMessageHandler<StockTickerCategoryPacket, IMessage> {
        @Override public IMessage onMessage(StockTickerCategoryPacket message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                Container containerCandidate = player.openContainer;
                TileEntity tickerCandidate;
                if (!(containerCandidate instanceof StockTickerContainer) || ((StockTickerContainer) containerCandidate).windowId != message.window
                        || !((StockTickerContainer) containerCandidate).canInteractWith(player) || !((tickerCandidate = player.world.getTileEntity(((StockTickerContainer) containerCandidate).position())) instanceof StockTickerTileEntity)) return;
                StockTickerTileEntity ticker = (StockTickerTileEntity) tickerCandidate;
                if (message.index < -1) { ticker.toggleCategory(player.getUniqueID(), -2 - message.index); return; }
                if (!LogisticsNetworkSecurity.mayAdminister(player.world, ticker.getNetwork(), player)) return;
                if (message.index == -1) {
                    ItemStack held = player.getHeldItemMainhand();
                    if (ticker.addCategory(held) && !player.capabilities.isCreativeMode) held.shrink(1);
                } else {
                    ItemStack removed = ticker.removeCategory(message.index);
                    if (!removed.isEmpty()) ItemHandlerHelper.giveItemToPlayer(player, removed);
                }
                player.inventory.markDirty();
            });
            return null;
        }
    }
}
