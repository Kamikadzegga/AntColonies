package com.antcolonies.companion;

import com.antcolonies.companion.item.CompanionEquipmentItem;

import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What goes in a Guard Ant's equipment slot, one at a time. */
public enum Equipment {
    /** It pulls a cart of nine slots. */
    CART,
    /** It fights from the air and walks when it has no fight. */
    WINGS,
    /** It fires a slow beam at any enemy and bites only one right beside it. */
    LASER,
    /** Its bite is stronger. */
    JAWS;

    public static @Nullable Equipment of(ItemStack stack) {
        return stack.getItem() instanceof CompanionEquipmentItem item ? item.kind() : null;
    }
}
