package com.antcolonies.content.entity;

import java.util.function.Consumer;

import com.antcolonies.companion.CompanionCommand;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** The wings of an ant: it flies in a fight and beside an owner who flies, and walks on the ground otherwise. */
public final class Wings {
    /** How long it stays up after its enemy is gone, in ticks: between two enemies of one fight it does not land. */
    private static final int LINGER = 30;
    /** The fastest a winged ant falls, in blocks a tick: it sinks on its wings. */
    private static final double SINK = 0.12;

    private final Mob mob;
    /** Swaps the ant's move control and navigation: true for the air, false for the ground. */
    private final Consumer<Boolean> flight;
    private boolean worn;
    private boolean air;
    private int stayUp;

    public Wings(Mob mob, Consumer<Boolean> flight) {
        this.mob = mob;
        this.flight = flight;
    }

    public boolean worn() {
        return worn;
    }

    /** Puts the wings on or takes them off (on the server): an ant in the air without them comes down. */
    public void wear(boolean worn) {
        if (mob.level().isClientSide()) {
            return;
        }
        this.worn = worn;
        if (!worn) {
            land();
        }
    }

    /** Every tick on the server: up while it fights, down when the fight is over. */
    public void tick() {
        if (!worn) {
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target != null && target.isAlive() || escorts()) {
            stayUp = mob.tickCount + LINGER;
        }
        boolean up = mob.tickCount < stayUp && !mob.isPassenger();
        if (up && !air) {
            air = true;
            flight.accept(true);
            mob.setNoGravity(true);
        } else if (!up && air) {
            land();
        }
        if (!air && mob.isNoGravity()) {
            mob.setNoGravity(false);
        }
        Vec3 motion = mob.getDeltaMovement();
        if (!air && motion.y < -SINK) {
            mob.setDeltaMovement(motion.x, -SINK, motion.z);
        }
    }

    /** Whether it is in flight now. */
    public boolean airborne() {
        return air;
    }

    /** Whether it follows an owner who is in the air (on elytra or in creative flight). */
    private boolean escorts() {
        CompanionData data = Companions.get(mob);
        if (data == null || data.command() != CompanionCommand.FOLLOW) {
            return false;
        }
        ServerPlayer owner = Companions.owner(mob, data);
        return owner != null && owner.level() == mob.level() && !owner.onGround() && (owner.isFallFlying() || owner.getAbilities().flying);
    }

    private void land() {
        if (air) {
            air = false;
            flight.accept(false);
        }
        if (mob.isNoGravity()) {
            mob.setNoGravity(false);
        }
    }
}
