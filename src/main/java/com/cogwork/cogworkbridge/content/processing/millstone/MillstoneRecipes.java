package com.cogwork.cogworkbridge.content.processing.millstone;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.RecipeControl;

import net.minecraft.block.BlockStone;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import javax.annotation.Nullable;

/** Initial 1.12-compatible milling results; the full recipe system remains separate work. */
public final class MillstoneRecipes {
    private MillstoneRecipes() {
    }

    @Nullable
    public static Recipe find(ItemStack input) {
        if (input.isEmpty()) return null;
        UpstreamProcessingRecipes.Recipe upstream = UpstreamProcessingRecipes.find("milling", input);
        if (upstream != null) return new Recipe(upstream.outputs().get(0).stack().copy(), upstream.duration(), upstream);
        Recipe builtin = builtin(input);
        return builtin != null && RecipeControl.allow("milling", input, ItemStack.EMPTY, builtin.result()) ? builtin : null;
    }
    private static Recipe builtin(ItemStack input) {
        Item item = input.getItem();
        int meta = input.getMetadata();
        if (item == Item.getItemFromBlock(Blocks.COBBLESTONE)) return new Recipe(new ItemStack(Blocks.GRAVEL), 250);
        if (item == Item.getItemFromBlock(Blocks.GRAVEL)) return new Recipe(new ItemStack(Items.FLINT), 250);
        if (item == Item.getItemFromBlock(Blocks.SANDSTONE) && meta == 0) return new Recipe(new ItemStack(Blocks.SAND), 150);
        if (item == Item.getItemFromBlock(Blocks.STONE) && meta == BlockStone.EnumType.ANDESITE.getMetadata()) {
            return new Recipe(new ItemStack(Blocks.COBBLESTONE), 200);
        }
        if (item == Item.getItemFromBlock(Blocks.STONE) && meta == BlockStone.EnumType.GRANITE.getMetadata()) {
            return new Recipe(new ItemStack(Blocks.SAND, 1, 1), 200);
        }
        if (item == Item.getItemFromBlock(Blocks.WOOL)) return new Recipe(new ItemStack(Items.STRING), 100);
        return null;
    }

    public static List<ItemStack> possible(ItemStack input) {
        Recipe recipe = find(input);
        return recipe == null ? Collections.emptyList() : recipe.possible();
    }
    public static List<ItemStack> roll(ItemStack input, Random random) {
        Recipe recipe = find(input);
        return recipe == null ? Collections.emptyList() : recipe.roll(random);
    }

    public static final class Recipe {
        private final ItemStack result;
        private final int duration;
        @Nullable private final UpstreamProcessingRecipes.Recipe upstream;

        public Recipe(ItemStack result, int duration) {
            this(result, duration, null);
        }

        private Recipe(ItemStack result, int duration, @Nullable UpstreamProcessingRecipes.Recipe upstream) {
            this.result = result;
            this.duration = duration;
            this.upstream = upstream;
        }

        public ItemStack result() { return result; }
        public int duration() { return duration; }
        boolean reuseInput() { return upstream != null && upstream.reuseInput(); }

        List<ItemStack> possible() {
            if (upstream == null) return Collections.singletonList(result.copy());
            List<ItemStack> possible = new ArrayList<>();
            for (UpstreamProcessingRecipes.Output output : upstream.outputs()) possible.add(output.stack().copy());
            return possible;
        }

        List<ItemStack> roll(Random random) {
            return upstream == null ? possible() : upstream.roll(random);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Recipe)) return false;
            Recipe other = (Recipe) obj;
            return Objects.equals(result, other.result)
                    && duration == other.duration
                    && Objects.equals(upstream, other.upstream);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(this.result);
            return 31 * (31 * result + duration) + Objects.hashCode(upstream);
        }

        @Override
        public String toString() {
            return "Recipe[result=" + result + ", duration=" + duration + "]";
        }
    }
}
