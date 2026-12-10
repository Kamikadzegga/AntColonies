package com.antcolonies.content.block;

import com.antcolonies.AntColonies;
import com.antcolonies.client.ClientHooks;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.content.blockentity.HomeNestBlockEntity;
import com.antcolonies.content.blockentity.RaidedNest;
import com.antcolonies.content.blockentity.WildNestBlockEntity;
import com.antcolonies.content.entity.WildAnt;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModEntities;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.port.ItemData;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.FakePlayer;

import org.jspecify.annotations.Nullable;

/**
 * An ant nest: a wild anthill to raid with Tweezers, or, placed by a player, a home nest (see {@link HomeNestBlockEntity}).
 * A wild one has a {@link WildNestBlockEntity}, which keeps one ant walking around it.
 */
public class WildNestBlock extends Block implements EntityBlock {
    public static final BooleanProperty RECOVERING = BooleanProperty.create("recovering");
    /** Placed by a player: ants live in it and forage around it. World generation places nests without it. */
    public static final BooleanProperty HOME = BooleanProperty.create("home");
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 9, 15);

    private final ResourceLocation species;

    public WildNestBlock(String species, Properties properties) {
        super(properties);
        this.species = AntColonies.id(species);
        registerDefaultState(stateDefinition.any().setValue(RECOVERING, false).setValue(HOME, false));
    }

    public ResourceLocation species() {
        return species;
    }

    /** The species of the nest at a spot: a world nest answers for itself (a nest dweller may live in it), else the block's. */
    public ResourceLocation speciesAt(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof WildNestBlockEntity nest ? nest.species(level) : species;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(RECOVERING, HOME);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HOME, true);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HOME) ? new HomeNestBlockEntity(pos, state) : new WildNestBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        if (state.getValue(HOME)) {
            return type == ModBlockEntities.HOME_NEST.get()
                    ? (BlockEntityTicker<T>) (BlockEntityTicker<HomeNestBlockEntity>) HomeNestBlockEntity::serverTick : null;
        }
        return type == ModBlockEntities.WILD_NEST.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<WildNestBlockEntity>) WildNestBlockEntity::serverTick : null;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    public void raid(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        startRecovery(level, pos, state, level.getGameTime() + recoveryTicks());
        defend(level, pos, player);
    }

    /** Ticks a raided nest takes to recover (config nestRecoverySeconds). */
    private static int recoveryTicks() {
        return Math.max(1, AntConfig.get(AntConfig.NEST_RECOVERY_SECONDS) * 20);
    }

    /** Makes the nest recover until the game time {@code recoveredAt}. */
    private void startRecovery(Level level, BlockPos pos, BlockState state, long recoveredAt) {
        level.setBlock(pos, state.setValue(RECOVERING, true), Block.UPDATE_ALL);
        level.scheduleTick(pos, this, (int) Mth.clamp(recoveredAt - level.getGameTime(), 1, Integer.MAX_VALUE));
        if (level.getBlockEntity(pos) instanceof RaidedNest nest) {
            nest.setRecoveredAt(recoveredAt);
        }
    }

    // --- Moving a raided nest: its recovery goes with it ---

    /** A recovering nest picked up with Silk Touch keeps the time its ants are back on the item. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (state.getValue(RECOVERING)) {
            long recoveredAt = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof RaidedNest nest ? nest.recoveredAt() : 0;
            // A nest that never knew its time gets the full recovery.
            long carried = recoveredAt > 0 ? recoveredAt : params.getLevel().getGameTime() + recoveryTicks();
            drops.stream().filter(drop -> drop.is(asItem())).forEach(drop -> ItemData.set(drop, ModDataComponents.RECOVERED_AT.get(), carried));
        }
        return drops;
    }

    /** Placed from an item that still has its recovery to sit out, it goes on recovering. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        Long recoveredAt = ItemData.get(stack, ModDataComponents.RECOVERED_AT.get());
        if (!level.isClientSide() && recoveredAt != null && recoveredAt > level.getGameTime()) {
            startRecovery(level, pos, state, recoveredAt);
        }
    }

    /** Seconds until a raided nest's ants are back: 0 when they are (or its time has come), -1 when its time is not known. */
    public static int secondsToRecover(Level level, BlockPos pos, BlockState state) {
        if (!state.getOptionalValue(RECOVERING).orElse(false)) {
            return 0;
        }
        long recoveredAt = level.getBlockEntity(pos) instanceof RaidedNest nest ? nest.recoveredAt() : 0;
        if (recoveredAt <= 0) {
            return -1;
        }
        long left = recoveredAt - level.getGameTime();
        return left > 0 ? (int) ((left + 19) / 20) : 0;
    }

    /** Ends a raided nest's recovery once its time has come. The nest's own tick calls it, so time in an unloaded chunk counts. */
    public static void recover(Level level, BlockPos pos, BlockState state, RaidedNest nest) {
        if (state.getValue(RECOVERING) && nest.recoveredAt() > 0 && level.getGameTime() >= nest.recoveredAt()) {
            level.setBlock(pos, state.setValue(RECOVERING, false), Block.UPDATE_ALL);
        }
    }

    /** Minutes and seconds, as a timer shows them: 9:05. */
    public static String timer(int seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    /** The scheduled tick ends the recovery of a nest that does not know its time; one that does recovers by the clock. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(RECOVERING) && secondsToRecover(level, pos, state) <= 0) {
            level.setBlock(pos, state.setValue(RECOVERING, false), Block.UPDATE_ALL);
        }
    }

    /** A nest from before nests had a block entity gets one here: asking for it makes it. */
    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.getBlockEntity(pos);
    }

    /** Breaking or raiding a wild nest brings out one to three soldiers; a home nest's ants know you. */
    public void defend(ServerLevel level, BlockPos pos, Player player) {
        // A machine breaking it (a player stand-in) can't be fought: no soldiers for it.
        if (level.getBlockState(pos).getOptionalValue(HOME).orElse(false) || player instanceof FakePlayer) {
            return;
        }
        int soldiers = 1 + level.getRandom().nextInt(3);
        for (int i = 0; i < soldiers; i++) {
            WildAnt ant = ModEntities.WILD_ANT.get().create(level);
            if (ant == null) {
                continue;
            }
            ant.setSpecies(speciesAt(level, pos));
            ant.setCaste(Caste.SOLDIER);
            ant.moveTo(pos.getX() + 0.5 + level.getRandom().nextGaussian() * 0.4, pos.getY() + 0.6,
                    pos.getZ() + 0.5 + level.getRandom().nextGaussian() * 0.4, level.getRandom().nextFloat() * 360, 0);
            if (!WildAnt.ignores(player)) {
                ant.setTarget(player); // a player in full Chitin smells like the colony
            }
            level.addFreshEntity(ant);
        }
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel serverLevel && !player.isCreative()) {
            defend(serverLevel, pos, player);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        BlockHooks.beforeRemoval(state, level, pos, newState);
        super.onRemove(state, level, pos, newState, movedByPiston);
        // The newer game's isValidBlockState: a nest turned home or wild in place gets the block entity of its new kind.
        BlockEntity be = level.getBlockEntity(pos);
        if (state.is(newState.getBlock()) && (be instanceof WildNestBlockEntity wild && !wild.isValidBlockState(newState)
                || be instanceof HomeNestBlockEntity home && !home.isValidBlockState(newState))) {
            level.removeBlockEntity(pos);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        ClientHooks.nestParticles(level, pos, random);
    }
}
