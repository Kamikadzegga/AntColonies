package com.antcolonies.content.block;

import java.util.function.Consumer;

import com.antcolonies.core.registry.ModDataComponents;
import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * The wood of a colony block's frame: a vanilla plank used on the block sets it. Oak is the frame the blocks always had,
 * so a block with no wood stored is the oak one (and an old save loads as it was).
 */
public enum FrameWood implements StringRepresentable {
    OAK("oak", Blocks.OAK_PLANKS),
    SPRUCE("spruce", Blocks.SPRUCE_PLANKS),
    BIRCH("birch", Blocks.BIRCH_PLANKS),
    JUNGLE("jungle", Blocks.JUNGLE_PLANKS),
    ACACIA("acacia", Blocks.ACACIA_PLANKS),
    DARK_OAK("dark_oak", Blocks.DARK_OAK_PLANKS),
    MANGROVE("mangrove", Blocks.MANGROVE_PLANKS),
    CHERRY("cherry", Blocks.CHERRY_PLANKS),
    PALE_OAK("pale_oak", Blocks.PALE_OAK_PLANKS),
    BAMBOO("bamboo", Blocks.BAMBOO_PLANKS),
    CRIMSON("crimson", Blocks.CRIMSON_PLANKS),
    WARPED("warped", Blocks.WARPED_PLANKS);

    public static final Codec<FrameWood> CODEC = StringRepresentable.fromEnum(FrameWood::values);
    public static final StreamCodec<ByteBuf, FrameWood> STREAM_CODEC = ByteBufCodecs.idMapper(
            id -> values()[Math.floorMod(id, values().length)], FrameWood::ordinal);

    /** A block entity with a frame that can be made of another wood; null is oak. */
    public interface Holder {
        @Nullable FrameWood frameWood();

        void setFrameWood(@Nullable FrameWood wood);
    }

    /** Its key in a block entity's save and sync. */
    public static final String KEY = "frame_wood";
    /** Specks of the plank puffed off the frame when its wood changes. */
    private static final int PARTICLES = 8;

    private final String name;
    private final Block planks;

    FrameWood(String name, Block planks) {
        this.name = name;
        this.planks = planks;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public Block planks() {
        return planks;
    }

    /** The wood of a plank item (matched by the item itself, not by the planks tag other mods add to); null for anything else. */
    public static @Nullable FrameWood ofPlanks(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (FrameWood wood : values()) {
            if (stack.is(wood.planks.asItem())) {
                return wood;
            }
        }
        return null;
    }

    /** What is stored for a wood: nothing for oak. */
    public static @Nullable FrameWood stored(@Nullable FrameWood wood) {
        return wood == OAK ? null : wood;
    }

    /** The wood a stored value means: oak for nothing. */
    public static FrameWood effective(@Nullable FrameWood stored) {
        return stored == null ? OAK : stored;
    }

    // --- Use in the world ---

    /**
     * A plank used on a colony block's frame. Null when it is no plank of the twelve or the player may not change the
     * block: the block's own use then goes on as before.
     */
    public static @Nullable InteractionResult use(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player, boolean screen) {
        FrameWood wood = ofPlanks(stack);
        if (wood == null || !(level.getBlockEntity(pos) instanceof Holder holder) || !GlassDye.mayChange(level, pos, player)) {
            return null;
        }
        if (effective(holder.frameWood()) == wood) {
            // The same wood again: nothing changes and nothing is used. A block with a screen opens it; CONSUME keeps the plank from being placed.
            return screen ? InteractionResult.TRY_WITH_EMPTY_HAND : InteractionResult.CONSUME;
        }
        level.playSound(GlassDye.soundSkip(level, pos, player), pos, wood.planks.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0F, 0.9F);
        if (level instanceof ServerLevel server) {
            set(holder, wood);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wood.planks.defaultBlockState()), pos.getX() + 0.5, pos.getY() + 0.6,
                    pos.getZ() + 0.5, PARTICLES, 0.35, 0.3, 0.35, 0.05);
            GlassDye.changed(server, pos, state, player, stack);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    /** Sets the wood (oak is stored as nothing), saves it and sends it to clients now. */
    public static void set(Holder holder, @Nullable FrameWood wood) {
        holder.setFrameWood(stored(wood));
        if (holder instanceof BlockEntity be && be.getLevel() instanceof ServerLevel level) {
            be.setChanged();
            level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // --- Saving, syncing and the item ---

    public static void save(ValueOutput output, @Nullable FrameWood wood) {
        if (wood != null) {
            output.store(KEY, CODEC, wood);
        }
    }

    /** The wood in a save or a sync; nothing (an old save) is oak. */
    public static @Nullable FrameWood load(ValueInput input) {
        return stored(input.read(KEY, CODEC).orElse(null));
    }

    /** After a client's sync changed the wood: the block is drawn again at once. */
    public static void loaded(BlockEntity be, @Nullable FrameWood before, @Nullable FrameWood now) {
        if (before != now) {
            GlassDye.redraw(be);
        }
    }

    public static @Nullable FrameWood fromItem(DataComponentGetter components) {
        return components.get(ModDataComponents.FRAME_WOOD.get());
    }

    public static void toItem(DataComponentMap.Builder components, @Nullable FrameWood wood) {
        components.set(ModDataComponents.FRAME_WOOD.get(), wood);
    }

    /** The wood of a colony block item: null for the oak frame. */
    public static @Nullable FrameWood ofItem(ItemStack stack) {
        return stack.get(ModDataComponents.FRAME_WOOD.get());
    }

    /** A colony block item with this frame wood (oak takes it off, so it stacks with the plain item). */
    public static ItemStack withWood(ItemStack stack, @Nullable FrameWood wood) {
        ItemStack made = stack.copy();
        FrameWood stored = stored(wood);
        if (stored == null) {
            made.remove(ModDataComponents.FRAME_WOOD.get());
        } else {
            made.set(ModDataComponents.FRAME_WOOD.get(), stored);
        }
        return made;
    }

    /** The tooltip line of a block item with another wood than oak. */
    public static void tooltip(ItemStack stack, Consumer<Component> tooltip) {
        FrameWood wood = ofItem(stack);
        if (wood != null) {
            tooltip.accept(Component.translatable("tooltip.antcolonies.frame_wood." + wood.name).withStyle(ChatFormatting.GRAY));
        }
    }
}
