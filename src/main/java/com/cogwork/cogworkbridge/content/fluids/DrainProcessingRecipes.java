package com.cogwork.cogworkbridge.content.fluids;

import com.cogwork.cogworkbridge.content.processing.RecipeControl;
import com.cogwork.cogworkbridge.content.processing.ScriptedAssemblyRecipes;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.google.common.collect.ImmutableList;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import javax.annotation.Nullable;

final class DrainProcessingRecipes {
    static final int CAPACITY = 1500;
    private DrainProcessingRecipes() { }

    @Nullable static ItemDrainRecipes.Result preview(ItemStack input) {
        // There is no emptying step in scripted assembly. Do not intercept its workpieces.
        if (ScriptedAssemblyRecipes.inProgress(input)) return null;
        return preview(input, true);
    }

    @Nullable static ItemDrainRecipes.Result previewHeld(ItemStack input) {
        // The return channel is machine-only. Leave the existing held-container rules in place.
        return preview(input, false);
    }

    @Nullable private static ItemDrainRecipes.Result preview(ItemStack input, boolean allowReuse) {
        if (input.isEmpty()) return null;
        for (UpstreamProcessingRecipes.Recipe recipe : UpstreamProcessingRecipes.all("emptying")) {
            boolean reuseInput = recipe.reuseInput();
            FluidStack fluid = recipe.fluidOutput();
            if ((!allowReuse && reuseInput) || fluid == null || fluid.amount <= 0 || fluid.amount > CAPACITY
                    || recipe.outputs().size() != 1 || recipe.outputs().get(0).chance() < 1F || !recipe.matches(input)) continue;
            return new ItemDrainRecipes.Result(recipe.outputs().get(0).stack().copy(), fluid.copy(), reuseInput);
        }
        FluidStack fluid = FluidContainerHelper.contents(input);
        if (fluid == null || fluid.amount <= 0 || fluid.amount > CAPACITY) return null;
        FluidTank tank = new FluidTank(CAPACITY);
        ItemStack result = FluidContainerHelper.empty(input, tank, fluid);
        if (result == null || !RecipeControl.allowed(new RecipeControl.View("emptying", "", ImmutableList.of(ImmutableList.of(input)),
                ImmutableList.of(), ImmutableList.of(result), ImmutableList.of(), fluid))) return null;
        return new ItemDrainRecipes.Result(result.copy(), fluid.copy());
    }
}
