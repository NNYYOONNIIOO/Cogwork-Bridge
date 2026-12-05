package com.cogwork.cogworkbridge.content.fluids;

import com.cogwork.cogworkbridge.content.logistics.transport.TransportedItemHolder;
import com.cogwork.cogworkbridge.content.logistics.transport.TransportedItemProcessor;
import net.minecraft.block.BlockCauldron;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class FluidSpoutTileEntity extends FluidTankTileEntity implements TransportedItemProcessor {
    private static final int PROCESSING_TIME = 20;
    private int processingTicks = -1;
    private boolean targetBlock;
    private boolean targetTransport;
    private ItemStack targetTransportItem = ItemStack.EMPTY;
    private long transportRollSeed;

    public FluidSpoutTileEntity() {
        tank.setCapacity(1000);
    }

    @Override
    public void update() {
        if (world == null) return;
        if (processingTicks >= 0) {
            if (!world.isRemote) {
                if (processingTicks == 5) {
                    if (targetBlock) finishBlockProcessing();
                    else if (targetTransport && !finishTransportProcessing()) return;
                }
                markDirty();
            } else if (processingTicks >= 8) {
                spawnFluidParticle();
            }
            processingTicks--;
            if (processingTicks < 0) {
                targetBlock = false;
                targetTransport = false;
                targetTransportItem = ItemStack.EMPTY;
            }
            return;
        }
        if (world.isRemote || tank.getFluidAmount() <= 0 || !world.isBlockLoaded(pos.down(2))) return;

        if (getBlockFillAmount() > 0) {
            targetBlock = true;
            startProcessing();
            return;
        }
        TileEntity tile = world.getTileEntity(pos.down(2));
        if (tile instanceof TransportedItemHolder && canFill(((TransportedItemHolder) tile).getTransportedItem())) {
            TransportedItemHolder holder = (TransportedItemHolder) tile;
            targetTransport = true;
            targetTransportItem = holder.getTransportedItem().copy();
            startProcessing();
            return;
        }
    }

    public float getProcessingTicks(float partialTicks) {
        return processingTicks < 0 ? -1.0F : processingTicks - partialTicks;
    }

    @Override public boolean holdTransportedItem(TransportedItemHolder holder) {
        if (world == null || world.isRemote) return false;
        ItemStack item = holder.getTransportedItem();
        if (!FillingRecipes.isCandidate(item)) return false;
        FluidStack fluid = tank.getFluid();
        if (fluid == null || fluid.amount <= 0) return true;
        if (!canFill(item)) {
            FluidTank fullTank = new FluidTank(tank.getCapacity());
            FluidStack full = fluid.copy(); full.amount = tank.getCapacity();
            fullTank.setFluid(full);
            return FillingRecipes.transportPlan(item, fullTank, tank.getCapacity()) != null;
        }
        if (processingTicks >= 0) return true;
        targetTransport = true;
        targetTransportItem = item.copy();
        startProcessing();
        return true;
    }

    private void startProcessing() {
        processingTicks = PROCESSING_TIME;
        if (targetTransport) transportRollSeed = ThreadLocalRandom.current().nextLong();
        syncProcessing();
        world.playSound(null, pos, SoundEvents.BLOCK_BREWING_STAND_BREW,
                SoundCategory.BLOCKS, 0.4F, 1.1F);
    }

    private void finishBlockProcessing() {
        int amount = getBlockFillAmount();
        if (amount <= 0) return;
        BlockPos target = pos.down(2);
        IBlockState state = world.getBlockState(target);
        IBlockState next;
        if (state.getBlock() == Blocks.CAULDRON) {
            if (tank.getFluid() != null && tank.getFluid().getFluid() == FluidRegistry.LAVA) {
                Block lavaCauldron = Block.getBlockFromName("farmers_future_delight:lava_cauldron");
                if (lavaCauldron == null || lavaCauldron == Blocks.AIR) return;
                next = lavaCauldron.getDefaultState();
            } else {
                next = state.withProperty(BlockCauldron.LEVEL, state.getValue(BlockCauldron.LEVEL) + 1);
            }
        } else if (state.getBlock() == Blocks.FARMLAND) {
            next = state.withProperty(BlockFarmland.MOISTURE, state.getValue(BlockFarmland.MOISTURE) + 1);
        } else return;
        if (world.setBlockState(target, next, 3)) {
            tank.drain(amount, true);
            syncProcessing();
        }
    }

    /** False keeps the current operation waiting at the commit point for output space. */
    private boolean finishTransportProcessing() {
        TileEntity tile = world.getTileEntity(pos.down(2));
        if (!(tile instanceof TransportedItemHolder)) return true;
        TransportedItemHolder holder = (TransportedItemHolder) tile;
        ItemStack original = holder.getTransportedItem();
        if (original.isEmpty() || targetTransportItem.isEmpty()
                || !ItemStack.areItemsEqual(original, targetTransportItem)
                || !ItemStack.areItemStackTagsEqual(original, targetTransportItem)) return true;

        IFluidHandler source = getFluidHandler();
        FillingRecipes.Plan plan = FillingRecipes.transportPlan(original, source, tank.getCapacity());
        if (plan == null) return true;
        // A blocked slot must not reroll weighted assembly products while waiting.
        ItemStack result = plan.result(new Random(transportRollSeed));
        if (result.isEmpty()) return true;
        boolean reuseInput = plan.reuseInput();
        if (reuseInput && !holder.canReturnInput(result)) return false;
        if (!plan.drain(source)) return true;
        holder.processOne(result, reuseInput);
        com.cogwork.cogworkbridge.content.advancement.AllAdvancements.food(this, result);
        com.cogwork.cogworkbridge.content.advancement.AllAdvancements.awardAt(world, pos, "spout");
        syncProcessing();
        return true;
    }

    private boolean canFill(ItemStack stack) {
        return FillingRecipes.transportPlan(stack, getFluidHandler(), tank.getCapacity()) != null;
    }

    public boolean canInteractWithContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        FluidStack contents = FluidContainerHelper.contents(stack);
        return contents != null || FluidContainerHelper.canFill(stack, getFluidHandler(), tank.getCapacity());
    }

    @Nullable
    public ItemStack interactWithContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        FluidStack contents = FluidContainerHelper.contents(stack);
        if (contents != null) return FluidContainerHelper.empty(stack, getFluidHandler(), contents);
        return FluidContainerHelper.fill(stack, getFluidHandler(), tank.getCapacity());
    }

    private int getBlockFillAmount() {
        FluidStack fluid = tank.getFluid();
        if (fluid == null) return 0;
        IBlockState state = world.getBlockState(pos.down(2));
        if (fluid.getFluid() == FluidRegistry.LAVA && state.getBlock() == Blocks.CAULDRON
                && state.getValue(BlockCauldron.LEVEL) == 0 && fluid.amount >= 1000) {
            Block lavaCauldron = Block.getBlockFromName("farmers_future_delight:lava_cauldron");
            return lavaCauldron == null || lavaCauldron == Blocks.AIR ? 0 : 1000;
        }
        if (fluid.getFluid() != FluidRegistry.WATER) return 0;
        if (state.getBlock() == Blocks.CAULDRON
                && state.getValue(BlockCauldron.LEVEL) < 3 && fluid.amount >= 250) return 250;
        if (state.getBlock() == Blocks.FARMLAND
                && state.getValue(BlockFarmland.MOISTURE) < 7 && fluid.amount >= 100) return 100;
        return 0;
    }

    private void spawnFluidParticle() {
        FluidStack fluid = tank.getFluid();
        if (fluid == null) return;
        com.cogwork.cogworkbridge.CogworkBridge.proxy.spawnFluidParticle(world, fluid,
                pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0, -0.1D, 0);
    }

    private void syncProcessing() {
        markDirty();
        if (world != null && !world.isRemote)
            world.notifyBlockUpdate(pos, world.getBlockState(pos), world.getBlockState(pos), 2);
    }

    @Override public AxisAlignedBB getRenderBoundingBox() {
        return super.getRenderBoundingBox().expand(0, -2, 0);
    }

    @Override public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && facing == EnumFacing.DOWN) return false;
        return super.hasCapability(capability, facing);
    }

    @Nullable
    @Override public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && facing == EnumFacing.DOWN) return null;
        return super.getCapability(capability, facing);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("ProcessingTicks", processingTicks);
        tag.setBoolean("ProcessingBlock", targetBlock);
        tag.setBoolean("ProcessingTransport", targetTransport);
        if (targetTransport) tag.setLong("ProcessingTransportRollSeed", transportRollSeed);
        if (!targetTransportItem.isEmpty())
            tag.setTag("ProcessingTransportItem", targetTransportItem.writeToNBT(new NBTTagCompound()));
        return tag;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        processingTicks = tag.hasKey("ProcessingTicks")
                ? Math.max(-1, Math.min(PROCESSING_TIME, tag.getInteger("ProcessingTicks"))) : -1;
        targetBlock = tag.getBoolean("ProcessingBlock");
        targetTransport = tag.getBoolean("ProcessingTransport");
        transportRollSeed = tag.hasKey("ProcessingTransportRollSeed", 4) ? tag.getLong("ProcessingTransportRollSeed")
                : targetTransport ? ThreadLocalRandom.current().nextLong() : 0L;
        targetTransportItem = tag.hasKey("ProcessingTransportItem", 10)
                ? new ItemStack(tag.getCompoundTag("ProcessingTransportItem")) : ItemStack.EMPTY;
    }
}
