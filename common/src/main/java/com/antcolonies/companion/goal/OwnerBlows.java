package com.antcolonies.companion.goal;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.jspecify.annotations.Nullable;

/**
 * Whom an owner hurt last. The game notes a blow by hand and an arrow for pets, but no trident, no spell, and no blow
 * on one part of a many-part mob (a dragon): those are noted here.
 */
public final class OwnerBlows {
    /** The victim, and the game time of the blow. */
    public record Blow(LivingEntity victim, long at) {}

    private static final Map<UUID, Blow> NOTED = new HashMap<>();

    /** An owner's harm to someone just now, by this means. */
    public static void note(ServerPlayer owner, LivingEntity victim, DamageSource source) {
        if (victim == owner || source.is(DamageTypeTags.IS_EXPLOSION)) {
            return;
        }
        // A blow by hand is the game's to note, and its sweep takes in bystanders: only a many-part mob's is lost there.
        boolean byHand = source.is(DamageTypes.PLAYER_ATTACK);
        // A spell may hurt a whole crowd: of it only the hostile are fought. A trident picks one, as an arrow does.
        if (byHand ? victim.isMultipartEntity() : victim instanceof Enemy || source.getDirectEntity() instanceof AbstractArrow) {
            NOTED.put(owner.getUUID(), new Blow(victim, owner.level().getGameTime()));
        }
    }

    /** The owner's latest blow, the game's own or one noted here, or null. */
    public static @Nullable Blow latest(ServerPlayer owner) {
        Blow noted = NOTED.get(owner.getUUID());
        LivingEntity victim = owner.getLastHurtMob();
        long at = owner.level().getGameTime() - (owner.tickCount - owner.getLastHurtMobTimestamp());
        if (noted != null && (victim == null || noted.at() >= at)) {
            return noted;
        }
        return victim == null ? null : new Blow(victim, at);
    }

    public static void forget(UUID owner) {
        NOTED.remove(owner);
    }

    public static void clear() {
        NOTED.clear();
    }

    private OwnerBlows() {}
}
