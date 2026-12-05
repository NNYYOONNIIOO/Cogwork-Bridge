package com.cogwork.cogworkbridge.compat.crafttweaker;

import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IngredientAny;
import crafttweaker.api.item.IngredientOr;
import crafttweaker.api.item.IngredientStack;
import crafttweaker.api.item.IngredientTransform;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CTIngredientReuseTest {
    private final IIngredient plain = IngredientAny.INSTANCE;

    @Test
    void recognizesTheNativeTransformerThroughAnAmountWrapperAndConditions() {
        IIngredient reuse = IngredientTransform.reuse(plain);
        assertFalse(CTIngredientReuse.isReusable(plain));
        assertTrue(CTIngredientReuse.isReusable(reuse));
        assertTrue(CTIngredientReuse.isReusable(IngredientTransform.reuse(new IngredientStack(plain, 2))));
        assertTrue(CTIngredientReuse.isReusable(new IngredientStack(reuse.only(stack -> true), 2)));
    }

    @Test
    void checksEveryAlternativeWithoutCallingTransformers() {
        IIngredient reuse = IngredientTransform.reuse(plain);
        assertFalse(CTIngredientReuse.isReusable(new IngredientOr(plain, plain)));
        assertTrue(CTIngredientReuse.isReusable(new IngredientOr(reuse, reuse)));
        assertTrue(CTIngredientReuse.isReusable(IngredientTransform.reuse(new IngredientOr(plain, plain))));
        assertThrows(IllegalArgumentException.class, () -> CTIngredientReuse.isReusable(new IngredientOr(reuse, plain)));
        IIngredient unsafe = plain.transformNew(stack -> { throw new AssertionError("must not execute"); });
        assertThrows(IllegalArgumentException.class, () -> CTIngredientReuse.isReusable(unsafe));
        assertThrows(IllegalArgumentException.class, () -> CTIngredientReuse.isReusable(IngredientTransform.reuse(unsafe)));
        IIngredient legacy = plain.transform((stack, player) -> { throw new AssertionError("must not execute"); });
        assertThrows(IllegalArgumentException.class, () -> CTIngredientReuse.isReusable(new IngredientOr(plain, legacy)));
    }
}
