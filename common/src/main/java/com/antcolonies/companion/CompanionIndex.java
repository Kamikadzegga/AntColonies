package com.antcolonies.companion;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Every companion that is in the world on the server, by its own id: nobody has to search the world for them. One in a
 * chunk that is going away stays here until it is removed, since it may come back without joining again.
 */
public final class CompanionIndex {
    private static final Map<UUID, Mob> LOADED = new HashMap<>();

    /**
     * Adds a companion; a second one with the same id (a copied tube) becomes an individual of its own. The same mob
     * twice (one entity id) is not added: the one already in a world keeps its place and is returned (null: added).
     */
    static @Nullable Mob add(Mob mob) {
        CompanionData data = Companions.get(mob);
        if (data == null) {
            return null;
        }
        Mob other = LOADED.get(data.id());
        if (other != null && other != mob && !other.isRemoved()) {
            if (other.getUUID().equals(mob.getUUID())) {
                return other;
            }
            data = data.withId(UUID.randomUUID());
            Companions.set(mob, data);
        }
        LOADED.put(data.id(), mob);
        return null;
    }

    /** A copy that came through a portal takes the original's place (on 1.20.1 it joins before the original leaves). */
    static void replace(Mob original, Mob copy) {
        CompanionData data = Companions.get(copy);
        if (data != null) {
            LOADED.replace(data.id(), original, copy);
        }
    }

    static void remove(Mob mob) {
        CompanionData data = Companions.get(mob);
        if (data != null) {
            LOADED.remove(data.id(), mob);
        }
    }

    static void clear() {
        LOADED.clear();
    }

    /** The companion with this id, or null when it is not in the world (one that was removed is let go here). */
    public static @Nullable Mob byId(UUID id) {
        Mob mob = LOADED.get(id);
        if (mob != null && mob.isRemoved()) {
            LOADED.remove(id, mob);
            return null;
        }
        return mob;
    }

    /** Whether a player has a companion in the world: asked on every blow a player deals, machines' too, so it builds no list. */
    public static boolean hasAny(UUID owner) {
        for (Mob mob : LOADED.values()) {
            CompanionData data = Companions.get(mob);
            if (!mob.isRemoved() && data != null && data.ownedBy(owner)) {
                return true;
            }
        }
        return false;
    }

    /** Lets go of the companions of a world that is unloading: a mob of an unloaded chunk would otherwise keep the world in memory. */
    static void forgetLevel(Level level) {
        LOADED.values().removeIf(mob -> mob.isRemoved() || mob.level() == level);
    }

    /** A player's companions in the world. */
    public static List<Mob> of(UUID owner) {
        LOADED.values().removeIf(Entity::isRemoved);
        return LOADED.values().stream().filter(mob -> {
            CompanionData data = Companions.get(mob);
            return data != null && data.ownedBy(owner);
        }).toList();
    }

    private CompanionIndex() {}
}
