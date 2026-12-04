package com.cogwork.cogworkbridge.content.kinetics.crusher;

import com.cogwork.cogworkbridge.util.MoreCollectors;
import com.google.common.collect.ImmutableList;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.RecipeControl;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Available 1.12 inputs from the upstream crushing recipes. */
public final class CrushingRecipes {
    private CrushingRecipes() { }
    private static com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.Recipe find(ItemStack input) {
        UpstreamProcessingRecipes.Recipe recipe = com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.find("crushing", input);
        if (recipe != null) return recipe;
        recipe = com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.find("milling", input);
        return recipe != null && RecipeControl.allowed(new RecipeControl.View("crushing", recipe.id(), ImmutableList.of(recipe.inputs()),
                ImmutableList.of(), recipe.outputs().stream().map(com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.Output::stack).collect(MoreCollectors.toUnmodifiableList()), ImmutableList.of(), null)) ? recipe : null;
    }
    public static boolean accepts(ItemStack input) { return !input.isEmpty() && (find(input) != null || input.getItem() == Item.getItemFromBlock(Blocks.GRAVEL) && RecipeControl.allowed(new RecipeControl.View("crushing", "",
            ImmutableList.of(ImmutableList.of(input)), ImmutableList.of(), ImmutableList.of(new ItemStack(Blocks.SAND), new ItemStack(Items.FLINT), new ItemStack(Items.CLAY_BALL)), ImmutableList.of(), null))); }
    public static int duration(ItemStack input) {
        UpstreamProcessingRecipes.Recipe recipe = find(input);
        return recipe == null ? 250 : recipe.duration();
    }
    public static List<ItemStack> possible(ItemStack input) {
        UpstreamProcessingRecipes.Recipe recipe = find(input);
        if (recipe != null) {
            List<ItemStack> outputs = new ArrayList<>();
            for (UpstreamProcessingRecipes.Output output : recipe.outputs()) outputs.add(output.stack().copy());
            return outputs;
        }
        return accepts(input) ? java.util.Arrays.asList(new ItemStack(Blocks.SAND), new ItemStack(Items.FLINT), new ItemStack(Items.CLAY_BALL)) : java.util.Collections.emptyList();
    }
    public static List<ItemStack> results(ItemStack input, Random random) {
        List<ItemStack> results = new ArrayList<>();
        if (!accepts(input)) return results;
        UpstreamProcessingRecipes.Recipe recipe = find(input);
        if (recipe != null) return recipe.roll(random);
        results.add(new ItemStack(Blocks.SAND));
        if (random.nextFloat() < .10F) results.add(new ItemStack(Items.FLINT));
        if (random.nextFloat() < .05F) results.add(new ItemStack(Items.CLAY_BALL));
        return results;
    }
}
