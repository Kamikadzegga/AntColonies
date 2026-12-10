package com.antcolonies.content.block;

import com.antcolonies.client.ClientHooks;
import com.antcolonies.colony.model.DecorKind;
import com.antcolonies.content.blockentity.DecorBlockEntity;
import com.antcolonies.core.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** A colony decoration (see {@link DecorKind}): joins a colony like a chamber and passes the join on; no screen, slots or signal. */
public class DecorBlock extends ColonyPartBlock {
    private final DecorKind kind;

    public DecorBlock(DecorKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public DecorKind decorKind() {
        return kind;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DecorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return createTickerHelper(type, ModBlockEntities.DECOR.get(), (l, pos, s, be) -> ClientHooks.decorTick(be));
        }
        return createTickerHelper(type, ModBlockEntities.DECOR.get(), DecorBlockEntity::serverTick);
    }

    /** Nothing to open: a click passes, so a block can be placed against it. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        return InteractionResult.PASS;
    }

    @Override
    protected boolean hasScreen() {
        return false;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return false;
    }

    // 26.1.2: every block still names its codec.
    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new DecorBlock(kind, properties));
    }
}
