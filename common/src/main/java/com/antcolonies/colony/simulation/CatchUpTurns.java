package com.antcolonies.colony.simulation;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Shares a level's catch-up steps in a tick: every Formicarium at full speed while they fit, by turns in order of place past that. */
public final class CatchUpTurns {
    /** Catch-up steps one Formicarium runs in a tick at full speed. */
    public static final int STEPS_PER_COLONY = 4;
    /** Formicaria of one level that catch up at full speed together; more take turns. */
    public static final int FULL_SPEED_COLONIES = 10;
    /** Catch-up steps a level runs in one tick, all its Formicaria together: about 5 ms for ten big hunting colonies. */
    public static final int STEPS_PER_TICK = FULL_SPEED_COLONIES * STEPS_PER_COLONY;

    /** One per level, by dimension; holds only the places of Formicaria catching up, and is dropped when the level unloads. */
    private static final Map<ResourceKey<Level>, CatchUpTurns> LEVELS = new HashMap<>();

    private long tick = Long.MIN_VALUE;
    private int used;
    /** Places (as longs) that asked this tick and the steps they wanted, and those of the tick before: the turns go round the latter. */
    private final Long2IntOpenHashMap asking = new Long2IntOpenHashMap();
    private final Long2IntOpenHashMap waiting = new Long2IntOpenHashMap();
    /** Whose turn it is this tick; null while all that wait fit in the tick. */
    private @Nullable LongOpenHashSet turn;
    /** The last place served by turns: the next turn starts after it. */
    private long last = Long.MIN_VALUE;

    /** Catch-up steps the Formicarium at {@code pos} may run now, at most {@code wanted}. */
    public static int grant(ServerLevel level, BlockPos pos, int wanted) {
        return LEVELS.computeIfAbsent(level.dimension(), key -> new CatchUpTurns()).grant(level.getGameTime(), pos.asLong(), wanted);
    }

    /** The Formicarium at {@code pos} has nothing left to catch up on. */
    public static void done(ServerLevel level, BlockPos pos) {
        CatchUpTurns turns = LEVELS.get(level.dimension());
        if (turns != null) {
            turns.done(pos.asLong());
        }
    }

    public static void forget(ResourceKey<Level> dimension) {
        LEVELS.remove(dimension);
    }

    /** Steps for the Formicarium at {@code place} in tick {@code now}: all it wants while the budget lasts, unless it waits its turn. */
    public int grant(long now, long place, int wanted) {
        if (now != tick) {
            next(now);
        }
        if (wanted <= 0) {
            return 0;
        }
        asking.put(place, wanted);
        if (turn != null && !turn.contains(place)) {
            return 0;
        }
        int given = Math.max(0, Math.min(wanted, STEPS_PER_TICK - used));
        used += given;
        return given;
    }

    public void done(long place) {
        asking.remove(place);
    }

    /**
     * A new tick: those that asked last tick still wait. If they don't all fit, the ones after the last served take their
     * turn, as many as the steps they asked for last time fit the budget.
     */
    private void next(long now) {
        tick = now;
        used = 0;
        waiting.clear();
        waiting.putAll(asking);
        asking.clear();
        int wanted = 0;
        for (int steps : waiting.values()) {
            wanted += steps;
        }
        if (wanted <= STEPS_PER_TICK) {
            turn = null;
            return;
        }
        long[] places = waiting.keySet().toLongArray();
        Arrays.sort(places);
        int start = Arrays.binarySearch(places, last);
        start = start >= 0 ? start + 1 : -start - 1;
        turn = new LongOpenHashSet(FULL_SPEED_COLONIES);
        int seats = 0;
        for (int i = 0; i < places.length; i++) {
            long place = places[(start + i) % places.length];
            int steps = waiting.get(place);
            if (seats + steps > STEPS_PER_TICK) {
                break;
            }
            seats += steps;
            turn.add(place);
            last = place;
        }
    }
}
