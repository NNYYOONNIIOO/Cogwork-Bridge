package com.cogwork.cogworkbridge.content.equipment;

import baubles.api.BaubleType;
import baubles.api.IBauble;
import baubles.api.cap.BaublesCapabilities;
import baubles.api.cap.IBaublesItemHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Loaded only when Baubles or BaublesEX is present. */
final class BaubleGogglesItem extends GogglesItem implements IBauble {
    static GogglesItem createBauble() {
        return new BaubleGogglesItem();
    }

    @Override public BaubleType getBaubleType(ItemStack stack) {
        return BaubleType.HEAD;
    }

    @Override public boolean isWornBy(EntityPlayer player) {
        return super.isWornBy(player) || !findGoggles(inventory(player), false).isEmpty();
    }

    @Override public ItemStack visibleBauble(EntityPlayer player) {
        // Vanilla LayerCustomHead already draws the helmet slot.
        return super.isWornBy(player) ? ItemStack.EMPTY : findGoggles(inventory(player), true);
    }

    private static IBaublesItemHandler inventory(EntityPlayer player) {
        return player == null || BaublesCapabilities.CAPABILITY_BAUBLES == null ? null
                : player.getCapability(BaublesCapabilities.CAPABILITY_BAUBLES, null);
    }

    // HEAD is only the default type. Visibility affects the model, not the HUD.
    ItemStack findGoggles(IItemHandler baubles, boolean visibleOnly) {
        if (baubles == null) return ItemStack.EMPTY;
        for (int slot = 0; slot < baubles.getSlots(); slot++) {
            ItemStack stack = baubles.getStackInSlot(slot);
            if (!stack.isEmpty() && stack.getItem() == this
                    && (!visibleOnly || Visibility.isVisible(baubles, slot))) return stack;
        }
        return ItemStack.EMPTY;
    }

    // Resolved only by the client. BaublesEX replaces the global switch with per-slot flags.
    private static final class Visibility {
        private static final Method SLOT;
        private static final Field GLOBAL;
        static {
            Method slot = null;
            Field global = null;
            try {
                slot = IBaublesItemHandler.class.getMethod("getVisible", int.class);
            } catch (NoSuchMethodException legacy) {
                try {
                    global = Class.forName("baubles.common.Config").getField("renderBaubles");
                } catch (ReflectiveOperationException ignored) { /* Other API-compatible forks. */ }
            }
            SLOT = slot;
            GLOBAL = global;
        }

        static boolean isVisible(IItemHandler handler, int slot) {
            try {
                if (SLOT != null && handler instanceof IBaublesItemHandler)
                    return (boolean) SLOT.invoke(handler, slot);
                return GLOBAL == null || GLOBAL.getBoolean(null);
            } catch (ReflectiveOperationException ignored) {
                return true;
            }
        }
    }
}
