package com.antcolonies.content.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The flight of an ant with Ant Wings in a fight: it hovers beside its enemy, level with the upper half of it. */
public class WingedMoveControl<T extends Mob> extends FlyingMoveControl<T> {
    /** How far up its enemy's height it hovers, as a share of it. */
    private static final double UPPER_HALF = 0.6;
    /** The least it keeps above the ground, when the enemy is tall enough to bite from there. */
    private static final double MIN_ABOVE_GROUND = 1.0;
    /** The ant's feet may be no higher than this below the top of its enemy, or its bite would pass over it. */
    private static final double OVERLAP = 0.1;
    /** The most it climbs or sinks a tick while it finds its height, in blocks. */
    private static final double CLIMB = 0.3;
    /** How fast it flies at its enemy, as a share of its flying speed. */
    private static final double APPROACH = 1.2;
    /** How far down it looks for the ground under its enemy, in blocks. */
    private static final int GROUND_SCAN = 8;

    public WingedMoveControl(T mob) {
        super(mob, 20, true);
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        boolean fighting = target != null && target.isAlive();
        if (fighting && mob.getSensing().hasLineOfSight(target)) {
            // In sight it flies straight at its enemy: a path made from the ground would pull it down off its height.
            if (mob.isWithinMeleeAttackRange(target)) {
                operation = Operation.WAIT;
            } else {
                setWantedPosition(target.getX(), hoverHeight(target), target.getZ(), APPROACH);
            }
        }
        super.tick();
        if (fighting) {
            // The bite does not reach up or down: it has to stay level with part of the enemy.
            mob.setYya(0);
            double rise = Mth.clamp((hoverHeight(target) - mob.getY()) * 0.5, -CLIMB, CLIMB);
            mob.setDeltaMovement(mob.getDeltaMovement().x, rise, mob.getDeltaMovement().z);
        }
    }

    /** The height of its feet in a fight: in the enemy's upper half and off the ground, but never above where its bite reaches. */
    private double hoverHeight(LivingEntity target) {
        double wanted = Math.max(target.getY() + target.getBbHeight() * UPPER_HALF, groundUnder(target) + MIN_ABOVE_GROUND);
        return Math.min(wanted, target.getY() + target.getBbHeight() - OVERLAP);
    }

    /** The top of the ground under an entity, or far below it when there is none near. */
    private double groundUnder(LivingEntity entity) {
        BlockPos.MutableBlockPos pos = entity.blockPosition().mutable();
        for (int i = 0; i <= GROUND_SCAN; i++, pos.move(Direction.DOWN)) {
            BlockState state = entity.level().getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(entity.level(), pos);
            if (!shape.isEmpty()) {
                return pos.getY() + shape.max(Direction.Axis.Y);
            }
        }
        return entity.getY() - GROUND_SCAN;
    }
}
