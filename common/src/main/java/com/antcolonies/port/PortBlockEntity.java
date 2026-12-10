package com.antcolonies.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A block entity with the newer game's save and sync methods, so the shared code overrides those unchanged. */
public abstract class PortBlockEntity extends BlockEntity {
    protected PortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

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

    /** Called by the block just before it is removed; like the newer game, a container drops what it holds. */
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (this instanceof Container container && level != null) {
            Containers.dropContents(level, pos, container);
        }
    }

    protected HolderLookup.Provider registries() {
        return level != null ? level.registryAccess() : Network.registryAccessOrNull();
    }
}
