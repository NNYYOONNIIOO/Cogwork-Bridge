package com.cogwork.cogworkbridge.content.fluids;

import com.cogwork.cogworkbridge.content.processing.AssemblyLineRecipes;
import com.cogwork.cogworkbridge.content.processing.ObsidianSheetSequence;
import com.cogwork.cogworkbridge.content.processing.RecipeControl;
import com.cogwork.cogworkbridge.content.processing.ScriptedAssemblyRecipes;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.google.common.collect.ImmutableList;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/** Upstream filling recipes using items and fluids present in 1.12. */
final class FillingRecipes {
    private static final int GRASS_WATER = 500;
    private FillingRecipes() { }

    static final class Plan {
        private final FluidStack fluid;
        private final boolean reuseInput;
        private final Function<Random, ItemStack> output;

        private Plan(FluidStack fluid, boolean reuseInput, Function<Random, ItemStack> output) {
            this.fluid = fluid.copy();
            this.reuseInput = reuseInput;
            this.output = output;
        }

        boolean reuseInput() { return reuseInput; }
        ItemStack result(Random random) { return output.apply(random); }

        boolean drain(IFluidHandler source) {
            FluidStack used = source.drain(fluid, true);
            return used != null && used.amount == fluid.amount && used.isFluidEqual(fluid);
        }
    }

    static boolean isCandidate(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (assembly(stack, null) != null) return true;
        if (ScriptedAssemblyRecipes.inProgress(stack)) return false;
        return UpstreamProcessingRecipes.find("filling", stack) != null
                || ObsidianSheetSequence.isPowder(stack) || isDirt(stack) || FluidContainerHelper.canPossiblyFill(stack);
    }

    private static boolean isDirt(ItemStack stack) {
        return stack.getItem() == Item.getItemFromBlock(Blocks.DIRT) && stack.getMetadata() == 0;
    }

    private static boolean canDrain(IFluidHandler source, FluidStack fluid) {
        FluidStack available = source.drain(fluid, false);
        return available != null && available.amount >= fluid.amount && available.isFluidEqual(fluid);
    }

    @Nullable private static Plan recipePlan(ItemStack stack, IFluidHandler source) {
        if (stack.isEmpty()) return null;
        boolean inProgress = ScriptedAssemblyRecipes.inProgress(stack);
        ScriptedAssemblyRecipes.Match match = assembly(stack, source);
        if (match != null) return new Plan(match.step().fluid(), !inProgress && match.reuseInput(), match::result);
        if (inProgress) return null;

        for (UpstreamProcessingRecipes.Recipe recipe : UpstreamProcessingRecipes.all("filling")) {
            FluidStack fluid = recipe.fluid();
            if (fluid == null || fluid.amount <= 0 || recipe.outputs().size() != 1
                    || recipe.outputs().get(0).chance() < 1F || !recipe.matches(stack) || !canDrain(source, fluid)) continue;
            ItemStack result = recipe.outputs().get(0).stack();
            return new Plan(fluid, recipe.reuseInput(), random -> result.copy());
        }
        if (ObsidianSheetSequence.isPowder(stack)) {
            FluidStack lava = new FluidStack(FluidRegistry.LAVA, 500);
            ItemStack result = ObsidianSheetSequence.filled();
            return canDrain(source, lava) && allowed(stack, result, lava)
                    ? new Plan(lava, false, random -> result.copy()) : null;
        }
        if (!isDirt(stack)) return null;
        FluidStack water = source.drain(GRASS_WATER, false);
        if (water == null || water.getFluid() != FluidRegistry.WATER || water.amount < GRASS_WATER) return null;
        ItemStack result = new ItemStack(Blocks.GRASS);
        return allowed(stack, result, new FluidStack(FluidRegistry.WATER, GRASS_WATER))
                ? new Plan(new FluidStack(water, GRASS_WATER), false, random -> result.copy()) : null;
    }

    static boolean canFill(ItemStack stack, IFluidHandler source) {
        return recipePlan(stack, source) != null;
    }

    static ItemStack fill(ItemStack stack, IFluidHandler source) {
        Plan plan = recipePlan(stack, source);
        if (plan == null) return ItemStack.EMPTY;
        ItemStack result = plan.result(ThreadLocalRandom.current());
        return !result.isEmpty() && plan.drain(source) ? result : ItemStack.EMPTY;
    }

    @Nullable static ScriptedAssemblyRecipes.Match assembly(ItemStack input, @Nullable IFluidHandler source) {
        return ScriptedAssemblyRecipes.find(AssemblyLineRecipes.Operation.FILL, input, ItemStack.EMPTY, source);
    }

    static boolean allowed(ItemStack input, ItemStack output, FluidStack fluid) {
        return RecipeControl.allowed(new RecipeControl.View(
                "filling", "", ImmutableList.of(ImmutableList.of(input)), ImmutableList.of(), ImmutableList.of(output), ImmutableList.of(fluid), null));
    }

    @Nullable static Plan transportPlan(ItemStack input, IFluidHandler source, int capacity) {
        Plan plan = recipePlan(input, source);
        if (plan != null || input.isEmpty() || ScriptedAssemblyRecipes.inProgress(input)) return plan;
        for (IFluidTankProperties property : source.getTankProperties()) {
            FluidStack available = property.getContents();
            if (available == null || available.amount <= 0) continue;
            // Work on a copy so the fallback can produce the actual container without touching the spout.
            FluidTank simulated = new FluidTank(capacity);
            simulated.setFluid(available.copy());
            ItemStack result = FluidContainerHelper.fill(input, simulated, capacity);
            int used = available.amount - simulated.getFluidAmount();
            if (result == null || result.isEmpty() || used <= 0) continue;
            FluidStack fluid = new FluidStack(available, used);
            if (allowed(input, result, fluid) && canDrain(source, fluid)) return new Plan(fluid, false, random -> result.copy());
        }
        return null;
    }
}
