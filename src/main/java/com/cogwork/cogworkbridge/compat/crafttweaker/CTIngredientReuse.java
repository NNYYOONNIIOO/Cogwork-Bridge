package com.cogwork.cogworkbridge.compat.crafttweaker;

import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemTransformerNew;
import crafttweaker.api.item.IngredientAny;
import crafttweaker.api.item.IngredientAnyAdvanced;
import crafttweaker.api.item.IngredientItem;
import crafttweaker.api.item.IngredientOr;
import crafttweaker.api.item.IngredientStack;
import crafttweaker.api.item.IngredientTransform;
import crafttweaker.api.oredict.IngredientOreDict;

import java.lang.reflect.Field;

/** Interpret CT 4.1.20.699's built-in reuse transformer without running any script transformer. */
final class CTIngredientReuse {
    private CTIngredientReuse() { }

    static boolean isReusable(IIngredient ingredient) {
        return isReusable(ingredient, false);
    }

    private static boolean isReusable(IIngredient ingredient, boolean outerReuse) {
        CTRecipes.require(!ingredient.hasTransformers(), "Only .reuse() is supported as an item ingredient transformer");
        Class<?> type = ingredient.getClass();
        if (type == IngredientStack.class) {
            return isReusable((IIngredient) ingredient.getInternal(), outerReuse);
        }
        // IngredientOr reports child new transformers but not legacy ones. Always visit its branches.
        if (type == IngredientOr.class) {
            boolean reuseAll = outerReuse | hasOwnReuse(ingredient);
            boolean reusable = false, consumable = false;
            for (IIngredient choice : (IIngredient[]) ingredient.getInternal()) {
                if (choice == null) continue;
                if (isReusable(choice, reuseAll)) reusable = true;
                else consumable = true;
            }
            CTRecipes.require(!reusable || !consumable, "Mixed consumed and reusable alternatives; call .reuse() on the whole alternative ingredient");
            return reuseAll || reusable;
        }
        if (!ingredient.hasNewTransformers()) return outerReuse;
        CTRecipes.require(type == IngredientItem.class || type == IngredientOreDict.class || type == IngredientAnyAdvanced.class,
                "Unsupported CraftTweaker transformer wrapper: " + type.getName());
        return outerReuse | hasOwnReuse(ingredient);
    }

    private static boolean hasOwnReuse(IIngredient ingredient) {
        IItemTransformerNew[] transformers = transformers(ingredient);
        if (transformers.length == 0) return false;
        // Use the class of the real stateless .reuse() lambda from this CT runtime, not its unstable generated name.
        Class<?> reuse = Reference.REUSE;
        for (IItemTransformerNew transformer : transformers) {
            CTRecipes.require(transformer != null && transformer.getClass() == reuse,
                    "Only .reuse() is supported as an item ingredient transformer");
        }
        return true;
    }

    private static IItemTransformerNew[] transformers(IIngredient ingredient) {
        try {
            // The 1.12 public API exposes applyNewTransform(), but not the transformer list.
            Field field = ingredient.getClass().getDeclaredField("transformerNews");
            field.setAccessible(true);
            return (IItemTransformerNew[]) field.get(ingredient);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalArgumentException("Cogwork Bridge: cannot inspect CraftTweaker transformers; use CraftTweaker 4.1.20.699", e);
        }
    }

    private static final class Reference {
        static final Class<?> REUSE = transformers(IngredientTransform.reuse(IngredientAny.INSTANCE))[0].getClass();
    }
}
