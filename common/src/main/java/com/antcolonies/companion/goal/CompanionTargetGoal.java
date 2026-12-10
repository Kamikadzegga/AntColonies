package com.antcolonies.companion.goal;

import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.EnumSet;

import com.antcolonies.companion.CompanionCommand;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.jspecify.annotations.Nullable;

/** Picks a companion's fights: whoever hurts its owner or it, whom its owner hits, and hostile mobs around. */
public class CompanionTargetGoal extends Goal {
    private static final double SIGHT = 10;
    /** Ticks between two looks around for hostile mobs. */
    private static final int LOOK_INTERVAL = 15;
    /** How long a fight goes on without seeing the enemy, in ticks. */
    private static final int MEMORY = 80;
    /** A fight in which no bite does harm for this long is let go: the enemy is out of reach or can't be hurt. */
    private static final int GIVE_UP = 200;

    private final Mob mob;
    private @Nullable LivingEntity found;
    private int nextLook;
    private int ownerHurtBy;
    /** The owner's blow last looked at: its victim held weakly (a blow the game still knows keeps it), and its time. */
    private WeakReference<LivingEntity> ownerHurtVictim = new WeakReference<>(null);
    private long ownerHurtAt;
    private boolean ownerHurtSeen;
    /** The ant's own last blow looked at; none yet, so even one on its first tick counts (a blow from before a save is gone on joining). */
    private int hurtBy = Integer.MIN_VALUE;
    private int unseen;
    /** When the fight began or its last bite did harm, in the ant's ticks. */
    private int lastBite;
    /** Whom it fought last and when that fight stopped: one taken up again soon (sight lost and found) is the same fight. */
    private @Nullable LivingEntity fought;
    private int stopped;
    /** Whether the owner's blows so far were taken as seen: a new goal (a new ant, one back from a tube or a trip) only minds new ones. */
    private boolean primed;
    /** The call for help from its pack it last answered. */
    private int alerted = Integer.MIN_VALUE;

    public CompanionTargetGoal(Mob mob) {
        this.mob = mob;
        this.nextLook = mob.getRandom().nextInt(LOOK_INTERVAL);
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        CompanionData data = CompanionGoals.data(mob);
        if (data == null) {
            return false;
        }
        if (fought != null && mob.tickCount - stopped > GIVE_UP) {
            // Too long ago to be taken up again as the same fight: not kept in memory any longer.
            fought = null;
        }
        found = wronged(data);
        if (found == null && mob.tickCount >= nextLook) {
            nextLook = mob.tickCount + LOOK_INTERVAL;
            found = look(data);
        }
        return found != null;
    }

    /** Someone new who hurt the owner or the ant, or whom the owner hit: each blow is looked at once. */
    private @Nullable LivingEntity wronged(CompanionData data) {
        ServerPlayer owner = Companions.owner(mob, data);
        if (owner == null) {
            primed = false;
        } else if (!primed) {
            ownerHurtBy = owner.getLastHurtByMobTimestamp();
            lookedAt(OwnerBlows.latest(owner));
            primed = true;
        }
        if (owner != null && data.command() != CompanionCommand.STAY) {
            LivingEntity attacker = owner.getLastHurtByMob();
            if (attacker != null && owner.getLastHurtByMobTimestamp() != ownerHurtBy) {
                ownerHurtBy = owner.getLastHurtByMobTimestamp();
                if (CompanionGoals.mayFight(mob, data, attacker)) {
                    return attacker;
                }
            }
            OwnerBlows.Blow blow = OwnerBlows.latest(owner);
            if (blow != null && !lookedAtAlready(blow)) {
                lookedAt(blow);
                if (!CompanionDefence.leavesBe(mob, blow.victim()) && CompanionGoals.mayFight(mob, data, blow.victim())) {
                    return blow.victim();
                }
            }
        }
        LivingEntity attacker = mob.getLastHurtByMob();
        if (attacker != null && mob.getLastHurtByMobTimestamp() != hurtBy) {
            hurtBy = mob.getLastHurtByMobTimestamp();
            if (CompanionGoals.mayFight(mob, data, attacker)) {
                return attacker;
            }
        }
        // A call for help is answered only by one with nothing to fight: it never draws an ant out of its own fight.
        CompanionDefence.Alert alert = CompanionDefence.alert(mob);
        if (alert != null && alert.at() != alerted && mob.getTarget() == null) {
            alerted = alert.at();
            LivingEntity packEnemy = alert.attacker();
            if (packEnemy != null && CompanionGoals.mayFight(mob, data, packEnemy)) {
                return packEnemy;
            }
        }
        return null;
    }

    private void lookedAt(OwnerBlows.@Nullable Blow blow) {
        ownerHurtSeen = blow != null;
        ownerHurtVictim = new WeakReference<>(blow == null ? null : blow.victim());
        ownerHurtAt = blow == null ? 0 : blow.at();
    }

    private boolean lookedAtAlready(OwnerBlows.Blow blow) {
        return ownerHurtSeen && ownerHurtVictim.get() == blow.victim() && ownerHurtAt == blow.at();
    }

    /** The nearest enemy in sight. A staying companion, or one waiting for its owner, only minds those that are after it or its owner. */
    private @Nullable LivingEntity look(CompanionData data) {
        boolean onlyThreats = data.command() == CompanionCommand.STAY || CompanionGoals.waiting(mob, data);
        double range = data.command() == CompanionCommand.GUARD ? CompanionGoals.GUARD_RANGE : SIGHT;
        ServerPlayer owner = Companions.owner(mob, data);
        return mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(range, 4, range),
                        other -> suspect(other, owner, onlyThreats) && !CompanionDefence.leavesBe(mob, other)
                                && CompanionGoals.mayFight(mob, data, other))
                .stream().sorted(Comparator.comparingDouble(mob::distanceToSqr)).limit(4)
                .filter(mob.getSensing()::hasLineOfSight).findFirst().orElse(null);
    }

    /** A quick look that sorts out nearly everyone: in a crowd of companions this is asked very often. */
    private boolean suspect(Mob other, @Nullable ServerPlayer owner, boolean onlyThreats) {
        if (other == mob) {
            return false;
        }
        LivingEntity victim = other.getTarget();
        return !onlyThreats && CompanionGoals.fairGame(other) || victim != null && (victim == mob || victim == owner);
    }

    @Override
    public void start() {
        mob.setTarget(found);
        unseen = 0;
        if (found != fought || mob.tickCount - stopped > GIVE_UP) {
            fought = found;
            lastBite = mob.tickCount;
        }
        remember(found);
    }

    /** A fight back at an attacker goes on after the game forgets who hurt it, as a wolf's does. */
    private void remember(@Nullable LivingEntity target) {
        CompanionData data = CompanionGoals.data(mob);
        if (data != null && target != null && CompanionDefence.attacker(mob, data, target)) {
            CompanionDefence.hold(mob, target);
        } else {
            CompanionDefence.release(mob);
        }
    }

    @Override
    public boolean canContinueToUse() {
        CompanionData data = CompanionGoals.data(mob);
        LivingEntity target = mob.getTarget();
        if (data == null || target == null || !CompanionGoals.keepsFighting(mob, data, target)) {
            return false;
        }
        // A new wrong outweighs the fight it is in.
        LivingEntity next = wronged(data);
        if (next != null && next != target) {
            mob.setTarget(next);
            unseen = 0;
            fought = next;
            lastBite = mob.tickCount;
            remember(mob.getTarget());
            return true;
        }
        lastBite = Math.max(lastBite, CompanionDefence.lastBite(mob));
        if (mob.tickCount - lastBite > GIVE_UP) {
            CompanionDefence.letGo(mob, target);
            fought = null;
            return false;
        }
        unseen = mob.getSensing().hasLineOfSight(target) ? 0 : unseen + 2;
        return target.isAlive() && unseen <= MEMORY;
    }

    @Override
    public void stop() {
        mob.setTarget(null);
        found = null;
        stopped = mob.tickCount;
        CompanionDefence.release(mob);
    }
}
