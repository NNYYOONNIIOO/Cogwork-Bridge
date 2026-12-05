package com.cogwork.cogworkbridge.content.processing;

import com.cogwork.cogworkbridge.util.MoreCollectors;
import com.google.common.collect.ImmutableList;
import java.util.Objects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import java.util.*;
import java.util.function.Predicate;

/** Script-defined assembly lines share their progress between all three processing machines. */
public final class ScriptedAssemblyRecipes {
    public static final String TAG = "CogworkBridgeAssembly";
    public static final class Step {
        private final AssemblyLineRecipes.Operation operation;
        private final List<ItemStack> held;
        private final FluidStack fluid;
        private final boolean keepHeld;

        public Step(AssemblyLineRecipes.Operation operation, List<ItemStack> held, FluidStack fluid, boolean keepHeld) {
            this.operation = operation;
            this.held = held;
            this.fluid = fluid;
            this.keepHeld = keepHeld || RecipeControl.isReusable(held);
        }

        public AssemblyLineRecipes.Operation operation() { return operation; }
        public List<ItemStack> held() { return held; }
        public FluidStack fluid() { return fluid; }
        public boolean keepHeld() { return keepHeld; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Step)) return false;
            Step other = (Step) obj;
            return Objects.equals(operation, other.operation)
                    && Objects.equals(held, other.held)
                    && Objects.equals(fluid, other.fluid)
                    && keepHeld == other.keepHeld;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(operation);
            result = 31 * result + Objects.hashCode(held);
            result = 31 * result + Objects.hashCode(fluid);
            return 31 * result + Boolean.hashCode(keepHeld);
        }

        @Override
        public String toString() {
            return "Step[operation=" + operation + ", held=" + held + ", fluid=" + fluid + ", keepHeld=" + keepHeld + "]";
        }
    }
    public static final class Line {
        private final String id;
        private final List<ItemStack> input;
        private final ItemStack transitional;
        private final List<Step> steps;
        private final int loops;
        private final List<AssemblyLineRecipes.Output> outputs;

        public Line(
            String id,
            List<ItemStack> input,
            ItemStack transitional,
            List<Step> steps,
            int loops,
            List<AssemblyLineRecipes.Output> outputs) {
            this.id = id;
            this.input = input;
            this.transitional = transitional;
            this.steps = steps;
            this.loops = loops;
            this.outputs = outputs;
        }

        public String id() { return id; }
        public List<ItemStack> input() { return input; }
        public ItemStack transitional() { return transitional; }
        public List<Step> steps() { return steps; }
        public int loops() { return loops; }
        public List<AssemblyLineRecipes.Output> outputs() { return outputs; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Line)) return false;
            Line other = (Line) obj;
            return Objects.equals(id, other.id)
                    && Objects.equals(input, other.input)
                    && Objects.equals(transitional, other.transitional)
                    && Objects.equals(steps, other.steps)
                    && loops == other.loops
                    && Objects.equals(outputs, other.outputs);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(id);
            result = 31 * result + Objects.hashCode(input);
            result = 31 * result + Objects.hashCode(transitional);
            result = 31 * result + Objects.hashCode(steps);
            result = 31 * result + loops;
            return 31 * result + Objects.hashCode(outputs);
        }

        @Override
        public String toString() {
            return "Line[id=" + id + ", input=" + input + ", transitional=" + transitional + ", steps=" + steps
                    + ", loops=" + loops + ", outputs=" + outputs + "]";
        }

        public RecipeControl.View view() {
            return new RecipeControl.View("assembly", id, ImmutableList.of(input), ImmutableList.of(),
                    outputs.stream().map(AssemblyLineRecipes.Output::stack).collect(MoreCollectors.toUnmodifiableList()), ImmutableList.of(), null);
        }
        public AssemblyLineRecipes.Recipe display() {
            return new AssemblyLineRecipes.Recipe(null, input, transitional,
                    steps.stream().map(s -> new AssemblyLineRecipes.Step(s.operation(), s.held(), s.fluid())).collect(MoreCollectors.toUnmodifiableList()), loops, outputs);
        }
    }
    public static final class Match {
        private final Line line;
        private final int completed;

        public Match(Line line, int completed) {
            this.line = line;
            this.completed = completed;
        }

        public Line line() { return line; }
        public int completed() { return completed; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Match)) return false;
            Match other = (Match) obj;
            return Objects.equals(line, other.line)
                    && completed == other.completed;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(line);
            return 31 * result + completed;
        }

        @Override
        public String toString() {
            return "Match[line=" + line + ", completed=" + completed + "]";
        }

        public Step step() { return line.steps().get(completed % line.steps().size()); }
        public boolean reuseInput() { return completed == 0 && RecipeControl.isReusable(line.input()); }
        public ItemStack result(Random random) {
            if (completed + 1 >= line.steps().size() * line.loops()) {
                if (random == null) return line.outputs().get(0).stack().copy();
                float total = 0; for (AssemblyLineRecipes.Output out : line.outputs()) total += out.chance();
                float selected = random.nextFloat() * total;
                for (AssemblyLineRecipes.Output out : line.outputs()) { selected -= out.chance(); if (selected < 0) return out.stack().copy(); }
                return line.outputs().get(line.outputs().size() - 1).stack().copy();
            }
            ItemStack result = line.transitional().copy(); result.setCount(1);
            NBTTagCompound root = result.hasTagCompound() ? result.getTagCompound().copy() : new NBTTagCompound();
            NBTTagCompound progress = new NBTTagCompound(); progress.setString("Recipe", line.id());
            progress.setInteger("Step", completed + 1); root.setTag(TAG, progress); result.setTagCompound(root);
            return result;
        }
    }
    private static final List<Line> lines = new ArrayList<>();
    private ScriptedAssemblyRecipes() { }
    public static void add(Line line) { lines.removeIf(old -> old.id().equals(line.id())); lines.add(0, line); }
    public static List<Line> all() { return Collections.unmodifiableList(lines); }
    public static void remove(String type, Predicate<RecipeControl.View> filter) {
        if (type.equals("assembly")) lines.removeIf(line -> filter.test(line.view()));
    }
    public static boolean inProgress(ItemStack input) { return input.hasTagCompound() && input.getTagCompound().hasKey(TAG, 10); }
    public static Match find(AssemblyLineRecipes.Operation operation, ItemStack input, ItemStack held, IFluidHandler fluid) {
        if (input.isEmpty()) return null;
        NBTTagCompound progress = inProgress(input) ? input.getTagCompound().getCompoundTag(TAG) : null;
        for (Line line : lines) {
            int step = progress == null ? 0 : progress.getInteger("Step");
            if (progress == null ? !RecipeControl.matches(line.input(), input)
                    : !progress.getString("Recipe").equals(line.id()) || !net.minecraftforge.oredict.OreDictionary.itemMatches(line.transitional(), input, false)) continue;
            if (step < 0 || step >= line.steps().size() * line.loops()) continue;
            Match match = new Match(line, step);
            if (match.step().operation() != operation) continue;
            if (operation == AssemblyLineRecipes.Operation.DEPLOY && !RecipeControl.matches(match.step().held(), held)) continue;
            if (operation == AssemblyLineRecipes.Operation.FILL && fluid != null) {
                FluidStack available = fluid.drain(match.step().fluid(), false);
                if (available == null || available.amount < match.step().fluid().amount) continue;
            }
            return match;
        }
        return null;
    }
    public static boolean allowBuiltin(AssemblyLineRecipes.Kind kind) {
        if (!RecipeControl.hasRemovals("assembly")) return true;
        for (AssemblyLineRecipes.Recipe recipe : AssemblyLineRecipes.builtins()) if (recipe.kind() == kind)
            return RecipeControl.allowed(new RecipeControl.View("assembly", "cogworkbridge:" + kind.name().toLowerCase(Locale.ROOT),
                    ImmutableList.of(recipe.input()), ImmutableList.of(), recipe.outputs().stream().map(AssemblyLineRecipes.Output::stack).collect(MoreCollectors.toUnmodifiableList()), ImmutableList.of(), null));
        return false;
    }
}
