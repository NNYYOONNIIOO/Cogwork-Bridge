package com.cogwork.cogworkbridge.content.processing.mixer;

import com.google.common.collect.ImmutableList;
import net.minecraft.tileentity.TileEntity;
import java.util.Objects;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.RecipeControl;

import com.cogwork.cogworkbridge.content.processing.basin.BasinTileEntity;
import com.cogwork.cogworkbridge.content.processing.burner.BlazeBurnerTileEntity;
import com.cogwork.cogworkbridge.registry.AllItems;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;
import java.util.Collections;
import java.util.List;

/** Upstream alloy mixing recipes using the 1.12 ore dictionary. */
public final class MixingRecipes {
    private MixingRecipes() { }
    public static final class Plan {
        private final String id;
        private final int[] counts;
        private final ItemStack result;
        private final int water;
        private final net.minecraftforge.fluids.FluidStack fluidOutput;
        private final java.util.List<net.minecraftforge.fluids.FluidStack> fluidInputs;

        public Plan(
            String id,
            int[] counts,
            ItemStack result,
            int water,
            net.minecraftforge.fluids.FluidStack fluidOutput,
            java.util.List<net.minecraftforge.fluids.FluidStack> fluidInputs) {
            this.id = id;
            this.counts = counts;
            this.result = result;
            this.water = water;
            this.fluidOutput = fluidOutput;
            this.fluidInputs = fluidInputs;
        }

        public String id() { return id; }
        public int[] counts() { return counts; }
        public ItemStack result() { return result; }
        public int water() { return water; }
        public net.minecraftforge.fluids.FluidStack fluidOutput() { return fluidOutput; }
        public java.util.List<net.minecraftforge.fluids.FluidStack> fluidInputs() { return fluidInputs; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Plan)) return false;
            Plan other = (Plan) obj;
            return Objects.equals(id, other.id)
                    && Objects.equals(counts, other.counts)
                    && Objects.equals(result, other.result)
                    && water == other.water
                    && Objects.equals(fluidOutput, other.fluidOutput)
                    && Objects.equals(fluidInputs, other.fluidInputs);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(id);
            result = 31 * result + Objects.hashCode(counts);
            result = 31 * result + Objects.hashCode(this.result);
            result = 31 * result + water;
            result = 31 * result + Objects.hashCode(fluidOutput);
            return 31 * result + Objects.hashCode(fluidInputs);
        }

        @Override
        public String toString() {
            return "Plan[id=" + id + ", counts=" + counts + ", result=" + result + ", water=" + water
                    + ", fluidOutput=" + fluidOutput + ", fluidInputs=" + fluidInputs + "]";
        }

        public Plan(String id, int[] counts, ItemStack result, int water) { this(id, counts, result, water, null, Collections.emptyList()); }
        public Plan(String id, int[] counts, ItemStack result, int water, net.minecraftforge.fluids.FluidStack fluidOutput) {
            this(id, counts, result, water, fluidOutput, Collections.emptyList());
        }
    }
    public static boolean ore(ItemStack stack, String name) {
        for (int id : OreDictionary.getOreIDs(stack)) if (name.equals(OreDictionary.getOreName(id))) return true;
        return false;
    }
    public static Plan find(World world, BlockPos basinPos, BasinTileEntity basin) {
        Plan upstream = findUpstream(world, basinPos, basin);
        if (upstream != null) return upstream;
        Plan builtin = findBuiltin(world, basinPos, basin);
        if (builtin == null) return null;
        return allowed(basin, builtin) ? builtin : null;
    }
    public static boolean allowed(BasinTileEntity basin, Plan plan) {
        java.util.List<java.util.List<ItemStack>> inputs = new java.util.ArrayList<>();
        for (int i = 0; i < plan.counts().length; i++) if (plan.counts()[i] > 0) {
            ItemStack stack = basin.getInputItems().getStackInSlot(i).copy(); stack.setCount(plan.counts()[i]); inputs.add(ImmutableList.of(stack));
        }
        java.util.List<net.minecraftforge.fluids.FluidStack> fluids = new java.util.ArrayList<>(plan.fluidInputs());
        if (plan.water() > 0) fluids.add(new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, plan.water()));
        return RecipeControl.allowed(new RecipeControl.View("mixing", "cogworkbridge:" + plan.id(), inputs, ImmutableList.of(),
                plan.result().isEmpty() ? ImmutableList.of() : ImmutableList.of(plan.result()), fluids, plan.fluidOutput()));
    }
    private static Plan findBuiltin(World world, BlockPos basinPos, BasinTileEntity basin) {
        int andesite = -1, iron = -1, zincNugget = -1, copper = -1, zinc = -1, cobblestone = -1;
        for (int i = 0; i < basin.getInputItems().getSlots(); i++) {
            ItemStack stack = basin.getInputItems().getStackInSlot(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() == Item.getItemFromBlock(Blocks.STONE) && stack.getMetadata() == 5) andesite = i;
            if (ore(stack, "nuggetIron")) iron = i;
            if (ore(stack, "nuggetZinc")) zincNugget = i;
            if (ore(stack, "ingotCopper")) copper = i;
            if (ore(stack, "ingotZinc")) zinc = i;
            if (stack.getItem() == Item.getItemFromBlock(Blocks.COBBLESTONE) || ore(stack, "cobblestone")) cobblestone = i;
        }
        int[] pulp = new int[basin.getInputItems().getSlots()];
        int needed = 4;
        for (int i = 0; i < pulp.length && needed > 0; i++) {
            ItemStack stack = basin.getInputItems().getStackInSlot(i);
            if (!pulpifiable(stack)) continue;
            pulp[i] = Math.min(needed, stack.getCount()); needed -= pulp[i];
        }
        net.minecraftforge.fluids.FluidStack water = new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, 250);
        if (needed == 0 && basin.drainInputFluid(water, false) == 250
                && basin.processBatch(pulp, Collections.singletonList(new ItemStack(AllItems.PULP)), true)
                && allowed(basin, new Plan("pulp", pulp, new ItemStack(AllItems.PULP), 250)))
            return new Plan("pulp", pulp, new ItemStack(AllItems.PULP), 250);
        if (andesite >= 0 && (iron >= 0 || zincNugget >= 0)) {
            Plan plan = plan(basin, "andesite_alloy", andesite, iron >= 0 ? iron : zincNugget);
            if (plan != null && allowed(basin, plan)) return plan;
        }
        TileEntity burnerCandidate;
        if (copper >= 0 && zinc >= 0 && (burnerCandidate = world.getTileEntity(basinPos.down())) instanceof BlazeBurnerTileEntity && ((BlazeBurnerTileEntity) burnerCandidate).getProcessingHeat() >= 1) {
            Plan plan = plan(basin, "brass_ingot", copper, zinc);
            if (plan != null && allowed(basin, plan)) return plan;
        }
        TileEntity burnerCandidate2;
        if (cobblestone >= 0 && (burnerCandidate2 = world.getTileEntity(basinPos.down())) instanceof BlazeBurnerTileEntity && ((BlazeBurnerTileEntity) burnerCandidate2).getProcessingHeat() >= 2) {
            int[] counts = new int[basin.getInputItems().getSlots()]; counts[cobblestone] = 1;
            net.minecraftforge.fluids.FluidStack lava = new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.LAVA, 50);
            if (basin.fillOutput(lava, false) == lava.amount && basin.processBatch(counts, Collections.emptyList(), true)
                    && allowed(basin, new Plan("lava_from_cobble", counts, ItemStack.EMPTY, 0, lava)))
                return new Plan("lava_from_cobble", counts, ItemStack.EMPTY, 0, lava);
        }
        TileEntity burnerCandidate3;
        int heat = (burnerCandidate3 = world.getTileEntity(basinPos.down())) instanceof BlazeBurnerTileEntity ? ((BlazeBurnerTileEntity) burnerCandidate3).getProcessingHeat() : 0;
        if (heat >= 1) {
            Plan brewing = com.cogwork.cogworkbridge.content.fluids.PotionMixingRecipes.find(basin);
            if (brewing != null) return brewing;
        }
        return null;
    }
    private static Plan findUpstream(World world, BlockPos basinPos, BasinTileEntity basin) {
        TileEntity burnerCandidate4;
        int heat = (burnerCandidate4 = world.getTileEntity(basinPos.down())) instanceof BlazeBurnerTileEntity ? ((BlazeBurnerTileEntity) burnerCandidate4).getProcessingHeat() : 0;
        for (UpstreamProcessingRecipes.MixingRecipe recipe : com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.mixing()) {
            if (heat < recipe.heat()) continue;
            int[] counts = matchConsumption(basin, recipe.items());
            if (counts == null) continue;
            boolean matches = true;
            for (net.minecraftforge.fluids.FluidStack fluid : recipe.fluids())
                if (basin.drainInputFluid(fluid, false) != fluid.amount) { matches = false; break; }
            if (!matches || recipe.fluidOutput() != null && basin.fillOutput(recipe.fluidOutput(), false) != recipe.fluidOutput().amount
                    || !basin.processBatch(counts, Collections.singletonList(recipe.itemOutput()), true)) continue;
            return new Plan(recipe.id(), counts, recipe.itemOutput().copy(), 0,
                    recipe.fluidOutput() == null ? null : recipe.fluidOutput().copy(), recipe.fluids());
        }
        return null;
    }
    public static Plan afterBatch(World world, BlockPos basinPos, BasinTileEntity basin, Plan current) {
        BasinTileEntity projected = new BasinTileEntity();
        projected.readFromNBT(basin.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        if (!projected.processBatch(current.counts(), Collections.singletonList(current.result()), false)) return null;
        if (current.water() > 0 && projected.drainInputFluid(
                new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, current.water()), true) != current.water()) return null;
        for (net.minecraftforge.fluids.FluidStack fluid : current.fluidInputs())
            if (projected.drainInputFluid(fluid, true) != fluid.amount) return null;
        if (current.fluidOutput() != null && projected.fillOutput(current.fluidOutput(), true) != current.fluidOutput().amount) return null;
        return find(world, basinPos, projected);
    }
    /** Matches a distinct unit for each required ingredient; only consumable units are debited. */
    public static int[] matchConsumption(BasinTileEntity basin, List<List<ItemStack>> ingredients) {
        int slots = basin.getInputItems().getSlots();
        int[] consumption = new int[slots];
        if (ingredients.isEmpty()) return consumption;

        int[][] assigned = new int[slots][];
        int[] used = new int[slots];
        boolean[][] matches = new boolean[ingredients.size()][slots];
        int capacity = 0;
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = basin.getInputItems().getStackInSlot(slot);
            int count = Math.min(ingredients.size(), stack.getCount());
            assigned[slot] = new int[count];
            capacity += count;
            if (count > 0) for (int i = 0; i < ingredients.size(); i++) {
                matches[i][slot] = RecipeControl.matches(ingredients.get(i), stack);
            }
        }
        if (capacity < ingredients.size()) return null;
        for (int i = 0; i < ingredients.size(); i++) {
            if (!assign(i, matches, assigned, used, new boolean[slots])) return null;
        }
        for (int slot = 0; slot < slots; slot++) for (int i = 0; i < used[slot]; i++) {
            if (!RecipeControl.isReusable(ingredients.get(assigned[slot][i]))) consumption[slot]++;
        }
        return consumption;
    }

    // Augment the assignment by moving earlier ingredients when they compete for a full slot.
    private static boolean assign(int ingredient, boolean[][] matches, int[][] assigned, int[] used, boolean[] visited) {
        for (int slot = 0; slot < assigned.length; slot++) {
            if (!visited[slot] && matches[ingredient][slot] && used[slot] < assigned[slot].length) {
                assigned[slot][used[slot]++] = ingredient;
                return true;
            }
        }
        for (int slot = 0; slot < assigned.length; slot++) {
            if (visited[slot] || !matches[ingredient][slot]) continue;
            visited[slot] = true;
            for (int i = 0; i < used[slot]; i++) {
                if (assign(assigned[slot][i], matches, assigned, used, visited)) {
                    assigned[slot][i] = ingredient;
                    return true;
                }
            }
        }
        return false;
    }
    public static boolean pulpifiable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() == net.minecraft.init.Items.REEDS || stack.getItem() == Item.getItemFromBlock(Blocks.SAPLING)) return true;
        return ore(stack, "treeSapling") || stack.getItem().getRegistryName() != null
                && "farmers_future_delight:bamboo".equals(stack.getItem().getRegistryName().toString());
    }
    public static ItemStack result(ItemStack first, ItemStack second, boolean heated) {
        boolean andesiteFirst = first.getItem() == Item.getItemFromBlock(Blocks.STONE) && first.getMetadata() == 5;
        boolean andesiteSecond = second.getItem() == Item.getItemFromBlock(Blocks.STONE) && second.getMetadata() == 5;
        if (andesiteFirst && (ore(second, "nuggetIron") || ore(second, "nuggetZinc"))
                || andesiteSecond && (ore(first, "nuggetIron") || ore(first, "nuggetZinc"))) return new ItemStack(AllItems.ANDESITE_ALLOY);
        if (heated && (ore(first, "ingotCopper") && ore(second, "ingotZinc") || ore(second, "ingotCopper") && ore(first, "ingotZinc")))
            return new ItemStack(AllItems.BRASS_INGOT, 2);
        return ItemStack.EMPTY;
    }
    private static Plan plan(BasinTileEntity basin, String id, int first, int second) {
        ItemStack output = result(basin.getInputItems().getStackInSlot(first), basin.getInputItems().getStackInSlot(second), id.equals("brass_ingot"));
        int[] counts = new int[basin.getInputItems().getSlots()]; counts[first]++; counts[second]++;
        return basin.processBatch(counts, Collections.singletonList(output), true) ? new Plan(id, counts, output, 0) : null;
    }
}
