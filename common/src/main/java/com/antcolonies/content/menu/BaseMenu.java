package com.antcolonies.content.menu;

import java.util.HashSet;
import java.util.Set;

import com.antcolonies.content.item.SpeciesUpgradeItem;
import com.antcolonies.content.item.UpgradeItem;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Shared menu plumbing: the block's slots first, then the player's inventory, and shift-clicking between the two. */
public abstract class BaseMenu extends AbstractContainerMenu {
    protected int blockSlots;
    private final Set<Integer> upgradeSlots = new HashSet<>();

    protected BaseMenu(@Nullable MenuType<?> type, int containerId) {
        super(type, containerId);
    }

    /** Adds one of the block's upgrade slots: shift-clicked upgrades of a kind it takes go only into these. */
    protected Slot addUpgradeSlot(Slot slot) {
        Slot added = addSlot(slot);
        upgradeSlots.add(added.index);
        return added;
    }

    public static boolean isUpgrade(ItemStack stack) {
        return stack.getItem() instanceof UpgradeItem || stack.getItem() instanceof SpeciesUpgradeItem;
    }

    /** Call after adding the block's slots. */
    protected void addPlayerInventory(Inventory inventory, int x, int y) {
        blockSlots = slots.size();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, x + column * 18, y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, x + column * 18, y + 58));
        }
    }

    /** Whether shift-clicking may put this stack into the block slot {@code slot} (which must accept it as well). */
    protected boolean quickMovesInto(int slot, ItemStack stack) {
        return true;
    }

    /**
     * The newer game's moveItemStackTo: an empty slot takes at most the item's own stack size. 1.20.1's takes up to the
     * slot's size, so an over-full Storage slot (four swords in one) would land whole in one player slot.
     */
    @Override
    protected boolean moveItemStackTo(ItemStack stack, int start, int end, boolean backwards) {
        boolean moved = false;
        if (stack.isStackable()) {
            for (int i = backwards ? end - 1 : start; !stack.isEmpty() && (backwards ? i >= start : i < end); i += backwards ? -1 : 1) {
                Slot slot = slots.get(i);
                ItemStack there = slot.getItem();
                if (!there.isEmpty() && ItemStack.isSameItemSameTags(stack, there)) {
                    int max = slot.getMaxStackSize(there);
                    int total = there.getCount() + stack.getCount();
                    if (total <= max) {
                        stack.setCount(0);
                        there.setCount(total);
                        slot.setChanged();
                        moved = true;
                    } else if (there.getCount() < max) {
                        stack.shrink(max - there.getCount());
                        there.setCount(max);
                        slot.setChanged();
                        moved = true;
                    }
                }
            }
        }
        for (int i = backwards ? end - 1 : start; !stack.isEmpty() && (backwards ? i >= start : i < end); i += backwards ? -1 : 1) {
            Slot slot = slots.get(i);
            if (slot.getItem().isEmpty() && slot.mayPlace(stack)) {
                slot.setByPlayer(stack.split(Math.min(stack.getCount(), slot.getMaxStackSize(stack))));
                slot.setChanged();
                moved = true;
                break;
            }
        }
        return moved;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < blockSlots) {
            if (!moveItemStackTo(stack, blockSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            // An upgrade this block has no slot for is an item like any other (a Storage stores it).
            boolean upgrade = isUpgrade(stack) && upgradeSlots.stream().anyMatch(i -> slots.get(i).mayPlace(stack));
            for (int i = 0; i < blockSlots && !stack.isEmpty(); i++) {
                if (upgrade != upgradeSlots.contains(i)) {
                    continue;
                }
                Slot target = slots.get(i);
                if (target.isActive() && target.mayPlace(stack) && quickMovesInto(i, stack)) {
                    moved |= moveItemStackTo(stack, i, i + 1, false);
                }
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }
}
