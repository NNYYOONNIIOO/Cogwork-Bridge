package com.cogwork.cogworkbridge.content.equipment;

import baubles.api.BaubleType;
import baubles.api.IBauble;
import baubles.api.cap.IBaublesItemHandler;
import java.lang.reflect.Proxy;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BaubleGogglesItemTest {
    @BeforeAll static void setupMinecraft() { Bootstrap.register(); }

    @Test void retainsHelmetSlotAndDefaultsToHeadBauble() {
        GogglesItem item = BaubleGogglesItem.createBauble();
        ItemStack stack = new ItemStack(item);
        assertEquals(EntityEquipmentSlot.HEAD, item.getEquipmentSlot(stack));
        assertEquals(BaubleType.HEAD, ((IBauble) item).getBaubleType(stack));
        assertFalse(item.isWornBy(null));
    }

    @Test void followsEquippedStackAcrossCustomSlotsAndRemoval() {
        BaubleGogglesItem item = new BaubleGogglesItem();
        ItemStackHandler slots = new ItemStackHandler(14);
        slots.setStackInSlot(4, new ItemStack(Items.DIAMOND_HELMET));
        assertTrue(item.findGoggles(null, false).isEmpty());
        assertTrue(item.findGoggles(slots, false).isEmpty());
        for (int slot : new int[]{4, 0, 13}) {
            slots.setStackInSlot(slot, new ItemStack(item));
            assertSame(slots.getStackInSlot(slot), item.findGoggles(slots, false));
            assertSame(slots.getStackInSlot(slot), item.findGoggles(slots, true));
            slots.setStackInSlot(slot, ItemStack.EMPTY);
            assertTrue(item.findGoggles(slots, false).isEmpty());
        }
    }

    @Test void hiddenGogglesKeepTheirEffectWithoutRendering() throws Exception {
        BaubleGogglesItem item = new BaubleGogglesItem();
        ItemStack goggles = new ItemStack(item);
        boolean[] visible = {false};
        IBaublesItemHandler slots = (IBaublesItemHandler) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{IBaublesItemHandler.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getSlots": return 14;
                        case "getStackInSlot": return (int) args[0] == 13 ? goggles : ItemStack.EMPTY;
                        case "getVisible": return (int) args[0] == 13 && visible[0];
                        default: throw new AssertionError(method);
                    }
                });
        java.lang.reflect.Field toggle = null;
        try {
            IBaublesItemHandler.class.getMethod("getVisible", int.class);
        } catch (NoSuchMethodException legacy) {
            toggle = Class.forName("baubles.common.Config").getField("renderBaubles");
        }
        boolean original = toggle != null && toggle.getBoolean(null);
        try {
            if (toggle != null) toggle.setBoolean(null, false);
            assertSame(goggles, item.findGoggles(slots, false));
            assertTrue(item.findGoggles(slots, true).isEmpty());
            visible[0] = true;
            if (toggle != null) toggle.setBoolean(null, true);
            assertSame(goggles, item.findGoggles(slots, true));
        } finally {
            if (toggle != null) toggle.setBoolean(null, original);
        }
    }
}
