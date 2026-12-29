package com.cogwork.cogworkbridge.content.logistics.depot;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class DepotOutputTest {
    @BeforeAll static void setup() { Bootstrap.register(); }

    @Test void handlesPartialFullAndRejectedInsertions() {
        DepotTileEntity depot = new DepotTileEntity();
        depot.insertItem(0, new ItemStack(Items.APPLE, 8), false);
        ItemStackHandler target = new ItemStackHandler(1);
        target.setStackInSlot(0, new ItemStack(Items.APPLE, 61));
        depot.transferTo(target);
        depot.transferTo(target);
        assertEquals(64, target.getStackInSlot(0).getCount());
        assertEquals(5, depot.getTransportedItem().getCount());
        depot.transferTo(new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : stack;
            }
        });
        assertEquals(5, depot.getTransportedItem().getCount());
        depot.replaceOneWith(Arrays.asList(new ItemStack(Items.DIAMOND), new ItemStack(Items.COAL)));
        ItemStackHandler empty = new ItemStackHandler(3);
        depot.transferTo(empty);
        assertEquals(0, depot.comparatorLevel());
        assertEquals(4, empty.getStackInSlot(2).getCount());
    }

    @Test void serverControlsOutletAndRechecksObstructions() {
        TestWorld world = new TestWorld();
        DepotTileEntity depot = new DepotTileEntity();
        depot.setWorld(world);
        depot.setPos(new BlockPos(0, 64, 0));
        depot.insertItem(0, new ItemStack(Items.APPLE), false);
        assertFalse(DepotConfig.enableDepotOutput);
        depot.wrench(EnumFacing.EAST);
        assertEquals(EnumFacing.DOWN, depot.getOutputSide());
        try {
            DepotConfig.enableDepotOutput = true;
            depot.update();
            assertTrue(world.receiver.getStackInSlot(0).isEmpty());
            depot.wrench(EnumFacing.EAST);
            assertEquals(EnumFacing.EAST, depot.getOutputSide());
            assertEquals(1, world.receiver.getStackInSlot(0).getCount());
            world.blocked = true;
            depot.update();
            assertEquals(EnumFacing.DOWN, depot.getOutputSide());
            world.blocked = false;
            depot.update();
            assertEquals(EnumFacing.EAST, depot.getOutputSide());
            depot.wrench(EnumFacing.WEST);
            assertEquals(EnumFacing.DOWN, depot.getOutputSide());
            depot.wrench(EnumFacing.EAST);
            depot.wrench(EnumFacing.EAST);
            depot.update();
            assertEquals(EnumFacing.DOWN, depot.getOutputSide());
        } finally { DepotConfig.enableDepotOutput = false; }
    }

    private static final class TestWorld extends World {
        boolean blocked;
        final ItemStackHandler receiver = new ItemStackHandler(1);
        final TileEntity target = new TileEntity() {
            @Override public boolean hasCapability(Capability<?> cap, EnumFacing side) { return side == EnumFacing.WEST; }
            @SuppressWarnings("unchecked")
            @Override public <T> T getCapability(Capability<T> cap, EnumFacing side) { return (T) receiver; }
        };
        TestWorld() {
            super(null, new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(), new Profiler(), false);
            provider.setWorld(this);
        }
        protected IChunkProvider createChunkProvider() { return null; }
        protected boolean isChunkLoaded(int x, int z, boolean empty) { return true; }
        @Override public TileEntity getTileEntity(BlockPos pos) { return pos.equals(new BlockPos(1, 63, 0)) ? target : null; }
        @Override public IBlockState getBlockState(BlockPos pos) { return (blocked ? Blocks.STONE : Blocks.AIR).getDefaultState(); }
        @Override public void markChunkDirty(BlockPos pos, TileEntity tile) { }
        @Override public void updateComparatorOutputLevel(BlockPos pos, net.minecraft.block.Block block) { }
    }
}
