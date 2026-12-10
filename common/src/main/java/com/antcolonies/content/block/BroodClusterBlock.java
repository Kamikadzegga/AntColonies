package com.antcolonies.content.block;

import java.util.List;

import com.antcolonies.colony.species.Caste;
import com.antcolonies.content.blockentity.BroodClusterBlockEntity;
import com.antcolonies.content.blockentity.ItemComponents;
import com.antcolonies.content.entity.WildAnt;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModDecor;
import com.antcolonies.core.registry.ModEntities;
import com.antcolonies.core.registry.ModRegistries;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** An Ant Egg Cluster or Larva Cluster: a pile on the floor. One an anthill was built with ({@link #NATURAL}) hatches in time. */
public class BroodClusterBlock extends Block implements EntityBlock {
    /** Whether an anthill was built with it (and it hatches). A placed cluster never is. */
    public static final BooleanProperty NATURAL = BooleanProperty.create("natural");
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 5, 15);

    public BroodClusterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NATURAL, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NATURAL);
    }

    public boolean eggs() {
        return this == ModDecor.ANT_EGG_CLUSTER.get();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BroodClusterBlockEntity(pos, state);
    }

    /** The placed cluster's species goes to its block entity. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        ItemComponents.placed(level, pos, stack);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return ItemComponents.drops(super.getDrops(state, params), state, params);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState, LevelAccessor level, BlockPos pos,
                                     BlockPos neighbourPos) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, direction, neighbourState, level, pos, neighbourPos);
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return state.getValue(NATURAL);
    }

    /** The chance a random tick moves a live cluster on: one comes about every 68 seconds, so a stage lasts the configured minutes. */
    public static double stageChance() {
        return Math.min(1, 68.27 / (AntConfig.get(AntConfig.BROOD_CLUSTER_MINUTES) * 60));
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(NATURAL) && random.nextDouble() < stageChance()) {
            grow(state, level, pos, random);
        }
    }

    public boolean grow(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(NATURAL)) {
            return false;
        }
        BroodClusterBlockEntity cluster = level.getBlockEntity(pos) instanceof BroodClusterBlockEntity be ? be : null;
        ResourceLocation species = cluster == null || cluster.species() == null ? ModRegistries.COMMON : cluster.species();
        BlockPos anthill = cluster == null ? null : cluster.anthill();
        if (eggs()) {
            level.setBlock(pos, ModDecor.LARVA_CLUSTER.get().defaultBlockState().setValue(NATURAL, true), Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof BroodClusterBlockEntity larvae) {
                larvae.set(species, anthill);
            }
            level.playSound(null, pos, SoundEvents.FROGSPAWN_HATCH, SoundSource.BLOCKS, 0.6F, 1.4F);
            return true;
        }
        if (level.getEntitiesOfClass(WildAnt.class, new AABB(pos).inflate(AntConfig.get(AntConfig.ANTHILL_CROWD_RANGE))).size()
                >= AntConfig.get(AntConfig.ANTHILL_MAX_ANTS)) {
            return false;
        }
        int count = 1 + random.nextInt(3);
        for (int i = 0; i < count; i++) {
            WildAnt ant = ModEntities.WILD_ANT.get().create(level);
            if (ant == null) {
                continue;
            }
            ant.moveTo(pos.getX() + 0.5 + random.nextGaussian() * 0.2, pos.getY(), pos.getZ() + 0.5 + random.nextGaussian() * 0.2,
                    random.nextFloat() * 360, 0);
            ant.setSpecies(species);
            ant.setCaste(Caste.WORKER);
            if (anthill != null) {
                // One of the anthill's own: it keeps to the room it hatched in, and answers the anthill's alarm.
                ant.setGuardian(true);
                ant.setAnthill(anthill);
                ant.restrictTo(pos, 6);
                ant.setPersistenceRequired();
            }
            level.addFreshEntity(ant);
        }
        level.removeBlock(pos, false);
        level.playSound(null, pos, SoundEvents.FROGSPAWN_HATCH, SoundSource.BLOCKS, 0.8F, 1.0F);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0);
        return true;
    }

}
