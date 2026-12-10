package com.antcolonies.content.block;

import com.antcolonies.client.ClientHooks;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.core.registry.ModBlockEntities;

import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** One of the colony chambers (see {@link StructureKind}); all share one block entity type. */
public class StructureBlock extends ColonyPartBlock {
    private final StructureKind kind;
    private final VoxelShape shape;

    public StructureBlock(StructureKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        // Every chamber is a full block: a nest behind a front glass.
        this.shape = Shapes.block();
    }

    public StructureKind structureKind() {
        return kind;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StructureBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return createTickerHelper(type, ModBlockEntities.STRUCTURE.get(), (l, pos, s, be) -> ClientHooks.structureTick(be));
        }
        return createTickerHelper(type, ModBlockEntities.STRUCTURE.get(), StructureBlockEntity::serverTick);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        ClientHooks.structureParticles(level, pos, kind, random);
    }

    /** A Colony Connector belongs to the player who places it. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player player && level.getBlockEntity(pos) instanceof StructureBlockEntity structure) {
            structure.placedBy(player);
        }
    }

    // --- A full Storage stays put ---

    /** Blast resistance of a Storage too full to break: no explosion spills its items. */
    private static final float UNBLASTABLE = 3_600_000F;

    private static boolean tooFull(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof StructureBlockEntity structure && structure.tooFullToBreak();
    }

    /** Tells the player why the Storage won't break: how many items it holds. */
    private static void refuse(BlockGetter level, BlockPos pos, Player player) {
        if (!player.level().isClientSide() && level.getBlockEntity(pos) instanceof StructureBlockEntity structure) {
            player.sendOverlayMessage(Component.translatable("message.antcolonies.storage_too_full", structure.storedItems())
                    .withStyle(ChatFormatting.RED));
            // A client that took the block away all the same gets its heap again.
            structure.contentsChanged();
        }
    }

    /** Mining a Storage too full to break makes no progress (clients know its item count, so it doesn't flicker). */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return tooFull(level, pos) ? 0 : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        super.attack(state, level, pos, player);
        if (tooFull(level, pos)) {
            refuse(level, pos, player);
        }
    }

    /** A refused break shows no break particles. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        return tooFull(level, pos) ? state : super.playerWillDestroy(level, pos, state, player);
    }

    /** A creative player can't break it either: the server says no and the block stays. */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, ItemStack toolStack, boolean willHarvest,
                                       FluidState fluid) {
        if (tooFull(level, pos)) {
            refuse(level, pos, player);
            return false;
        }
        return super.onDestroyedByPlayer(state, level, pos, player, toolStack, willHarvest, fluid);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return tooFull(level, pos) ? UNBLASTABLE : super.getExplosionResistance(state, level, pos, explosion);
    }

    /** A Wither or dragon doesn't break it either. */
    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !tooFull(level, pos) && super.canEntityDestroy(state, level, pos, entity);
    }

    // 26.1.2: every block still names its codec.
    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new StructureBlock(kind, properties));
    }
}
