package com.antcolonies.content.block;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** A block of a colony build (the Terrarium and the chambers): it knows which sides touch another part, so their frames join. */
public abstract class ColonyPartBlock extends ColonyEntityBlock {
    public static final Map<Direction, BooleanProperty> CONNECTED = PipeBlock.PROPERTY_BY_DIRECTION;

    protected ColonyPartBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState();
        for (BooleanProperty property : CONNECTED.values()) {
            state = state.setValue(property, false);
        }
        registerDefaultState(state.setValue(UPRIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        CONNECTED.values().forEach(builder::add);
        builder.add(UPRIGHT);
    }

    /** Whether the part's colony is built upright; its Formicarium decides it for the whole build. */
    public static final BooleanProperty UPRIGHT = BooleanProperty.create("upright");

    public static boolean upright(BlockState state) {
        return state.getBlock() instanceof ColonyPartBlock && state.getValue(UPRIGHT);
    }

    /** Whether a neighbour is part of a colony build (any colony: the frame is only a look). */
    public static boolean joins(BlockState neighbour) {
        return neighbour.getBlock() instanceof ColonyPartBlock;
    }

    /** How far a redstone check reaches: the neighbours, and the blocks that power them. */
    private static final int SIGNAL_REACH = 2;

    /**
     * Whether a redstone signal reaches a colony block, read only where its chunks are loaded: a block at the edge of
     * the loaded world counts as unpowered rather than load the chunk next to it.
     */
    public static boolean powered(Level level, BlockPos pos) {
        // The corners of the area the check reads lie in every chunk it touches.
        for (int dx = -SIGNAL_REACH; dx <= SIGNAL_REACH; dx += 2 * SIGNAL_REACH) {
            for (int dz = -SIGNAL_REACH; dz <= SIGNAL_REACH; dz += 2 * SIGNAL_REACH) {
                if (!level.isLoaded(pos.offset(dx, 0, dz))) {
                    return false;
                }
            }
        }
        return level.hasNeighborSignal(pos);
    }

    public static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        for (Map.Entry<Direction, BooleanProperty> entry : CONNECTED.entrySet()) {
            state = state.setValue(entry.getValue(), joins(level.getBlockState(pos.relative(entry.getKey()))));
        }
        return state;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        return state == null ? null : connect(state, context.getLevel(), context.getClickedPos());
    }

    /** Placed without a player (commands, structures, tests): it still looks at its neighbours. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        BlockState connected = connect(state, level, pos);
        if (connected != state) {
            level.setBlock(pos, connected, Block.UPDATE_CLIENTS);
        }
    }

    /** A dye colours the glass, a water bucket washes it, a plank sets the frame's wood; any other item does what it did. */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                          BlockHitResult hitResult) {
        InteractionResult changed = useOnLook(stack, level, pos, state, player);
        return changed != null ? changed : super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    /** What an item does to the block's look (its glass colour, its frame wood); null when it does neither. */
    @Nullable InteractionResult useOnLook(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
        InteractionResult dyed = GlassDye.use(stack, level, pos, state, player, hasScreen());
        return dyed != null ? dyed : FrameWood.use(stack, level, pos, state, player, hasScreen());
    }

    /** Whether a click opens a screen; the same dye or wood again then opens it instead of doing nothing. */
    protected boolean hasScreen() {
        return true;
    }

    /** Picking a dyed block, or one with another wood, gives its item with the colour and the wood. */
    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        ItemStack stack = super.getCloneItemStack(level, pos, state, includeData);
        BlockEntity be = level.getBlockEntity(pos);
        DyeColor dye = be instanceof GlassDye.Holder holder ? holder.glassDye() : null;
        FrameWood wood = be instanceof FrameWood.Holder holder ? holder.frameWood() : null;
        return FrameWood.withWood(dye == null ? stack : GlassDye.withColour(stack, dye), wood);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                                     BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        return state.setValue(CONNECTED.get(direction), joins(neighbourState));
    }
}
