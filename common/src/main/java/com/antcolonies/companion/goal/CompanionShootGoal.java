package com.antcolonies.companion.goal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.antcolonies.AntColonies;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.CompanionStats;
import com.antcolonies.companion.Equipment;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A Guard Ant with an Ant Laser: it fires a slow beam at its enemy, however near. Only an enemy right beside it (level
 * with its body, a gap of {@link #BITE} blocks or less) is bitten: this goal steps aside and the ant's own attack takes over.
 */
public class CompanionShootGoal extends Goal {
    public static final ResourceKey<DamageType> LASER = ResourceKey.create(Registries.DAMAGE_TYPE, AntColonies.id("ant_laser"));

    /** How far a beam reaches, in blocks. */
    public static final double RANGE = 16;
    /** An enemy level with it this close (blocks between the two hitboxes, sideways) is bitten; it shoots again past {@link #RESUME}. */
    private static final double BITE = 1;
    private static final double RESUME = 1.5;
    /** From this far it stops walking up and only shoots. */
    private static final double NEAR_ENOUGH = 10;
    /** Ticks it takes aim before the first beam of a fight. */
    private static final int AIM = 15;
    private static final double SPEED = 1.1;
    private static final int BEAM_COLOR = 0xFF3A2A;
    private static final double BEAM_STEP = 0.35;
    /** How near a player must be to a spark to be sent it: the game's own range for particles. */
    private static final double PARTICLE_RANGE = 32;

    private final Mob mob;
    private int nextShot;
    private int nextPath;

    public CompanionShootGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return armed() && !biteReaches(RESUME);
    }

    @Override
    public boolean canContinueToUse() {
        return armed() && !biteReaches(BITE);
    }

    private boolean armed() {
        CompanionData data = CompanionGoals.data(mob);
        LivingEntity target = mob.getTarget();
        return data != null && data.has(Equipment.LASER) && target != null && target.isAlive() && !mob.isPassenger();
    }

    /**
     * Whether its bite reaches the target, or will once it steps up to within this gap: a bite reaches only sideways
     * (the game's attack box is the ant's own box widened), so an enemy above or below its body is shot.
     */
    private boolean biteReaches(double gap) {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return true;
        }
        if (mob.isWithinMeleeAttackRange(target)) {
            return true;
        }
        AABB a = mob.getBoundingBox();
        AABB b = target.getBoundingBox();
        boolean level = b.minY < a.maxY && b.maxY > a.minY;
        double dx = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double dz = Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return level && Math.sqrt(dx * dx + dz * dz) <= gap;
    }

    @Override
    public void start() {
        nextShot = Math.max(nextShot, mob.tickCount + AIM);
        nextPath = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        mob.getLookControl().setLookAt(target, 30, 30);
        boolean sees = mob.getSensing().hasLineOfSight(target);
        double apart = mob.distanceTo(target);
        if (sees && apart <= NEAR_ENOUGH) {
            mob.getNavigation().stop();
        } else if (--nextPath <= 0) {
            nextPath = 10;
            mob.getNavigation().moveTo(target, SPEED);
        }
        if (sees && apart <= RANGE && mob.tickCount >= nextShot && mob.level() instanceof ServerLevel level) {
            nextShot = mob.tickCount + CompanionStats.laserTicks();
            shoot(level, target);
        }
    }

    /** One beam: it hits at once, for a share of the ant's bite. */
    private void shoot(ServerLevel level, LivingEntity target) {
        sendBeam(level, level.players(), mob.getEyePosition(), target.getBoundingBox().getCenter());
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.NEUTRAL, 0.5F, 1.9F);
        // No one stands at the beam's end to be pricked back by thorns: the ant caused it from afar.
        DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(LASER), null, mob);
        target.hurt(source, CompanionStats.laserDamage(mob));
    }

    /**
     * The beam's sparks, one every {@link #BEAM_STEP} blocks: each player gets the ones the game would send them (those
     * within its particle range) in one bundle, not a packet a spark.
     */
    public static void sendBeam(ServerLevel level, List<ServerPlayer> players, Vec3 from, Vec3 to) {
        Vec3 line = to.subtract(from);
        int steps = Math.max(1, (int) (line.length() / BEAM_STEP));
        DustParticleOptions spark = new DustParticleOptions(Vec3.fromRGB24(BEAM_COLOR).toVector3f(), 0.7F);
        for (ServerPlayer player : players) {
            if (player.level() != level) {
                continue;
            }
            List<Packet<ClientGamePacketListener>> sparks = new ArrayList<>();
            for (int i = 1; i <= steps; i++) {
                Vec3 at = from.add(line.scale(i / (double) steps));
                // As ServerLevel.sendParticles: the same packet, to a player within its range.
                if (player.blockPosition().closerToCenterThan(at, PARTICLE_RANGE)) {
                    sparks.add(new ClientboundLevelParticlesPacket(spark, false, at.x, at.y, at.z, 0, 0, 0, 0, 1));
                }
            }
            if (sparks.size() == 1) {
                player.connection.send(sparks.get(0));
            } else if (!sparks.isEmpty()) {
                player.connection.send(new ClientboundBundlePacket(sparks));
            }
        }
    }
}
