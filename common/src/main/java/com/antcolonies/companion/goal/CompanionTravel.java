package com.antcolonies.companion.goal;

import java.util.Set;

import com.antcolonies.content.entity.AntLike;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.EndGatewayBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Puts a companion down beside someone, in the same world or in another: only on safe ground in loaded chunks. */
public final class CompanionTravel {
    private static final int ATTEMPTS = 24;
    private static final int REACH = 3;
    /** A crowd spreads a block further for every so many. */
    private static final int CROWD_PER_BLOCK = 12;
    private static final int MAX_SPREAD = 5;
    /** Rows of a column looked at beside someone: one above their feet down to one below. */
    private static final int NEAR_DEPTH = 2;
    /** Rows looked at for one brought to its owner: down to the ground under someone who flies or stands high. */
    private static final int BRING_DEPTH = 24;

    // --- To a player ---

    /** Where beside a player a companion would be put down now (on the ground under them if need be), or null: nowhere safe. */
    public static @Nullable BlockPos beside(Mob mob, ServerPlayer player, int before) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive() || player.isSpectator()) {
            return null;
        }
        return spot(mob, level, player.blockPosition(), before, BRING_DEPTH);
    }

    /** To a player wherever they are, beside them; {@code before} is how many went just before it. Whether it went: never into the air. */
    public static boolean bring(Mob mob, ServerPlayer player, int before) {
        BlockPos spot = beside(mob, player, before);
        if (spot == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        put(mob, level, spot);
        return true;
    }

    /** Puts a companion down on a spot found by {@link #beside}, in its own world or another. */
    public static void put(Mob mob, ServerLevel level, BlockPos spot) {
        mob.setTarget(null);
        // Out of a boat or minecart first: its ride would put it back at once.
        mob.stopRiding();
        if (mob.level() == level) {
            place(mob, spot);
        } else {
            teleport(mob, level, Vec3.atBottomCenterOf(spot));
        }
    }

    // --- Beside anyone ---

    /** Beside an entity in the same world, if there is room. One with wings is put in the air beside a target that flies. */
    public static boolean near(Mob mob, ServerLevel level, Entity target) {
        BlockPos spot = spot(mob, level, target.blockPosition(), 0, NEAR_DEPTH);
        if (spot == null && mob instanceof AntLike ant && ant.winged()) {
            spot = air(mob, level, target.blockPosition());
        }
        if (spot == null) {
            return false;
        }
        place(mob, spot);
        return true;
    }

    /** Free room round {@code center} with nothing under it, in chunks that are in. */
    private static @Nullable BlockPos air(Mob mob, ServerLevel level, BlockPos center) {
        RandomSource random = mob.getRandom();
        for (int i = 0; i < ATTEMPTS; i++) {
            BlockPos at = center.offset(random.nextIntBetweenInclusive(-REACH, REACH), random.nextInt(2), random.nextIntBetweenInclusive(-REACH, REACH));
            if (loaded(level, at) && level.getFluidState(at).isEmpty()
                    && level.noCollision(mob.getDimensions(mob.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(at)))) {
                return at;
            }
        }
        return null;
    }

    /**
     * Into another world beside an entity there, or onto its own spot: only for a target that stands on safe ground.
     *
     * @param before how many went there just before it
     */
    public static void to(Mob mob, ServerLevel level, Entity target, int before) {
        BlockPos spot = spot(mob, level, target.blockPosition(), before, NEAR_DEPTH);
        mob.setTarget(null);
        teleport(mob, level, spot == null ? target.position() : Vec3.atBottomCenterOf(spot));
    }

    private static void place(Mob mob, BlockPos spot) {
        mob.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, mob.getYRot(), mob.getXRot());
        mob.getNavigation().stop();
        mob.resetFallDistance();
    }

    private static void teleport(Mob mob, ServerLevel level, Vec3 at) {
        mob.getNavigation().stop();
        // Its owner may stand in a portal: with the wait a mob has after one, it does not go straight back through.
        mob.setPortalCooldown();
        // Into another world the game makes a copy of it from its saved state: it is still and unhurt before it goes.
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
        mob.teleportTo(level, at.x, at.y, at.z, Set.of(), mob.getYRot(), mob.getXRot());
    }

    // --- Where ---

    /**
     * A safe spot round {@code center}, or null: one level with it first, and only when there is none one further down (up
     * to {@code depth} rows), so an ant beside a ledge is not put on the ground far below.
     */
    private static @Nullable BlockPos spot(Mob mob, ServerLevel level, BlockPos center, int before, int depth) {
        BlockPos spot = search(mob, level, center, before, NEAR_DEPTH);
        return spot != null || depth <= NEAR_DEPTH ? spot : search(mob, level, center, before, depth);
    }

    /** One search: random columns round {@code center}, each looked at from one above it down {@code depth} rows. */
    private static @Nullable BlockPos search(Mob mob, ServerLevel level, BlockPos center, int before, int depth) {
        int reach = REACH + Math.min(MAX_SPREAD, before / CROWD_PER_BLOCK);
        RandomSource random = mob.getRandom();
        for (int i = 0; i < ATTEMPTS; i++) {
            BlockPos top = center.offset(random.nextIntBetweenInclusive(-reach, reach), 1, random.nextIntBetweenInclusive(-reach, reach));
            if (top.getX() == center.getX() && top.getZ() == center.getZ() || !loaded(level, top)) {
                continue;
            }
            BlockPos ground = ground(mob, level, top, depth);
            if (ground != null) {
                return ground;
            }
        }
        return null;
    }

    /** The first place down a column with something solid under it, if that place is safe. */
    private static @Nullable BlockPos ground(Mob mob, ServerLevel level, BlockPos top, int depth) {
        BlockPos.MutableBlockPos pos = top.mutable();
        for (int row = 0; row <= depth && pos.getY() > level.getMinBuildHeight(); row++, pos.move(Direction.DOWN)) {
            BlockPos below = pos.below();
            if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
                continue;
            }
            BlockPos at = pos.immutable();
            return safe(mob, level, at) ? at : null;
        }
        return null;
    }

    /** Whether a companion can be put down here: safe ground in a chunk that is in. */
    public static boolean canStand(Mob mob, ServerLevel level, BlockPos pos) {
        return loaded(level, pos) && safe(mob, level, pos);
    }

    /**
     * Never into a chunk that is not in: the ant would leave the world until that chunk comes. The blocks beside it are
     * looked at too, so the chunks round the spot must be in as well (or looking would load them on the spot).
     */
    private static boolean loaded(ServerLevel level, BlockPos pos) {
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                // Loaded for good, not only on its way in (which is all hasChunk tells).
                int chunkX = SectionPos.blockToSectionCoord(pos.getX() + dx);
                int chunkZ = SectionPos.blockToSectionCoord(pos.getZ() + dz);
                if (level.getChunkSource().getChunkNow(chunkX, chunkZ) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean safe(Mob mob, ServerLevel level, BlockPos pos) {
        // Its own world's path rules see fire, magma and the like round a spot; another world's are checked here by hand.
        if (mob.level() == level ? WalkNodeEvaluator.getBlockPathTypeStatic(level, pos.mutable()) != BlockPathTypes.WALKABLE : !standable(level, pos)) {
            return false;
        }
        return !(level.getBlockState(pos.below()).getBlock() instanceof LeavesBlock)
                && !portal(level.getBlockState(pos))
                && level.noCollision(mob.getDimensions(mob.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos)));
    }

    /** Firm ground with no fluid on it and nothing that burns or hurts at it or beside it. */
    private static boolean standable(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) || !level.getFluidState(pos).isEmpty()) {
            return false;
        }
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (hurts(level.getBlockState(near))) {
                return false;
            }
        }
        return true;
    }

    /** Fire, lava, magma, a lit campfire, powder snow and the plants that prick or wither. */
    private static boolean hurts(BlockState state) {
        return WalkNodeEvaluator.isBurningBlock(state) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.WITHER_ROSE);
    }

    /** 1.20.1 has no Portal block interface: its three portal blocks. */
    private static boolean portal(BlockState state) {
        return state.getBlock() instanceof NetherPortalBlock || state.getBlock() instanceof EndPortalBlock || state.getBlock() instanceof EndGatewayBlock;
    }

    private CompanionTravel() {}
}
