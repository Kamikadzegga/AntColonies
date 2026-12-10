package com.antcolonies.content.blockentity;

import com.antcolonies.colony.model.DecorKind;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.DecorBlock;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.core.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A colony decoration's link to the Formicarium whose colony it is part of. Only its look uses it (the colony's ants and
 * climate, upright or flat); the link is not saved, the next scan links it again. Its glass colour is saved.
 */
public class DecorBlockEntity extends BlockEntity implements GlassDye.Holder, FrameWood.Holder {
    /** Ticks a link lasts without a scan renewing it: a Formicarium scans its build at least every 200. */
    private static final int LINK_TIMEOUT = 400;

    private @Nullable BlockPos terrarium;
    private long linkedAt = Long.MIN_VALUE;
    /** Its glass's dye colour, null for clear. */
    private @Nullable DyeColor glassDye;
    /** The wood of the frame; null is oak. */
    private @Nullable FrameWood frameWood;
    /** The client's animation state (NestVisuals upright, SiteVisuals flat); untyped so the server never loads client classes. */
    public @Nullable Object clientVisuals;

    public DecorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DECOR.get(), pos, state);
    }

    public DecorKind kind() {
        return getBlockState().getBlock() instanceof DecorBlock block ? block.decorKind() : DecorKind.TUNNEL_GALLERY;
    }

    // --- The link to a colony ---

    public void linkTo(BlockPos terrarium) {
        boolean changed = !terrarium.equals(this.terrarium);
        this.terrarium = terrarium.immutable();
        if (level != null) {
            linkedAt = level.getGameTime();
        }
        if (changed) {
            sync();
        }
    }

    public boolean isLinked() {
        if (level != null && level.isClientSide()) {
            // A client knows only the last sync, so it never times the link out itself.
            return clientLinked();
        }
        return terrarium != null && level != null && level.getGameTime() - linkedAt < LINK_TIMEOUT;
    }

    public @Nullable BlockPos terrarium() {
        return isLinked() ? terrarium : null;
    }

    /** On the client: whether the last sync said it is part of a colony. */
    public boolean clientLinked() {
        return terrarium != null && linkedAt != Long.MIN_VALUE;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DecorBlockEntity be) {
        if (be.terrarium != null && level.getGameTime() - be.linkedAt >= LINK_TIMEOUT) {
            be.terrarium = null;
            be.sync();
            // No colony any more: a glass case again, as a chamber.
            if (ColonyPartBlock.upright(state)) {
                level.setBlock(pos, state.setValue(ColonyPartBlock.UPRIGHT, false), Block.UPDATE_CLIENTS);
            }
        }
    }

    private void sync() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // --- Syncing ---

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // Only a client's sync carries these.
        terrarium = input.read("terrarium", BlockPos.CODEC).orElse(null);
        boolean linked = terrarium != null && input.getBooleanOr("linked", false);
        linkedAt = !linked ? Long.MIN_VALUE : level != null ? level.getGameTime() : Long.MAX_VALUE / 2;
        DyeColor before = glassDye;
        glassDye = GlassDye.load(input);
        GlassDye.loaded(this, before, glassDye);
        FrameWood beforeWood = frameWood;
        frameWood = FrameWood.load(input);
        FrameWood.loaded(this, beforeWood, frameWood);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        GlassDye.save(output, glassDye);
        FrameWood.save(output, frameWood);
    }

    @Override
    public @Nullable DyeColor glassDye() {
        return glassDye;
    }

    @Override
    public void setGlassDye(@Nullable DyeColor dye) {
        glassDye = dye;
    }

    @Override
    public @Nullable FrameWood frameWood() {
        return frameWood;
    }

    @Override
    public void setFrameWood(@Nullable FrameWood wood) {
        frameWood = wood;
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        glassDye = GlassDye.fromItem(components);
        frameWood = FrameWood.fromItem(components);
    }

    /** The loot table copies the glass colour onto the dropped item. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        GlassDye.toItem(components, glassDye);
        FrameWood.toItem(components, frameWood);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(ValueOutput output) {
        super.removeComponentsFromTag(output);
        output.discard(GlassDye.KEY);
        output.discard(FrameWood.KEY);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("linked", isLinked());
        if (glassDye != null) {
            tag.putString(GlassDye.KEY, glassDye.getSerializedName());
        }
        if (frameWood != null) {
            tag.putString(FrameWood.KEY, frameWood.getSerializedName());
        }
        if (terrarium != null) {
            tag.store("terrarium", BlockPos.CODEC, terrarium);
        }
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
