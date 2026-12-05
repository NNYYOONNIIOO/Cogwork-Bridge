package com.cogwork.cogworkbridge.compat.jei;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class InputSlotTooltipsTest {
    @Test
    void consumptionLabelsBelongToTheSlotAndItsLayout() {
        InputSlotTooltips firstLayout = new InputSlotTooltips();
        firstLayout.register(0, true);
        firstLayout.register(1, false);
        InputSlotTooltips secondLayout = new InputSlotTooltips();
        secondLayout.register(0, false);

        assertEquals("jei.cogworkbridge.input_not_consumed", firstLayout.translationKey(0, true));
        assertEquals("jei.cogworkbridge.input_consumed", firstLayout.translationKey(1, true));
        assertEquals("jei.cogworkbridge.input_consumed", secondLayout.translationKey(0, true));
        assertNull(secondLayout.translationKey(1, true));
    }

    @Test
    void ignoresOutputAndUntrackedPreviewSlots() {
        InputSlotTooltips tooltips = new InputSlotTooltips();
        tooltips.register(0, true);
        tooltips.register(10, false);

        assertNull(tooltips.translationKey(0, false));
        assertNull(tooltips.translationKey(10, false));
        assertNull(tooltips.translationKey(99, true)); // Assembly transitional item
        assertNull(tooltips.translationKey(100, false));
        assertEquals("jei.cogworkbridge.input_consumed", tooltips.translationKey(10, true));
    }
}
