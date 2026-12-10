package com.antcolonies.content.entity;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.phys.AABB;

/**
 * The newer game's melee attack on 1.20.1: a bite lands when the attacker's box, widened sideways by the default
 * reach, meets the target's box (1.20.1 measures to the target's feet, so a big or a raised target is never reached).
 */
public class BoxMeleeAttackGoal extends MeleeAttackGoal {
    /** The newer game's Mob.DEFAULT_ATTACK_REACH. */
    private static final double REACH = Math.sqrt(2.04F) - 0.6F;

    public BoxMeleeAttackGoal(PathfinderMob mob, double speed, boolean followUnseen) {
        super(mob, speed, followUnseen);
    }

    /** The newer game's Mob.isWithinMeleeAttackRange, for the ants to use in its place. */
    public static boolean reaches(LivingEntity attacker, LivingEntity target) {
        AABB own = attacker.getBoundingBox();
        Entity vehicle = attacker.getVehicle();
        if (vehicle != null) {
            AABB ride = vehicle.getBoundingBox();
            own = new AABB(Math.min(own.minX, ride.minX), own.minY, Math.min(own.minZ, ride.minZ), Math.max(own.maxX, ride.maxX), own.maxY,
                    Math.max(own.maxZ, ride.maxZ));
        }
        return own.inflate(REACH, 0.0, REACH).intersects(target.getBoundingBox());
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target, double distanceSqr) {
        if (isTimeToAttack() && mob.isWithinMeleeAttackRange(target) && mob.getSensing().hasLineOfSight(target)) {
            resetAttackCooldown();
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(target);
        }
    }
}
