package com.antcolonies.content.blockentity;

import com.antcolonies.port.Network;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The newer game's BaseContainerBlockEntity on 1.20.1's: the container methods over getItems, ValueInput/ValueOutput
 * saving, the update tag with registries, and the removal side effects (its items drop).
 */
public abstract class PortContainerBlockEntity extends BaseContainerBlockEntity {
    protected PortContainerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected abstract NonNullList<ItemStack> getItems();

    protected abstract void setItems(NonNullList<ItemStack> items);

    // --- Container ---

    @Override
    public boolean isEmpty() {
        return getItems().stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return getItems().get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack removed = ContainerHelper.removeItem(getItems(), slot, count);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(getItems(), slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        getItems().set(slot, stack);
        int limit = Math.min(getMaxStackSize(), stack.getMaxStackSize());
        if (stack.getCount() > limit) {
            stack.setCount(limit);
        }
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        getItems().clear();
    }

    /** Called by the block just before it is removed: the items drop, as in the newer game. */
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null) {
            Containers.dropContents(level, pos, this);
        }
    }

    // --- Saving and syncing ---

    @Override
    public final void load(CompoundTag tag) {
        super.load(tag);
        loadAdditional(ValueInput.of(tag, registries()));
    }

    @Override
    protected final void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        saveAdditional(ValueOutput.of(tag, registries()));
    }

    protected void loadAdditional(ValueInput input) {}

    protected void saveAdditional(ValueOutput output) {}

    @Override
    public final CompoundTag getUpdateTag() {
        return getUpdateTag(registries());
    }

    /** What a client gets when the chunk is sent; nothing unless overridden, as in the newer game. */
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return new CompoundTag();
    }

    /** The block entity's own fields, without id or position. */
    public CompoundTag saveCustomOnly(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(ValueOutput.of(tag, registries));
        return tag;
    }

    protected HolderLookup.Provider registries() {
        return level != null ? level.registryAccess() : Network.registryAccessOrNull();
    }
}
