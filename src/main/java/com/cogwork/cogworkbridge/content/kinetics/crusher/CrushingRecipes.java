package com.cogwork.cogworkbridge.content.kinetics.crusher;

import com.cogwork.cogworkbridge.content.processing.RecipeControl;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.Output;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.Recipe;
import com.cogwork.cogworkbridge.util.MoreCollectors;
import com.google.common.collect.ImmutableList;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Available 1.12 inputs from the upstream crushing recipes. */
public final class CrushingRecipes {
    private CrushingRecipes() { }
    @Nullable
    static Recipe find(ItemStack input) {
        if (input.isEmpty()) return null;
        Recipe recipe = UpstreamProcessingRecipes.find("crushing", input);
        if (recipe != null) return recipe;
        recipe = UpstreamProcessingRecipes.find("milling", input);
        if (recipe != null && RecipeControl.allowed(new RecipeControl.View("crushing", recipe.id(), ImmutableList.of(recipe.inputs()),
                ImmutableList.of(), recipe.outputs().stream().map(Output::stack).collect(MoreCollectors.toUnmodifiableList()), ImmutableList.of(), null))) return recipe;
        if (input.getItem() != Item.getItemFromBlock(Blocks.GRAVEL)) return null;
        List<Output> outputs = ImmutableList.of(new Output(new ItemStack(Blocks.SAND), 1F),
                new Output(new ItemStack(Items.FLINT), .10F), new Output(new ItemStack(Items.CLAY_BALL), .05F));
        List<ItemStack> inputs = ImmutableList.of(input.copy());
        RecipeControl.View view = new RecipeControl.View("crushing", "", ImmutableList.of(inputs), ImmutableList.of(),
                outputs.stream().map(Output::stack).collect(MoreCollectors.toUnmodifiableList()), ImmutableList.of(), null);
        return RecipeControl.allowed(view) ? new Recipe("crushing", inputs, ImmutableList.of(), outputs, 250, false, null) : null;
    }

    public static boolean accepts(ItemStack input) { return find(input) != null; }

    public static int duration(ItemStack input) {
        Recipe recipe = find(input);
        return recipe == null ? 250 : recipe.duration();
    }

    static List<ItemStack> possibleProducts(Recipe recipe) {
        List<ItemStack> outputs = new ArrayList<>();
        for (Output output : recipe.outputs()) outputs.add(output.stack().copy());
        return outputs;
    }

    public static List<ItemStack> possible(ItemStack input) {
        Recipe recipe = find(input);
        return recipe == null ? Collections.emptyList() : possibleProducts(recipe);
    }

    public static List<ItemStack> results(ItemStack input, Random random) {
        Recipe recipe = find(input);
        return recipe == null ? Collections.emptyList() : recipe.roll(random);
    }
}
