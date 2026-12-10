package com.antcolonies.companion.goal;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;

import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jspecify.annotations.Nullable;

/**
 * Fighting back, as a tamed wolf does: whoever hurts a companion is bitten back, players too whether PvP is on or not,
 * but never its owner or the owner's allies; and the owner's other companions nearby join in.
 */
public final class CompanionDefence {
    /** How long a call for help from the pack counts, in the called ant's ticks (as long as the game keeps who hurt whom). */
    private static final int ALERT_TICKS = 100;
    /** How far up and down the pack hears a call for help, as wolves do. */
    private static final double ALERT_RANGE_Y = 10;

    /**
     * One of its pack was hurt by this attacker, at this tick of its own. The attacker is held weakly: an ant at a post
     * keeps its last call for weeks, and a gone attacker (a player who logged out) is no one to fight anyway.
     */
    public record Alert(WeakReference<LivingEntity> held, int at) {
        Alert(LivingEntity attacker, int at) {
            this(new WeakReference<>(attacker), at);
        }

        public @Nullable LivingEntity attacker() {
            return held.get();
        }
    }

    private static final Map<Mob, Alert> ALERTS = new WeakHashMap<>();
    /** Whom each companion is fighting back at just now: the fight goes on after the game forgets who hurt it. */
    private static final Map<Mob, LivingEntity> GRUDGES = new WeakHashMap<>();
    /** How long a companion leaves be an enemy it could not bite, in its own ticks. */
    private static final int LEAVE_BE = 1200;
    /** The enemies each companion let go of as out of reach, and until when (its own ticks) it leaves them be. */
    private static final Map<Mob, Map<LivingEntity, Integer>> LET_GO = new WeakHashMap<>();
    /** When each companion's bite last did harm, in its own ticks: a bite the game counts as landed may do none (on a dragon). */
    private static final Map<Mob, Integer> BITES = new WeakHashMap<>();

    // --- Who ---

    /** Whether a target hurt this companion or its pack (or is the one it is fighting back at), and may be bitten for it. */
    public static boolean attacker(Mob mob, CompanionData data, LivingEntity target) {
        boolean wronged = mob.getLastHurtByMob() == target || GRUDGES.get(mob) == target || alerted(mob, target);
        return wronged && mayBite(mob, data, target);
    }

    /** As a tamed wolf: never its owner or the owner's allies, no machine, no player on Peaceful, nobody who can't be hurt, nothing that blows up. */
    static boolean mayBite(Mob mob, CompanionData data, LivingEntity target) {
        return !(target instanceof FakePlayer) && !Companions.ally(mob, data, target) && target.canBeSeenAsEnemy()
                && !CompanionGoals.explodes(target) && !(target instanceof Player && mob.level().getDifficulty() == Difficulty.PEACEFUL);
    }

    private static boolean alerted(Mob mob, LivingEntity target) {
        Alert alert = ALERTS.get(mob);
        return alert != null && alert.attacker() == target && mob.tickCount - alert.at() <= ALERT_TICKS;
    }

    // --- The pack ---

    /** A companion was hurt: the owner's other companions near it with nothing to fight yet are called to its side. */
    public static void alertPack(Mob hurt, CompanionData data, LivingEntity attacker) {
        if (data.owner().isEmpty() || !mayBite(hurt, data, attacker)) {
            return;
        }
        double range = hurt.getAttributeValue(Attributes.FOLLOW_RANGE);
        AABB area = AABB.unitCubeFromLowerCorner(hurt.position()).inflate(range, ALERT_RANGE_Y, range);
        for (Mob other : hurt.level().getEntitiesOfClass(Mob.class, area, other -> other != hurt && other.getTarget() == null
                && !other.isAlliedTo(attacker))) {
            CompanionData theirs = Companions.get(other);
            if (theirs != null && theirs.ownedBy(data.owner().get().id())) {
                ALERTS.put(other, new Alert(attacker, other.tickCount));
            }
        }
    }

    /** The latest call for help this companion heard, or null. */
    static @Nullable Alert alert(Mob mob) {
        return ALERTS.get(mob);
    }

    // --- The fight ---

    static void hold(Mob mob, LivingEntity target) {
        GRUDGES.put(mob, target);
    }

    static void release(Mob mob) {
        GRUDGES.remove(mob);
    }

    // --- Out of reach ---

    /** Its bite did harm just now. */
    public static void bit(Mob mob) {
        BITES.put(mob, mob.tickCount);
    }

    /** When its bite last did harm, in its own ticks. */
    static int lastBite(Mob mob) {
        return BITES.getOrDefault(mob, Integer.MIN_VALUE);
    }

    /** It could not bite this enemy for a while (too high, behind a wall, or not to be hurt): it leaves it be for now. */
    static void letGo(Mob mob, LivingEntity target) {
        LET_GO.computeIfAbsent(mob, key -> new WeakHashMap<>()).put(target, mob.tickCount + LEAVE_BE);
    }

    /** Whether it still leaves this enemy be: not gone for on sight, nor for its owner's blow, only for harm done. */
    public static boolean leavesBe(Mob mob, LivingEntity target) {
        Map<LivingEntity, Integer> left = LET_GO.get(mob);
        Integer until = left == null ? null : left.get(target);
        if (until == null) {
            return false;
        }
        if (mob.tickCount > until) {
            left.remove(target);
            return false;
        }
        return true;
    }

    /** A mob gone from the world takes its fights along: what it fought would otherwise keep it in memory. */
    public static void forget(Mob mob) {
        ALERTS.remove(mob);
        GRUDGES.remove(mob);
        LET_GO.remove(mob);
        BITES.remove(mob);
    }

    public static void clear() {
        ALERTS.clear();
        GRUDGES.clear();
        LET_GO.clear();
        BITES.clear();
    }

    private CompanionDefence() {}
}
