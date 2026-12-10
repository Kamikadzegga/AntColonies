package com.antcolonies.companion;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.antcolonies.companion.goal.CompanionTravel;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;

/**
 * Followers on their way to an owner who was moved all at once. One with no ground beside its owner yet (the chunks
 * there not in, the owner in the air) waits where it is, its chunk held, and goes as soon as there is.
 */
final class CompanionTrips {
    /** How long followers wait for ground beside their owner, in ticks. */
    private static final int WAIT_TICKS = 200;
    /** A waiting follower's own chunk is held: it stays in the world, and stands still. */
    private static final int HOLD_RADIUS = 1;

    /** Who is still on the way, how many went before (they spread out), and until when (server ticks). */
    private record Trip(Set<UUID> ants, int brought, long until) {}

    private static final Map<UUID, Trip> TRIPS = new HashMap<>();

    /** Sends these followers after their owner, together with any still on the way. */
    static void start(ServerPlayer player, List<Mob> followers) {
        Trip old = TRIPS.get(player.getUUID());
        Set<UUID> ants = new LinkedHashSet<>(old == null ? Set.of() : old.ants());
        for (Mob mob : followers) {
            CompanionData data = Companions.get(mob);
            if (data != null) {
                ants.add(data.id());
            }
        }
        TRIPS.put(player.getUUID(), new Trip(ants, old == null ? 0 : old.brought(), now(player) + WAIT_TICKS));
        tick(player);
    }

    /** Brings those of a player's followers on the way that have ground to go to now. */
    static void tick(ServerPlayer player) {
        Trip trip = TRIPS.get(player.getUUID());
        if (trip == null) {
            return;
        }
        int brought = trip.brought();
        Set<UUID> left = new LinkedHashSet<>();
        for (UUID id : trip.ants()) {
            Mob mob = CompanionIndex.byId(id);
            CompanionData data = Companions.get(mob);
            // Gone, dying, told to stay or tied up meanwhile: it is off the trip.
            if (mob == null || !mob.isAlive() || data == null || data.command() != CompanionCommand.FOLLOW || mob.isLeashed()) {
                continue;
            }
            if (CompanionTravel.bring(mob, player, brought)) {
                brought++;
            } else {
                left.add(id);
                hold(mob);
            }
        }
        if (left.isEmpty() || now(player) > trip.until()) {
            TRIPS.remove(player.getUUID());
        } else {
            TRIPS.put(player.getUUID(), new Trip(left, brought, trip.until()));
        }
    }

    static void forget(UUID player) {
        TRIPS.remove(player);
    }

    static void clear() {
        TRIPS.clear();
    }

    private static void hold(Mob mob) {
        if (mob.level() instanceof ServerLevel level) {
            level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(mob.blockPosition()), HOLD_RADIUS, mob.blockPosition());
        }
    }

    private static long now(ServerPlayer player) {
        return player.level().getServer().getTickCount();
    }

    private CompanionTrips() {}
}
