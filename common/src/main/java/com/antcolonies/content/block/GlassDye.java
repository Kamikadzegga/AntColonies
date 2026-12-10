package com.antcolonies.content.block;

import java.util.function.Consumer;

import com.antcolonies.colony.network.ConnectorNetwork;
import com.antcolonies.content.blockentity.ConnectorSettings;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.core.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jspecify.annotations.Nullable;

/** The dyed glass of colony blocks: a dye colours it, a water bucket washes it clear; the colour stays with the block and its item. */
public final class GlassDye {
    /** A block entity whose glass can be dyed; null is clear glass. */
    public interface Holder {
        @Nullable DyeColor glassDye();

        void setGlassDye(@Nullable DyeColor dye);
    }

    /** Its key in a block entity's save and sync. */
    public static final String KEY = "glass_dye";
    /** Dust specks puffed off the glass when it is dyed or washed. */
    private static final int PARTICLES = 8;

    private GlassDye() {}

    /** The colour a dye item gives: its dye component, else the common dye tags (other mods' dyes). Null for anything else. */
    public static @Nullable DyeColor colourOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        DyeColor dye = stack.get(DataComponents.DYE);
        if (dye != null) {
            return dye;
        }
        for (DyeColor color : DyeColor.values()) {
            if (stack.is(color.getTag())) {
                return color;
            }
        }
        return null;
    }

    // --- Use in the world ---

    /**
     * A dye or a water bucket used on a colony block's glass. Null when it is neither, the player may not change the
     * block, or a bucket meets clear glass: the block's own use then goes on as before. {@code screen}: the block has a screen.
     */
    public static @Nullable InteractionResult use(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player, boolean screen) {
        DyeColor dye = colourOf(stack);
        boolean wash = stack.is(Items.WATER_BUCKET);
        if (dye == null && !wash || !(level.getBlockEntity(pos) instanceof Holder holder) || !mayChange(level, pos, player)) {
            return null;
        }
        if (wash) {
            if (holder.glassDye() == null) {
                return null;
            }
            level.playSound(soundSkip(level, pos, player), pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.2F);
            if (level instanceof ServerLevel server) {
                set(holder, null);
                server.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, PARTICLES * 2, 0.4, 0.3, 0.4, 0.1);
                changed(server, pos, state, player, stack);
            }
            return InteractionResult.SUCCESS;
        }
        if (holder.glassDye() == dye) {
            // The same colour again: nothing changes and nothing is used. A block with a screen opens it; CONSUME keeps the item's own use away.
            return screen ? InteractionResult.TRY_WITH_EMPTY_HAND : InteractionResult.CONSUME;
        }
        level.playSound(soundSkip(level, pos, player), pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (level instanceof ServerLevel server) {
            set(holder, dye);
            server.sendParticles(new DustParticleOptions(dye.getTextureDiffuseColor(), 1.0F), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                    PARTICLES, 0.35, 0.3, 0.35, 0);
            changed(server, pos, state, player, stack);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    /** The same checks as the block's other changes: a builder (no spectator, adventure player or machine) outside spawn protection, and a Colony Connector's owner or team. */
    public static boolean mayChange(Level level, BlockPos pos, Player player) {
        if (player instanceof FakePlayer || player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)) {
            return false;
        }
        ConnectorSettings connector = level.getBlockEntity(pos) instanceof StructureBlockEntity structure ? structure.connector() : null;
        if (connector == null || connector.owner == null) {
            return true;
        }
        // A client knows the owner but not the teams: it guesses for its own player only, the server decides.
        return level.isClientSide() ? connector.owner.equals(player.getUUID()) : ConnectorNetwork.mayChange(connector, player);
    }

    /** The player whose sound is left out: the one whose client already played it. A client cannot guess a team member, so that one hears it from the server. */
    static @Nullable Player soundSkip(Level level, BlockPos pos, Player player) {
        ConnectorSettings connector = level.getBlockEntity(pos) instanceof StructureBlockEntity structure ? structure.connector() : null;
        boolean predicted = connector == null || connector.owner == null || connector.owner.equals(player.getUUID());
        return predicted ? player : null;
    }

    /** Counts the use and tells listeners the block changed (the frame wood uses it too). */
    static void changed(ServerLevel level, BlockPos pos, BlockState state, Player player, ItemStack stack) {
        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, state));
    }

    /** Sets the colour, saves it and sends it to clients now. */
    public static void set(Holder holder, @Nullable DyeColor dye) {
        holder.setGlassDye(dye);
        if (holder instanceof BlockEntity be && be.getLevel() instanceof ServerLevel level) {
            be.setChanged();
            level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // --- Saving, syncing and the item ---

    public static void save(ValueOutput output, @Nullable DyeColor dye) {
        if (dye != null) {
            output.store(KEY, DyeColor.CODEC, dye);
        }
    }

    /** The colour in a save or a sync; nothing (an old save) is clear. */
    public static @Nullable DyeColor load(ValueInput input) {
        return input.read(KEY, DyeColor.CODEC).orElse(null);
    }

    /** After a client's sync changed the colour: the block's glass is drawn again at once. */
    public static void loaded(BlockEntity be, @Nullable DyeColor before, @Nullable DyeColor now) {
        if (before != now) {
            redraw(be);
        }
    }

    /** On a client: the block's sections are built again at once (a look that only the block entity knows has changed). */
    static void redraw(BlockEntity be) {
        Level level = be.getLevel();
        if (level != null && level.isClientSide()) {
            level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    public static @Nullable DyeColor fromItem(DataComponentGetter components) {
        return components.get(ModDataComponents.GLASS_DYE.get());
    }

    public static void toItem(DataComponentMap.Builder components, @Nullable DyeColor dye) {
        components.set(ModDataComponents.GLASS_DYE.get(), dye);
    }

    /** The colour of a colony block item: null for clear glass. */
    public static @Nullable DyeColor ofItem(ItemStack stack) {
        return stack.get(ModDataComponents.GLASS_DYE.get());
    }

    /** A colony block item with this glass colour (clear takes the colour off, so it stacks with the plain item). */
    public static ItemStack withColour(ItemStack stack, @Nullable DyeColor dye) {
        ItemStack dyed = stack.copy();
        if (dye == null) {
            dyed.remove(ModDataComponents.GLASS_DYE.get());
        } else {
            dyed.set(ModDataComponents.GLASS_DYE.get(), dye);
        }
        return dyed;
    }

    /** The tooltip line of a dyed block's item. */
    public static void tooltip(ItemStack stack, Consumer<Component> tooltip) {
        DyeColor dye = ofItem(stack);
        if (dye != null) {
            tooltip.accept(Component.translatable("tooltip.antcolonies.glass_dye", Component.translatable("color.minecraft." + dye.getName()))
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
