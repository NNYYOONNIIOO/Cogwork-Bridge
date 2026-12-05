package com.cogwork.cogworkbridge.compat.jei;

import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Item consumption labels belong to a single JEI recipe layout, not to its displayed stacks. */
final class InputSlotTooltips {
    private static final String CONSUMED = "jei.cogworkbridge.input_consumed";
    private static final String RETAINED = "jei.cogworkbridge.input_not_consumed";
    private final Map<Integer, Boolean> inputs = new HashMap<>();

    void register(int slotIndex, boolean reusable) {
        inputs.put(slotIndex, reusable);
    }

    String translationKey(int slotIndex, boolean input) {
        Boolean reusable = input ? inputs.get(slotIndex) : null;
        return reusable == null ? null : reusable ? RETAINED : CONSUMED;
    }

    void append(int slotIndex, boolean input, List<String> tooltip) {
        String key = translationKey(slotIndex, input);
        if (key != null) tooltip.add((RETAINED.equals(key) ? TextFormatting.GREEN : TextFormatting.GRAY) + I18n.format(key));
    }
}
