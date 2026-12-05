package com.cogwork.cogworkbridge.content.kinetics.deployer;

import com.google.common.collect.ImmutableList;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.RecipeControl;
import com.cogwork.cogworkbridge.content.processing.ScriptedAssemblyRecipes;
import com.cogwork.cogworkbridge.content.processing.AssemblyLineRecipes;

import com.cogwork.cogworkbridge.registry.AllBlocks;
import com.cogwork.cogworkbridge.registry.AllItems;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/** Available upstream deploying operations with ingredients present in this port. */
public final class DeployerTransportRecipes {
    private DeployerTransportRecipes() { }

    public static ItemStack result(ItemStack input, ItemStack held) {
        ScriptedAssemblyRecipes.Match assembly = ScriptedAssemblyRecipes.find(AssemblyLineRecipes.Operation.DEPLOY, input, held, null);
        if (assembly != null) return assembly.result(null);
        if (ScriptedAssemblyRecipes.inProgress(input)) return ItemStack.EMPTY;
        UpstreamProcessingRecipes.Recipe recipe = findUpstream(input, held);
        if (recipe != null) return recipe.outputs().get(0).stack().copy();
        return allowedBuiltin(input, held);
    }

    private static ItemStack allowedBuiltin(ItemStack input, ItemStack held) {
        ItemStack result = builtinResult(input, held);
        boolean application = com.cogwork.cogworkbridge.content.processing.casing.CasingApplication.isStripped(input)
                || isPlank(held) && (input.getItem() == Item.getItemFromBlock(AllBlocks.SHAFT) || input.getItem() == Item.getItemFromBlock(AllBlocks.COGWHEEL));
        return RecipeControl.allow("deploying", input, held, result)
                && (!application || RecipeControl.allow("item_application", input, held, result)) ? result : ItemStack.EMPTY;
    }
    private static ItemStack builtinResult(ItemStack input, ItemStack held) {
        if (input.isEmpty() || held.isEmpty()) return ItemStack.EMPTY;
        if (com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.isDeployStep(input, held))
            return com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.deploy(input);
        if (held.getItem() instanceof com.cogwork.cogworkbridge.content.equipment.SandPaperItem) {
            ItemStack polished = com.cogwork.cogworkbridge.content.equipment.SandPaperItem.polish(input);
            if (!polished.isEmpty()) return polished;
        }
        boolean initial = hasOre(input, "plateGold");
        if (isSequenceStep(input, held)) {
            int stage = initial ? 0 : Math.max(0, Math.min(14, input.hasTagCompound() ? input.getTagCompound().getInteger(com.cogwork.cogworkbridge.content.processing.AssemblyLineRecipes.PRECISION_STEP) : 0));
            if (stage == 14) return new ItemStack(AllItems.PRECISION_MECHANISM);
            ItemStack partial = new ItemStack(AllItems.INCOMPLETE_PRECISION_MECHANISM);
            net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
            tag.setInteger(com.cogwork.cogworkbridge.content.processing.AssemblyLineRecipes.PRECISION_STEP, stage + 1); partial.setTagCompound(tag); return partial;
        }
        if (input.getItem() == AllItems.INCOMPLETE_PRECISION_MECHANISM) return ItemStack.EMPTY;
        if (com.cogwork.cogworkbridge.content.processing.casing.CasingApplication.isStripped(input)) {
            net.minecraft.block.Block casing = com.cogwork.cogworkbridge.content.processing.casing.CasingApplication.casing(held);
            if (casing != null) return new ItemStack(casing);
        }
        if (!isPlank(held)) return ItemStack.EMPTY;
        if (input.getItem() == Item.getItemFromBlock(AllBlocks.SHAFT))
            return new ItemStack(AllBlocks.COGWHEEL);
        if (input.getItem() == Item.getItemFromBlock(AllBlocks.COGWHEEL))
            return new ItemStack(AllBlocks.LARGE_COGWHEEL);
        return ItemStack.EMPTY;
    }

    private static com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.Recipe findUpstream(ItemStack input, ItemStack held) {
        UpstreamProcessingRecipes.Recipe recipe = com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.find("deploying", input, held);
        return recipe != null ? recipe : com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.find("item_application", input, held);
    }

    private static boolean isSequenceStep(ItemStack input, ItemStack held) {
        if (!ScriptedAssemblyRecipes.allowBuiltin(AssemblyLineRecipes.Kind.PRECISION)) return false;
        boolean initial = hasOre(input, "plateGold");
        if (!initial && input.getItem() != AllItems.INCOMPLETE_PRECISION_MECHANISM) return false;
        int stage = initial ? 0 : Math.max(0, Math.min(14, input.hasTagCompound() ? input.getTagCompound().getInteger(com.cogwork.cogworkbridge.content.processing.AssemblyLineRecipes.PRECISION_STEP) : 0));
        return stage % 3 == 0 ? held.getItem() == Item.getItemFromBlock(AllBlocks.COGWHEEL)
                : stage % 3 == 1 ? held.getItem() == Item.getItemFromBlock(AllBlocks.LARGE_COGWHEEL) : hasOre(held, "nuggetIron");
    }

    static Result finish(ItemStack input, ItemStack held, java.util.Random random) {
        ScriptedAssemblyRecipes.Match assembly = ScriptedAssemblyRecipes.find(AssemblyLineRecipes.Operation.DEPLOY, input, held, null);
        if (assembly != null) return new Result(ImmutableList.of(assembly.result(random)), assembly.reuseInput(), !assembly.step().keepHeld(), false);
        if (ScriptedAssemblyRecipes.inProgress(input)) return null;
        UpstreamProcessingRecipes.Recipe upstream = findUpstream(input, held);
        if (upstream != null) return new Result(upstream.roll(random), upstream.reuseInput(), !upstream.keepHeld(), false);
        ItemStack result = allowedBuiltin(input, held);
        if (result.isEmpty()) return null;
        if (com.cogwork.cogworkbridge.content.trains.track.TrackAssemblySequence.isDeployStep(input, held))
            return new Result(ImmutableList.of(result), false, true, false);
        if (held.getItem() instanceof com.cogwork.cogworkbridge.content.equipment.SandPaperItem
                && !com.cogwork.cogworkbridge.content.equipment.SandPaperItem.polish(input).isEmpty()) {
            return new Result(ImmutableList.of(result),
                    com.cogwork.cogworkbridge.content.equipment.SandPaperItem.reusesInput(input), false, true);
        }
        if (isSequenceStep(input, held) && result.getItem() == AllItems.PRECISION_MECHANISM) {
            int roll = random.nextInt(150);
            if (roll >= 148) result = new ItemStack(roll == 148 ? net.minecraft.init.Items.IRON_INGOT : net.minecraft.init.Items.CLOCK);
            else if (roll >= 146) result = new ItemStack(AllItems.CRUSHED_RAW_GOLD);
            else if (roll >= 144) result = new ItemStack(AllBlocks.SHAFT);
            else if (roll >= 141) result = new ItemStack(net.minecraft.init.Items.GOLD_NUGGET);
            else if (roll >= 136) result = new ItemStack(AllBlocks.COGWHEEL);
            else if (roll >= 128) result = new ItemStack(AllItems.ANDESITE_ALLOY);
            else if (roll >= 120) result = new ItemStack(AllItems.GOLDEN_SHEET);
        }
        return new Result(ImmutableList.of(result), false, true, false);
    }
    static final class Result {
        final java.util.List<ItemStack> outputs;
        final boolean reuseInput, consumeHeld, polishing;

        Result(java.util.List<ItemStack> outputs, boolean reuseInput, boolean consumeHeld, boolean polishing) {
            this.outputs = outputs;
            this.reuseInput = reuseInput;
            this.consumeHeld = consumeHeld;
            this.polishing = polishing;
        }
    }
    private static boolean hasOre(ItemStack stack, String name) {
        for (int id : OreDictionary.getOreIDs(stack)) if (name.equals(OreDictionary.getOreName(id))) return true;
        return false;
    }
    private static boolean isPlank(ItemStack stack) {
        if (stack.getItem() == Item.getItemFromBlock(Blocks.PLANKS)) return true;
        for (int id : OreDictionary.getOreIDs(stack))
            if ("plankWood".equals(OreDictionary.getOreName(id))) return true;
        return false;
    }
}
