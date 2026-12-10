package com.antcolonies.content.block;

import java.util.function.Supplier;

import com.antcolonies.content.blockentity.PortContainerBlockEntity;
import com.antcolonies.port.PortBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Newer block behaviour on 1.20.1: the two-step use (item first, then empty hand), consume, and the block entity's removal side effects. */
public final class BlockHooks {
    /** Stands for the newer BlockHooks.TRY_WITH_EMPTY_HAND; {@link #resolve} turns it into the empty-hand step. */
    public static final InteractionResult TRY_WITH_EMPTY_HAND = InteractionResult.CONSUME_PARTIAL;

    private BlockHooks() {}

    /** The item step's result, or for TRY_WITH_EMPTY_HAND the empty-hand step (main hand only, as the newer game does). */
    public static InteractionResult resolve(InteractionResult itemStep, InteractionHand hand, Supplier<InteractionResult> emptyHandStep) {
        if (itemStep != TRY_WITH_EMPTY_HAND) {
            return itemStep;
        }
        return hand == InteractionHand.MAIN_HAND ? emptyHandStep.get() : InteractionResult.PASS;
    }

    /** BlockEntity.preRemoveSideEffects of the newer game: blocks call it first in onRemove, while the block entity is still there. */
    public static void beforeRemoval(BlockState state, Level level, BlockPos pos, BlockState newState) {
        if (level.isClientSide() || state.is(newState.getBlock())) {
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof PortBlockEntity port) {
            port.preRemoveSideEffects(pos, state);
        } else if (be instanceof PortContainerBlockEntity container) {
            container.preRemoveSideEffects(pos, state);
        }
    }

    /** ItemStack.consume: takes the amount unless the entity is a creative player. */
    public static void consume(ItemStack stack, int amount, @Nullable LivingEntity entity) {
        if (!(entity instanceof Player player && player.getAbilities().instabuild)) {
            stack.shrink(amount);
        }
    }
}
