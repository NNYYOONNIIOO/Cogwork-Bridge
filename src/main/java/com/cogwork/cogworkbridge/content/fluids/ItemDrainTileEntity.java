package com.cogwork.cogworkbridge.content.fluids;

import com.cogwork.cogworkbridge.vendor.movingworld.common.entity.EntityMovingWorld;
import net.minecraft.world.World;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity;
import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionWorld;
import com.cogwork.cogworkbridge.content.logistics.belt.BeltTileEntity;
import com.cogwork.cogworkbridge.vendor.movingworld.common.chunk.mobilechunk.world.FakeWorld;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;

public final class ItemDrainTileEntity extends FluidTankTileEntity {
    private static final int PROCESSING_TIME = 20;
    private static final int DRAIN_TICK = 5;
    private static final float MOVEMENT_PER_TICK = 1.0F / 8.0F;

    private ItemStack heldItem = ItemStack.EMPTY;
    // One scripted container plus one returned input; both must leave before accepting another batch.
    private ItemStack pendingOutput = ItemStack.EMPTY;
    private EnumFacing travelDirection = EnumFacing.SOUTH;
    private float itemPosition;
    private float previousItemPosition;
    private int processingTicks;
    private final IItemHandler[] itemHandlers = new IItemHandler[6];
    private final IFluidHandler output = new IFluidHandler() {
        @Override public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[]{new FluidTankProperties(getFluid(), getCapacity(), false, true)};
        }
        @Override public int fill(FluidStack resource, boolean doFill) { return 0; }
        @Override public FluidStack drain(FluidStack resource, boolean doDrain) {
            return getFluidHandler().drain(resource, doDrain);
        }
        @Override public FluidStack drain(int maxDrain, boolean doDrain) {
            return getFluidHandler().drain(maxDrain, doDrain);
        }
    };

    public ItemDrainTileEntity() {
        tank.setCapacity(DrainProcessingRecipes.CAPACITY);
        for (EnumFacing side : EnumFacing.HORIZONTALS) itemHandlers[side.getIndex()] = new ItemPort(side);
    }

    @Override
    public void update() {
        if (world == null) return;
        previousItemPosition = itemPosition;
        if (heldItem.isEmpty()) {
            processingTicks = 0;
            return;
        }
        if (processingTicks > 0) {
            if (processingTicks == DRAIN_TICK) {
                // The client waits for the server's commit or cancellation packet.
                if (!world.isRemote) finishProcessing();
                return;
            }
            processingTicks--;
            if (!world.isRemote) markDirty();
            return;
        }

        itemPosition = Math.min(1.0F, itemPosition + MOVEMENT_PER_TICK);
        if (!world.isRemote) {
            markDirty();
            if (previousItemPosition < 0.5F && itemPosition >= 0.5F && heldItem.getCount() == 1
                    && DrainProcessingRecipes.preview(heldItem) != null) {
                itemPosition = 0.5F;
                processingTicks = PROCESSING_TIME;
                syncItem();
            } else if (itemPosition >= 1.0F) {
                exportItem();
            }
        }
    }

    private void finishProcessing() {
        ItemDrainRecipes.Result plan = heldItem.getCount() == 1 ? DrainProcessingRecipes.preview(heldItem) : null;
        if (plan == null) {
            processingTicks = 0;
            syncItem();
            return;
        }
        FluidStack fluid = plan.fluid();
        if (!pendingOutput.isEmpty() || tank.fill(fluid, false) != fluid.amount) return;
        ItemStack input = heldItem;
        ItemStack container = plan.container();
        ItemStack returned = ItemStack.EMPTY;
        if (plan.reuseInput()) {
            returned = input.copy();
            returned.setCount(1);
        }
        // Ordinary drain recipes already have room for their single output in the held slot.
        if (plan.reuseInput() && !canExportOutputs(container, returned)) return;

        // Publish the batch and advance past the commit tick before the tank's change callback.
        heldItem = container.isEmpty() ? returned : container;
        pendingOutput = container.isEmpty() ? ItemStack.EMPTY : returned;
        processingTicks = DRAIN_TICK - 1;
        if (tank.fill(fluid, true) != fluid.amount) {
            heldItem = input;
            pendingOutput = ItemStack.EMPTY;
            processingTicks = DRAIN_TICK;
            return;
        }
        syncItem();
        com.cogwork.cogworkbridge.content.advancement.AllAdvancements.awardAt(world, pos, "drain");
    }

    public ItemStack getHeldItemStack() { return heldItem; }
    public EnumFacing getTravelDirection() { return travelDirection; }
    public float getItemPosition(float partialTicks) {
        return previousItemPosition + (itemPosition - previousItemPosition) * partialTicks;
    }

    public boolean tryDrainHeldItem(EntityPlayer player, EnumHand hand) {
        if (world == null || world.isRemote) return false;
        ItemStack held = player.getHeldItem(hand);
        ItemDrainRecipes.Result plan = DrainProcessingRecipes.previewHeld(held);
        if (plan == null) return false;
        FluidStack fluid = plan.fluid();
        IFluidHandler handler = getFluidHandler();
        if (handler.fill(fluid, false) != fluid.amount || handler.fill(fluid, true) != fluid.amount) return false;
        if (!player.capabilities.isCreativeMode) {
            ItemStack returned = plan.container().copy();
            if (held.getCount() == 1) player.setHeldItem(hand, returned);
            else {
                held.shrink(1);
                ItemHandlerHelper.giveItemToPlayer(player, returned);
            }
        }
        return true;
    }

    public boolean takeHeldItem(EntityPlayer player) {
        if (heldItem.isEmpty()) return false;
        ItemStack taken = heldItem;
        setOutputRemainder(ItemStack.EMPTY);
        ItemHandlerHelper.giveItemToPlayer(player, taken);
        return true;
    }

    public void tryInsertItemEntity(EntityItem entity) {
        if (world == null || world.isRemote || entity.isDead || !heldItem.isEmpty()) return;
        ItemStack stack = entity.getItem();
        EnumFacing direction = EnumFacing.getFacingFromVector((float) entity.motionX, 0, (float) entity.motionZ);
        if (direction.getAxis().isVertical()) direction = EnumFacing.SOUTH;
        ItemStack remainder = insert(stack, direction, 0.49F, false);
        if (remainder.isEmpty()) entity.setDead();
        else if (remainder.getCount() != stack.getCount()) entity.setItem(remainder);
    }

    public void dropHeldItem() {
        if (world == null || world.isRemote) return;
        ItemStack held = heldItem;
        ItemStack queued = pendingOutput;
        heldItem = pendingOutput = ItemStack.EMPTY;
        dropItem(held);
        dropItem(queued);
    }

    @Override public void prepareForContraptionRemoval(ContraptionWorld localWorld) {
        super.prepareForContraptionRemoval(localWorld);
        // Bearing removal already collects the visible held stack, but not the second output.
        if (localWorld != null && !localWorld.isRemote && !pendingOutput.isEmpty()) {
            ItemStack queued = pendingOutput;
            pendingOutput = ItemStack.EMPTY;
            localWorld.spawnCapturedDrop(pos, queued);
        }
    }

    private void dropItem(ItemStack stack) {
        if (stack.isEmpty()) return;
        if (world instanceof ContraptionWorld) {
            ((ContraptionWorld) world).spawnCapturedDrop(pos, stack);
        } else if (world instanceof FakeWorld) {
            EntityMovingWorld entity = ((FakeWorld) world).getMobileChunk().getEntityMovingWorld();
            if (entity instanceof BearingContraptionEntity) {
                ((BearingContraptionEntity) entity).spawnDrop(pos, java.util.Collections.singletonList(stack));
            }
        } else {
            net.minecraft.inventory.InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
    }

    private ItemStack insert(ItemStack stack, EnumFacing direction, float position, boolean simulate) {
        if (!heldItem.isEmpty() || !pendingOutput.isEmpty() || stack.isEmpty()) return stack;
        ItemStack unit = stack.copy();
        unit.setCount(1);
        int accepted = DrainProcessingRecipes.preview(unit) == null ? Math.min(stack.getCount(), stack.getMaxStackSize()) : 1;
        ItemStack remainder = stack.copy();
        remainder.shrink(accepted);
        if (!simulate) {
            heldItem = stack.copy();
            heldItem.setCount(accepted);
            travelDirection = direction;
            itemPosition = previousItemPosition = position;
            processingTicks = 0;
            syncItem();
        }
        return remainder;
    }

    private boolean canExportOutputs(ItemStack container, ItemStack returned) {
        if (container.isEmpty() && returned.isEmpty()) return true;
        BlockPos targetPos = pos.offset(travelDirection);
        if (!world.isBlockLoaded(targetPos)) return false;
        TileEntity target = world.getTileEntity(targetPos);
        // A belt or single-slot target may accept the two stacks in separate transfers.
        return canExport(container, target, targetPos) && canExport(returned, target, targetPos);
    }

    private boolean canExport(ItemStack stack, @Nullable TileEntity target, BlockPos targetPos) {
        if (stack.isEmpty()) return true;
        ItemStack remainder = insertIntoTarget(target, stack, true);
        return remainder == null ? canEjectAt(targetPos) : remainder.getCount() < stack.getCount();
    }

    @Nullable private ItemStack insertIntoTarget(@Nullable TileEntity target, ItemStack stack, boolean simulate) {
        if (target instanceof BeltTileEntity) {
            return ((BeltTileEntity) target).insertFrom(travelDirection, stack.copy(), simulate);
        }
        IItemHandler handler = target == null ? null : target.getCapability(
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, travelDirection.getOpposite());
        return handler == null ? null : ItemHandlerHelper.insertItem(handler, stack.copy(), simulate);
    }

    private boolean canEjectAt(BlockPos targetPos) {
        return !world.getBlockState(targetPos).isSideSolid(world, targetPos, travelDirection.getOpposite())
                && (!(world instanceof FakeWorld)
                    || ((FakeWorld) world).getMobileChunk().getEntityMovingWorld() instanceof BearingContraptionEntity);
    }

    private void exportItem() {
        BlockPos targetPos = pos.offset(travelDirection);
        if (!world.isBlockLoaded(targetPos)) return;
        TileEntity target = world.getTileEntity(targetPos);
        ItemStack remainder = insertIntoTarget(target, heldItem, false);
        if (remainder != null) {
            if (remainder.getCount() < heldItem.getCount()) {
                setOutputRemainder(remainder);
                if (target instanceof ItemDrainTileEntity) {
                    com.cogwork.cogworkbridge.content.advancement.AllAdvancements.awardAt(world, pos, "chained_drain");
                }
            }
            return;
        }
        if (!canEjectAt(targetPos)) return;
        Vec3d position = new Vec3d(pos.getX() + 0.5D + travelDirection.getXOffset() * 0.75D,
                pos.getY() + 0.875D, pos.getZ() + 0.5D + travelDirection.getZOffset() * 0.75D);
        Vec3d motion = new Vec3d(travelDirection.getXOffset() * MOVEMENT_PER_TICK, 0.125D,
                travelDirection.getZOffset() * MOVEMENT_PER_TICK);
        net.minecraft.world.World destination = world;
        World fakeCandidate2 = world;
        if (fakeCandidate2 instanceof FakeWorld) {
            FakeWorld fake = (FakeWorld) fakeCandidate2;
            EntityMovingWorld entityCandidate2 = fake.getMobileChunk().getEntityMovingWorld();
            if (!(entityCandidate2 instanceof BearingContraptionEntity)) return;
            BearingContraptionEntity entity = (BearingContraptionEntity) entityCandidate2;
            position = entity.localToWorld(position.add(entity.getAnchor().getX(),
                    entity.getAnchor().getY(), entity.getAnchor().getZ()));
            motion = entity.localFacingVectorToWorld(travelDirection).scale(MOVEMENT_PER_TICK)
                    .add(entity.localFacingVectorToWorld(EnumFacing.UP).scale(0.125D));
            destination = fake.getParentWorld();
        }
        EntityItem item = new EntityItem(destination, position.x, position.y, position.z, heldItem.copy());
        item.motionX = motion.x;
        item.motionY = motion.y;
        item.motionZ = motion.z;
        item.setDefaultPickupDelay();
        if (destination.spawnEntity(item)) setOutputRemainder(ItemStack.EMPTY);
    }

    private void setOutputRemainder(ItemStack remainder) {
        heldItem = remainder;
        if (heldItem.isEmpty()) {
            processingTicks = 0;
            promotePendingOutput();
        }
        syncItem();
    }

    private void promotePendingOutput() {
        if (!heldItem.isEmpty() || pendingOutput.isEmpty()) return;
        heldItem = pendingOutput;
        pendingOutput = ItemStack.EMPTY;
        // Start on the output half, so a reusable item cannot be processed again on this drain.
        itemPosition = previousItemPosition = 0.5F;
        processingTicks = 0;
    }

    private void syncItem() {
        markDirty();
        if (world != null && !world.isRemote)
            world.notifyBlockUpdate(pos, world.getBlockState(pos), world.getBlockState(pos), 2);
    }

    public int comparatorLevel() {
        return tank.getFluidAmount() <= 0 ? 0
                : Math.min(15, 1 + (int) Math.floor(14.0D * tank.getFluidAmount() / tank.getCapacity()));
    }

    @Override public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing side) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return side != EnumFacing.UP;
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return side != null && side.getAxis().isHorizontal();
        return super.hasCapability(capability, side);
    }

    @Nullable
    @Override public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing side) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)
            return side == EnumFacing.UP ? null : CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(output);
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY)
            return side == null || side.getAxis().isVertical() ? null
                    : CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(itemHandlers[side.getIndex()]);
        return super.getCapability(capability, side);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (!heldItem.isEmpty()) tag.setTag("HeldItem", heldItem.writeToNBT(new NBTTagCompound()));
        else tag.removeTag("HeldItem");
        if (!pendingOutput.isEmpty()) tag.setTag("PendingOutput", pendingOutput.writeToNBT(new NBTTagCompound()));
        else tag.removeTag("PendingOutput");
        tag.setByte("ItemDirection", (byte) travelDirection.getIndex());
        tag.setFloat("ItemPosition", itemPosition);
        tag.setInteger("ProcessingTicks", processingTicks);
        return tag;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        heldItem = tag.hasKey("HeldItem", 10) ? new ItemStack(tag.getCompoundTag("HeldItem")) : ItemStack.EMPTY;
        pendingOutput = tag.hasKey("PendingOutput", 10) ? new ItemStack(tag.getCompoundTag("PendingOutput")) : ItemStack.EMPTY;
        travelDirection = EnumFacing.byIndex(tag.getByte("ItemDirection"));
        if (travelDirection.getAxis().isVertical()) travelDirection = EnumFacing.SOUTH;
        itemPosition = previousItemPosition = Math.max(0.0F, Math.min(1.0F, tag.getFloat("ItemPosition")));
        processingTicks = Math.max(0, Math.min(PROCESSING_TIME, tag.getInteger("ProcessingTicks")));
        promotePendingOutput();
    }

    private final class ItemPort implements IItemHandler {
        private final EnumFacing side;
        private ItemPort(EnumFacing side) { this.side = side; }
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return slot == 0 ? heldItem : ItemStack.EMPTY; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 0 ? insert(stack, side.getOpposite(), 0.0F, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != 0 || amount <= 0 || heldItem.isEmpty()) return ItemStack.EMPTY;
            ItemStack extracted = heldItem.copy();
            extracted.setCount(Math.min(amount, heldItem.getCount()));
            if (!simulate) {
                heldItem.shrink(extracted.getCount());
                setOutputRemainder(heldItem);
            }
            return extracted;
        }
        @Override public int getSlotLimit(int slot) { return 64; }
    }
}
