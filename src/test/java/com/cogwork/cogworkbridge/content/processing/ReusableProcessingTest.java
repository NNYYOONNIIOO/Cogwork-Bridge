package com.cogwork.cogworkbridge.content.processing;

import com.cogwork.cogworkbridge.content.logistics.depot.DepotTileEntity;
import com.cogwork.cogworkbridge.content.processing.basin.BasinTileEntity;
import com.cogwork.cogworkbridge.content.processing.mixer.MixingRecipes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReusableProcessingTest {
    @BeforeAll static void setupMinecraft() { Bootstrap.register(); }

    @Test
    void aConsumedIngredientAndACatalystCannotShareOneUnit() {
        BasinTileEntity basin = new BasinTileEntity();
        ItemStack catalyst = new ItemStack(Items.STICK).setStackDisplayName("Tagged catalyst");
        List<ItemStack> reusable = new RecipeControl.Choices(Collections.singletonList(catalyst),
                stack -> ItemStack.areItemsEqual(catalyst, stack) && ItemStack.areItemStackTagsEqual(catalyst, stack), true);
        List<List<ItemStack>> ingredients = Arrays.asList(reusable, Collections.singletonList(new ItemStack(Items.STICK)));
        basin.getInputItems().setStackInSlot(0, catalyst.copy());
        assertNull(MixingRecipes.matchConsumption(basin, ingredients));

        ItemStack two = catalyst.copy(); two.setCount(2);
        basin.getInputItems().setStackInSlot(0, two);
        int[] counts = MixingRecipes.matchConsumption(basin, ingredients);
        assertNotNull(counts);
        assertEquals(1, counts[0]);
        assertTrue(basin.processBatch(counts, Collections.singletonList(new ItemStack(Items.DIAMOND)), false));
        assertTrue(ItemStack.areItemStacksEqual(catalyst, basin.getInputItems().getStackInSlot(0)));
        assertEquals(Items.DIAMOND, basin.getOutputItems().getStackInSlot(0).getItem());
        assertNull(MixingRecipes.matchConsumption(basin, ingredients));
    }

    @Test
    void canMoveABroadCatalystMatchToMakeRoomForAnExactIngredient() {
        BasinTileEntity basin = new BasinTileEntity();
        basin.getInputItems().setStackInSlot(0, new ItemStack(Items.STICK));
        basin.getInputItems().setStackInSlot(1, new ItemStack(Items.BLAZE_ROD));
        List<ItemStack> anyRod = new RecipeControl.Choices(Arrays.asList(new ItemStack(Items.STICK), new ItemStack(Items.BLAZE_ROD)),
                stack -> stack.getItem() == Items.STICK || stack.getItem() == Items.BLAZE_ROD, true);
        int[] counts = MixingRecipes.matchConsumption(basin, Arrays.asList(anyRod, Collections.singletonList(new ItemStack(Items.STICK))));
        assertArrayEquals(new int[]{1, 0, 0, 0, 0, 0, 0, 0, 0}, counts);
    }

    @Test
    void returnsTheActualCatalystFromAnOffsetMirroredMechanicalPattern() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack tool = new ItemStack(Items.IRON_PICKAXE, 1, 18).setStackDisplayName("Real tool");
        List<ItemStack> catalyst = new RecipeControl.Choices(Collections.singletonList(new ItemStack(Items.IRON_PICKAXE)),
                stack -> stack.getItem() == Items.IRON_PICKAXE, true);
        UpstreamProcessingRecipes.MechanicalRecipe recipe = new UpstreamProcessingRecipes.MechanicalRecipe("test", 2, 1,
                Arrays.asList(catalyst, Collections.singletonList(stick)), new ItemStack(Items.DIAMOND), true);
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override public boolean canInteractWith(EntityPlayer player) { return false; }
        }, 3, 2);
        grid.setInventorySlotContents(4, stick);
        grid.setInventorySlotContents(5, tool);
        List<ItemStack> result = recipe.craftResults(grid);
        assertEquals(2, result.size());
        assertEquals(Items.DIAMOND, result.get(0).getItem());
        assertTrue(ItemStack.areItemStacksEqual(tool, result.get(1)));
        assertNotSame(tool, result.get(1));
    }

    @Test
    void depotReturnsReusableInputOnlyIfItCanStoreAllOutputs() {
        DepotTileEntity depot = new DepotTileEntity();
        ItemStack tool = new ItemStack(Items.IRON_PICKAXE, 1, 9).setStackDisplayName("Original");
        assertTrue(depot.insertItem(0, tool, false).isEmpty());
        List<ItemStack> oversized = Collections.nCopies(8, new ItemStack(Items.DIAMOND, 64));
        assertFalse(depot.canReturnInput(oversized));
        depot.processOne(oversized, true);
        assertTrue(ItemStack.areItemStacksEqual(tool, depot.getTransportedItem()));
        assertTrue(depot.getStackInSlot(1).isEmpty());

        ItemStack diamond = new ItemStack(Items.DIAMOND);
        assertTrue(depot.canReturnInput(diamond));
        depot.processOne(diamond, true);
        assertTrue(depot.getTransportedItem().isEmpty());
        assertEquals(Items.DIAMOND, depot.getStackInSlot(1).getItem());
        assertTrue(ItemStack.areItemStacksEqual(tool, depot.getStackInSlot(2)));
    }
}
