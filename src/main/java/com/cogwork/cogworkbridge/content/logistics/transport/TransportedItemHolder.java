package com.cogwork.cogworkbridge.content.logistics.transport;

import net.minecraft.item.ItemStack;

import java.util.Collections;
import java.util.List;

/** An item presented to a processing machine above a transport surface. */
public interface TransportedItemHolder {
    ItemStack getTransportedItem();

    /** Consume one presented item and store or eject its processed result. */
    void replaceOneWith(ItemStack result);

    /** Consume one input and preserve all outputs, including an empty roll. */
    void replaceOneWith(List<ItemStack> results);

    /** Check room for the products and the unchanged input on the output side. */
    boolean canReturnInput(List<ItemStack> results);

    default boolean canReturnInput(ItemStack result) {
        return canReturnInput(Collections.singletonList(result));
    }

    /** On a reusable recipe, route one unit of the actual input to the output, not back to the active slot. */
    void processOne(List<ItemStack> results, boolean reuseInput);

    default void processOne(ItemStack result, boolean reuseInput) {
        processOne(Collections.singletonList(result), reuseInput);
    }
}
