package com.cogwork.cogworkbridge.content.processing;

import com.cogwork.cogworkbridge.util.MoreCollectors;
import com.cogwork.cogworkbridge.util.StringChecks;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.Objects;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import java.util.*;
import java.util.function.Predicate;

/** Recipe editing shared by scripts, execution and JEI. Has no optional-mod references. */
public final class RecipeControl {
    public static final class View {
        private final String type;
        private final String id;
        private final List<List<ItemStack>> items;
        private final List<ItemStack> held;
        private final List<ItemStack> outputs;
        private final List<FluidStack> fluids;
        private final FluidStack fluidOutput;

        public View(
            String type,
            String id,
            List<List<ItemStack>> items,
            List<ItemStack> held,
            List<ItemStack> outputs,
            List<FluidStack> fluids,
            FluidStack fluidOutput) {
            this.type = type;
            this.id = id;
            this.items = items;
            this.held = held;
            this.outputs = outputs;
            this.fluids = fluids;
            this.fluidOutput = fluidOutput;
        }

        public String type() { return type; }
        public String id() { return id; }
        public List<List<ItemStack>> items() { return items; }
        public List<ItemStack> held() { return held; }
        public List<ItemStack> outputs() { return outputs; }
        public List<FluidStack> fluids() { return fluids; }
        public FluidStack fluidOutput() { return fluidOutput; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof View)) return false;
            View other = (View) obj;
            return Objects.equals(type, other.type)
                    && Objects.equals(id, other.id)
                    && Objects.equals(items, other.items)
                    && Objects.equals(held, other.held)
                    && Objects.equals(outputs, other.outputs)
                    && Objects.equals(fluids, other.fluids)
                    && Objects.equals(fluidOutput, other.fluidOutput);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(type);
            result = 31 * result + Objects.hashCode(id);
            result = 31 * result + Objects.hashCode(items);
            result = 31 * result + Objects.hashCode(held);
            result = 31 * result + Objects.hashCode(outputs);
            result = 31 * result + Objects.hashCode(fluids);
            return 31 * result + Objects.hashCode(fluidOutput);
        }

        @Override
        public String toString() {
            return "View[type=" + type + ", id=" + id + ", items=" + items + ", held=" + held + ", outputs=" + outputs
                    + ", fluids=" + fluids + ", fluidOutput=" + fluidOutput + "]";
        }
    }
    private static final Map<String, List<Predicate<View>>> removals = new HashMap<>();
    public static final Set<String> TYPES = ImmutableSet.of("pressing", "milling", "crushing", "cutting", "deploying",
            "item_application", "sandpaper_polishing", "splashing", "haunting", "smoking", "blasting",
            "filling", "emptying", "mixing", "compacting", "mechanical_crafting", "assembly");
    private RecipeControl() { }

    /** Keeps example stacks for JEI while preserving live ore/NBT/condition matching. */
    public static final class Choices extends AbstractList<ItemStack> {
        private final List<ItemStack> examples;
        private final Predicate<ItemStack> predicate;
        private final boolean reusable;
        public Choices(List<ItemStack> examples, Predicate<ItemStack> predicate) {
            this(examples, predicate, false);
        }
        public Choices(List<ItemStack> examples, Predicate<ItemStack> predicate, boolean reusable) {
            this.examples = ImmutableList.copyOf(examples);
            this.predicate = predicate;
            this.reusable = reusable;
        }
        @Override public ItemStack get(int index) { return examples.get(index); }
        @Override public int size() { return examples.size(); }
        public boolean matches(ItemStack stack) { return !stack.isEmpty() && predicate.test(stack); }
    }
    public static boolean isReusable(List<ItemStack> choices) {
        return choices instanceof Choices && ((Choices) choices).reusable;
    }

    /** The actual matched item, not a JEI example or its normal container remainder. */
    public static ItemStack oneUnit(ItemStack stack) {
        ItemStack unit = stack.copy();
        unit.setCount(1);
        return unit;
    }

    public static boolean matches(List<ItemStack> choices, ItemStack stack) {
        if (choices instanceof Choices) {
            Choices custom = (Choices) choices;
            return custom.matches(stack);
        }
        if (stack.isEmpty()) return false;
        for (ItemStack choice : choices) if (OreDictionary.itemMatches(choice, stack, false)) return true;
        return false;
    }
    public static View view(UpstreamProcessingRecipes.Recipe recipe) {
        return new View(recipe.type(), recipe.id(), ImmutableList.of(recipe.inputs()), recipe.heldItems(),
                recipe.outputs().stream().map(UpstreamProcessingRecipes.Output::stack).collect(MoreCollectors.toUnmodifiableList()),
                recipe.fluid() == null ? ImmutableList.of() : ImmutableList.of(recipe.fluid()), recipe.fluidOutput());
    }
    public static View view(String type, UpstreamProcessingRecipes.MixingRecipe recipe) {
        return new View(type, recipe.id(), recipe.items(), ImmutableList.of(),
                recipe.itemOutput().isEmpty() ? ImmutableList.of() : ImmutableList.of(recipe.itemOutput()), recipe.fluids(), recipe.fluidOutput());
    }
    public static View view(UpstreamProcessingRecipes.MechanicalRecipe recipe) {
        return new View("mechanical_crafting", recipe.id(), recipe.ingredients(), ImmutableList.of(), ImmutableList.of(recipe.result()), ImmutableList.of(), null);
    }
    public static boolean allowed(View candidate) {
        for (Predicate<View> filter : removals.getOrDefault(candidate.type(), ImmutableList.of()))
            if (filter.test(candidate)) return false;
        return true;
    }
    public static boolean hasRemovals(String type) { return removals.containsKey(type); }
    public static boolean allow(String type, ItemStack input, ItemStack held, ItemStack output) {
        return allowed(new View(type, "", ImmutableList.of(ImmutableList.of(input)), held.isEmpty() ? ImmutableList.of() : ImmutableList.of(held),
                output.isEmpty() ? ImmutableList.of() : ImmutableList.of(output), ImmutableList.of(), null));
    }
    public static ItemStack fallback(String type, ItemStack input, ItemStack held, ItemStack output) {
        return allow(type, input, held, output) ? output : ItemStack.EMPTY;
    }
    public static void remove(String type, Predicate<View> filter) {
        List<View> removed = snapshots(type).stream().filter(filter).collect(MoreCollectors.toUnmodifiableList());
        UpstreamProcessingRecipes.remove(type, filter);
        ScriptedAssemblyRecipes.remove(type, filter);
        removals.computeIfAbsent(type, unused -> new ArrayList<>()).add(candidate -> filter.test(candidate)
                || removed.stream().anyMatch(old -> sameFallback(old, candidate)));
    }
    private static List<View> snapshots(String type) {
        if (type.equals("mixing")) return UpstreamProcessingRecipes.mixing().stream().map(r -> view(type, r)).collect(MoreCollectors.toUnmodifiableList());
        if (type.equals("compacting")) return UpstreamProcessingRecipes.compacting().stream().map(r -> view(type, r)).collect(MoreCollectors.toUnmodifiableList());
        if (type.equals("mechanical_crafting")) return UpstreamProcessingRecipes.mechanicalCrafting().stream().map(RecipeControl::view).collect(MoreCollectors.toUnmodifiableList());
        if (type.equals("assembly")) return ScriptedAssemblyRecipes.all().stream().map(ScriptedAssemblyRecipes.Line::view).collect(MoreCollectors.toUnmodifiableList());
        return UpstreamProcessingRecipes.all(type).stream().map(RecipeControl::view).collect(MoreCollectors.toUnmodifiableList());
    }
    private static boolean sameFallback(View old, View candidate) {
        if (old.outputs().isEmpty() ? candidate.fluidOutput() == null || old.fluidOutput() == null
                || !old.fluidOutput().isFluidEqual(candidate.fluidOutput())
                : candidate.outputs().stream().noneMatch(actual -> old.outputs().stream().anyMatch(expected ->
                        ItemStack.areItemsEqual(expected, actual) && ItemStack.areItemStackTagsEqual(expected, actual)))) return false;
        if (!old.held().isEmpty() && candidate.held().stream().noneMatch(stack -> matches(old.held(), stack))) return false;
        if (old.items().isEmpty()) return candidate.items().isEmpty();
        return candidate.items().stream().flatMap(Collection::stream).anyMatch(stack -> old.items().stream().anyMatch(group -> matches(group, stack)));
    }
    public static String id(String name) {
        if (name == null || StringChecks.isBlank(name)) throw new IllegalArgumentException("Cogwork Bridge: recipe name must not be empty");
        net.minecraft.util.ResourceLocation location = new net.minecraft.util.ResourceLocation(name.contains(":") ? name : "cogworkbridge:" + name);
        return location.toString();
    }
    public static String upstreamId(String path) { return id("create:" + path.replaceFirst("\\.json$", "")); }
}
