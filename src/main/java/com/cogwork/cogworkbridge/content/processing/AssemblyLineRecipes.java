package com.cogwork.cogworkbridge.content.processing;

import java.util.Objects;
import com.cogwork.cogworkbridge.registry.AllBlocks;
import com.cogwork.cogworkbridge.registry.AllItems;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The assembly lines currently implemented by the spout, press and deployer. */
public final class AssemblyLineRecipes {
    public static final String PRECISION_STEP = "AssemblyStep";
    private AssemblyLineRecipes() { }

    public enum Kind { PRECISION, STURDY_SHEET, TRACK }
    public enum Operation { DEPLOY, FILL, PRESS }
    public static final class Step {
        private final Operation operation;
        private final List<ItemStack> items;
        private final @Nullable FluidStack fluid;

        public Step(Operation operation, List<ItemStack> items, @Nullable FluidStack fluid) {
            this.operation = operation;
            this.items = items;
            this.fluid = fluid;
        }

        public Operation operation() { return operation; }
        public List<ItemStack> items() { return items; }
        public @Nullable FluidStack fluid() { return fluid; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Step)) return false;
            Step other = (Step) obj;
            return Objects.equals(operation, other.operation)
                    && Objects.equals(items, other.items)
                    && Objects.equals(fluid, other.fluid);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(operation);
            result = 31 * result + Objects.hashCode(items);
            return 31 * result + Objects.hashCode(fluid);
        }

        @Override
        public String toString() {
            return "Step[operation=" + operation + ", items=" + items + ", fluid=" + fluid + "]";
        }
    }
    public static final class Output {
        private final ItemStack stack;
        private final float chance;

        public Output(ItemStack stack, float chance) {
            this.stack = stack;
            this.chance = chance;
        }

        public ItemStack stack() { return stack; }
        public float chance() { return chance; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Output)) return false;
            Output other = (Output) obj;
            return Objects.equals(stack, other.stack)
                    && Float.compare(chance, other.chance) == 0;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(stack);
            return 31 * result + Float.hashCode(chance);
        }

        @Override
        public String toString() {
            return "Output[stack=" + stack + ", chance=" + chance + "]";
        }
    }
    public static final class Recipe {
        private final Kind kind;
        private final List<ItemStack> input;
        private final ItemStack transitional;
        private final List<Step> steps;
        private final int loops;
        private final List<Output> outputs;

        public Recipe(Kind kind, List<ItemStack> input, ItemStack transitional, List<Step> steps, int loops, List<Output> outputs) {
            this.kind = kind;
            this.input = input;
            this.transitional = transitional;
            this.steps = steps;
            this.loops = loops;
            this.outputs = outputs;
        }

        public Kind kind() { return kind; }
        public List<ItemStack> input() { return input; }
        public ItemStack transitional() { return transitional; }
        public List<Step> steps() { return steps; }
        public int loops() { return loops; }
        public List<Output> outputs() { return outputs; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Recipe)) return false;
            Recipe other = (Recipe) obj;
            return Objects.equals(kind, other.kind)
                    && Objects.equals(input, other.input)
                    && Objects.equals(transitional, other.transitional)
                    && Objects.equals(steps, other.steps)
                    && loops == other.loops
                    && Objects.equals(outputs, other.outputs);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(kind);
            result = 31 * result + Objects.hashCode(input);
            result = 31 * result + Objects.hashCode(transitional);
            result = 31 * result + Objects.hashCode(steps);
            result = 31 * result + loops;
            return 31 * result + Objects.hashCode(outputs);
        }

        @Override
        public String toString() {
            return "Recipe[kind=" + kind + ", input=" + input + ", transitional=" + transitional + ", steps=" + steps
                    + ", loops=" + loops + ", outputs=" + outputs + "]";
        }
    }
    public static final class Progress {
        private final Kind kind;
        private final int completed;
        private final int total;

        public Progress(Kind kind, int completed, int total) {
            this.kind = kind;
            this.completed = completed;
            this.total = total;
        }

        public Kind kind() { return kind; }
        public int completed() { return completed; }
        public int total() { return total; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Progress)) return false;
            Progress other = (Progress) obj;
            return Objects.equals(kind, other.kind)
                    && completed == other.completed
                    && total == other.total;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(kind);
            result = 31 * result + completed;
            return 31 * result + total;
        }

        @Override
        public String toString() {
            return "Progress[kind=" + kind + ", completed=" + completed + ", total=" + total + "]";
        }
    }

    public static List<Recipe> all() {
        List<Recipe> result = new ArrayList<>();
        for (Recipe recipe : builtins()) if (ScriptedAssemblyRecipes.allowBuiltin(recipe.kind())) result.add(recipe);
        for (ScriptedAssemblyRecipes.Line line : ScriptedAssemblyRecipes.all()) result.add(line.display());
        return result;
    }
    public static List<Recipe> builtins() {
        List<Output> precisionOutputs = Arrays.asList(
                new Output(new ItemStack(AllItems.PRECISION_MECHANISM), 120F / 150F),
                new Output(new ItemStack(AllItems.GOLDEN_SHEET), 8F / 150F),
                new Output(new ItemStack(AllItems.ANDESITE_ALLOY), 8F / 150F),
                new Output(new ItemStack(AllBlocks.COGWHEEL), 5F / 150F),
                new Output(new ItemStack(Items.GOLD_NUGGET), 3F / 150F),
                new Output(new ItemStack(AllBlocks.SHAFT), 2F / 150F),
                new Output(new ItemStack(AllItems.CRUSHED_RAW_GOLD), 2F / 150F),
                new Output(new ItemStack(Items.IRON_INGOT), 1F / 150F),
                new Output(new ItemStack(Items.CLOCK), 1F / 150F));
        return Arrays.asList(
                new Recipe(Kind.PRECISION, ore("plateGold", new ItemStack(AllItems.GOLDEN_SHEET)),
                        new ItemStack(AllItems.INCOMPLETE_PRECISION_MECHANISM), steps(Kind.PRECISION), 5, precisionOutputs),
                new Recipe(Kind.STURDY_SHEET, ore("dustObsidian", new ItemStack(AllItems.POWDERED_OBSIDIAN)),
                        new ItemStack(AllItems.UNPROCESSED_OBSIDIAN_SHEET), steps(Kind.STURDY_SHEET), 1,
                        Collections.singletonList(new Output(new ItemStack(AllItems.STURDY_SHEET), 1F))),
                new Recipe(Kind.TRACK, com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.sleepers(),
                        new ItemStack(AllItems.INCOMPLETE_TRACK), steps(Kind.TRACK), 1,
                        Collections.singletonList(new Output(new ItemStack(AllBlocks.TRACK), 1F))));
    }

    public static List<Step> steps(Kind kind) {
        if (kind == Kind.TRACK) return Arrays.asList(
                new Step(Operation.DEPLOY, com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.nuggets(), null),
                new Step(Operation.DEPLOY, com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.nuggets(), null),
                new Step(Operation.PRESS, Collections.emptyList(), null));
        if (kind == Kind.PRECISION) return Arrays.asList(
                new Step(Operation.DEPLOY, Collections.singletonList(new ItemStack(AllBlocks.COGWHEEL)), null),
                new Step(Operation.DEPLOY, Collections.singletonList(new ItemStack(AllBlocks.LARGE_COGWHEEL)), null),
                new Step(Operation.DEPLOY, ore("nuggetIron", new ItemStack(Items.IRON_NUGGET)), null));
        return Arrays.asList(new Step(Operation.FILL, Collections.emptyList(), new FluidStack(FluidRegistry.LAVA, 500)),
                new Step(Operation.PRESS, Collections.emptyList(), null),
                new Step(Operation.PRESS, Collections.emptyList(), null));
    }

    private static List<ItemStack> ore(String name, ItemStack fallback) {
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack stack : OreDictionary.getOres(name)) if (!stack.isEmpty()) result.add(stack.copy());
        if (result.isEmpty()) result.add(fallback);
        return result;
    }

    @Nullable public static Progress progress(ItemStack stack) {
        if (stack.isEmpty()) return null;
        NBTTagCompound tag = stack.getTagCompound();
        if (stack.getItem() == AllItems.INCOMPLETE_TRACK) {
            int completed = com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.stage(stack);
            return new Progress(Kind.TRACK, completed, 3);
        }
        if (stack.getItem() == AllItems.INCOMPLETE_PRECISION_MECHANISM) {
            int completed = tag == null ? 0 : tag.getInteger(PRECISION_STEP);
            return new Progress(Kind.PRECISION, Math.max(0, Math.min(14, completed)), 15);
        }
        if (stack.getItem() == AllItems.UNPROCESSED_OBSIDIAN_SHEET) {
            int presses = tag == null ? 0 : tag.getInteger(ObsidianSheetSequence.STEP);
            return new Progress(Kind.STURDY_SHEET, 1 + Math.max(0, Math.min(1, presses)), 3);
        }
        return null;
    }
}
