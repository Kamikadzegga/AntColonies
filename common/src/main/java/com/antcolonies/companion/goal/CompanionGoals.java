package com.antcolonies.companion.goal;

import java.util.Map;
import java.util.WeakHashMap;

import com.antcolonies.companion.CompanionCommand;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jspecify.annotations.Nullable;

/** The Guard Form's behaviour, laid over what the ant does by nature: its own goals stay, these come first. */
public final class CompanionGoals {
    /** How far from its post a guarding companion fights, in blocks. */
    public static final double GUARD_RANGE = 14;
    /** How far from its place a staying companion goes for those after it or its owner (whoever hurts it: as far as a guard). */
    public static final double STAY_RANGE = 6;
    /** A following companion lets go of a fight when its owner is this far off. */
    public static final double FOLLOW_RANGE = 24;
    /** How long an owner's blow counts as a reason to fight its victim, in ticks: as long as the game keeps who hurt whom. */
    static final int RECENT_BLOW = 100;

    private static final int PRIORITY_POST = -4;
    private static final int PRIORITY_SHOOT = -3;
    private static final int PRIORITY_FOLLOW = -2;
    private static final int PRIORITY_HOP = -1;
    private static final int PRIORITY_TARGET = -4;

    /** Where each follower waits for its absent owner. Not saved: one that loads waits where it is. */
    private static final Map<Mob, BlockPos> WAITING = new WeakHashMap<>();

    /** Adds the goals to a companion that just entered a world (or just became one). It bites with its own attack goal. */
    public static void attach(Mob mob) {
        if (Companions.get(mob) == null || mob.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.getGoal() instanceof CompanionPostGoal)) {
            return;
        }
        mob.goalSelector.addGoal(PRIORITY_POST, new CompanionPostGoal(mob));
        mob.goalSelector.addGoal(PRIORITY_SHOOT, new CompanionShootGoal(mob));
        mob.goalSelector.addGoal(PRIORITY_FOLLOW, new CompanionFollowGoal(mob));
        mob.goalSelector.addGoal(PRIORITY_HOP, new CompanionHopGoal(mob));
        mob.targetSelector.addGoal(PRIORITY_TARGET, new CompanionTargetGoal(mob));
    }

    // --- Whom it fights ---

    /** Whether a companion may go for this target now: never a friend, and nobody without a reason or too far from where it belongs. */
    public static boolean mayFight(Mob mob, CompanionData data, LivingEntity target) {
        // A machine acting as a player (a fake player) is no one to fight.
        if (!target.isAlive() || target instanceof ArmorStand || target instanceof FakePlayer || data.ownedBy(target.getUUID())) {
            return false;
        }
        // Whoever hurt it or its pack is bitten back, as by a tamed wolf: other players too, PvP or not.
        if (CompanionDefence.attacker(mob, data, target)) {
            return within(mob, data, target, true);
        }
        if (Companions.friend(mob, data, target) || !within(mob, data, target, false)) {
            return false;
        }
        // One waiting for an absent owner only defends itself.
        return !waiting(mob, data) && fairGame(target) || provoked(mob, data, target);
    }

    /** Whether a fight it is in goes on: the same rules, but nobody needs a new reason. */
    static boolean keepsFighting(Mob mob, CompanionData data, LivingEntity target) {
        if (data.ownedBy(target.getUUID()) || target instanceof FakePlayer) {
            return false;
        }
        return CompanionDefence.attacker(mob, data, target) ? within(mob, data, target, true)
                : !Companions.friend(mob, data, target) && within(mob, data, target, false);
    }

    /** A follower whose owner is away (offline, dead, in another dimension): it waits where it is. */
    static boolean waiting(Mob mob, CompanionData data) {
        return data.command() == CompanionCommand.FOLLOW && Companions.owner(mob, data) == null;
    }

    /** Hostile by nature, and not one that blows up or is better left alone. Neutral mobs need a reason. */
    static boolean fairGame(LivingEntity target) {
        return target instanceof Enemy && !(target instanceof NeutralMob) && !(target instanceof Player) && !explodes(target) && !spared(target);
    }

    /** Hostile ones left alone unless they start it: piglins, the Warden, bosses, and mobs someone keeps (named, tied or riding). */
    private static boolean spared(LivingEntity target) {
        return target instanceof AbstractPiglin || target instanceof Warden || target.getType().builtInRegistryHolder().is(Tags.EntityTypes.BOSSES)
                || target.hasCustomName() || target.isPassenger() || target instanceof Mob mob && mob.isLeashed();
    }

    static boolean explodes(LivingEntity target) {
        return target instanceof Creeper || target instanceof Ghast;
    }

    /** It started it (against the ant or its owner), or the owner did. One that blows up is fought only when the owner hit it. */
    static boolean provoked(Mob mob, CompanionData data, LivingEntity target) {
        ServerPlayer owner = Companions.owner(mob, data);
        if (owner != null && ownerHit(owner, target)) {
            return true;
        }
        if (explodes(target)) {
            return false;
        }
        if (mob.getLastHurtByMob() == target || target instanceof Mob other && other.getTarget() == mob) {
            return true;
        }
        return owner != null && (owner.getLastHurtByMob() == target || target instanceof Mob other && other.getTarget() == owner);
    }

    /** The game forgets who hurt the owner after a while, but never whom the owner hurt: only a recent blow counts. */
    private static boolean ownerHit(ServerPlayer owner, LivingEntity target) {
        OwnerBlows.Blow blow = OwnerBlows.latest(owner);
        return blow != null && blow.victim() == target && owner.level().getGameTime() - blow.at() <= RECENT_BLOW;
    }

    /**
     * Whether a target is near enough to where the companion belongs: its owner, its post, or where it waits for its owner.
     * One that stays or waits fights whoever hurt it ({@code defending}) as far off as a guard would.
     */
    static boolean within(Mob mob, CompanionData data, LivingEntity target, boolean defending) {
        ServerPlayer owner = Companions.owner(mob, data);
        if (data.command() == CompanionCommand.FOLLOW && owner != null) {
            return target.distanceToSqr(owner) <= FOLLOW_RANGE * FOLLOW_RANGE;
        }
        double range = data.command() == CompanionCommand.GUARD || defending ? GUARD_RANGE : STAY_RANGE;
        BlockPos post = data.command() == CompanionCommand.FOLLOW ? waitingSpot(mob) : post(mob, data);
        return target.distanceToSqr(Vec3.atBottomCenterOf(post)) <= range * range;
    }

    static BlockPos post(Mob mob, CompanionData data) {
        return data.post().orElse(mob.blockPosition());
    }

    static @Nullable CompanionData data(Mob mob) {
        return Companions.get(mob);
    }

    // --- Waiting for its owner ---

    /** Where a follower waits for its absent owner: where it was when it began, so no fight draws it further off. */
    public static BlockPos waitingSpot(Mob mob) {
        return WAITING.computeIfAbsent(mob, Mob::blockPosition);
    }

    /** Its owner is back: it waits nowhere. */
    static void stopWaiting(Mob mob) {
        WAITING.remove(mob);
    }

    public static void clear() {
        WAITING.clear();
    }

    private CompanionGoals() {}
}
