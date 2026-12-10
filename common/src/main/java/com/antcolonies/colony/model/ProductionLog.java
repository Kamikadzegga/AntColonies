package com.antcolonies.colony.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;

/**
 * What a colony's ants put into its stores, item by item, per minute of game time over the last {@link #MINUTES} minutes.
 * Rates divide by the colony minutes simulated meanwhile, so a catch-up's finds count with the minutes they stand for.
 */
public final class ProductionLog {
    public static final int MINUTES = 30;
    public static final int MINUTE = 1200;
    /** Most items sent to a client: those it brought in most of. */
    private static final int SYNCED = 64;

    /** Per item, a ring of counts: slot {@code minute mod MINUTES} holds what came in during that minute. */
    private final Map<Item, int[]> counts = new LinkedHashMap<>();
    /** Colony minutes simulated in each slot: one a minute while it runs, many more in a catch-up. */
    private final double[] simulated = new double[MINUTES];
    private long newest = Long.MIN_VALUE;
    /** The game time of the first thing in the log, or -1 while it is empty: a young log averages over its own age. */
    private long start = -1;

    /** One item's part of the log, as saved: its counts for the minutes up to the newest, oldest first. */
    private record Entry(Item item, List<Integer> counts) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Entry::item),
                Codec.INT.listOf().fieldOf("counts").forGetter(Entry::counts)
        ).apply(i, Entry::new));
    }

    public record Total(Item item, long count) {}

    public void record(long time, Item item, int count) {
        if (count <= 0) {
            return;
        }
        advance(Math.floorDiv(time, MINUTE));
        if (start < 0) {
            start = time;
        }
        counts.computeIfAbsent(item, key -> new int[MINUTES])[slot(newest)] += count;
    }

    /** Counts {@code minutes} of colony time, simulated at {@code time} (a simulation step). */
    public void addMinutes(long time, double minutes) {
        if (minutes <= 0) {
            return;
        }
        advance(Math.floorDiv(time, MINUTE));
        simulated[slot(newest)] += minutes;
    }

    private void advance(long minute) {
        if (newest == Long.MIN_VALUE || minute - newest >= MINUTES) {
            counts.clear();
            Arrays.fill(simulated, 0);
            start = -1;
            newest = minute;
            return;
        }
        if (minute <= newest) {
            return;
        }
        for (long passed = newest + 1; passed <= minute; passed++) {
            int slot = slot(passed);
            for (int[] ring : counts.values()) {
                ring[slot] = 0;
            }
            simulated[slot] = 0;
        }
        newest = minute;
        counts.values().removeIf(ring -> Arrays.stream(ring).allMatch(value -> value == 0));
        if (counts.isEmpty()) {
            start = -1;
        }
    }

    private static int slot(long minute) {
        return (int) Math.floorMod(minute, (long) MINUTES);
    }

    public long total(long time, Item item) {
        int[] ring = counts.get(item);
        return ring == null ? 0 : total(ring, Math.floorDiv(time, MINUTE));
    }

    private long total(int[] ring, long minuteNow) {
        if (newest == Long.MIN_VALUE) {
            return 0;
        }
        long sum = 0;
        // The slots that are both filled (within MINUTES up to the newest) and still inside the window at this time.
        for (long minute = Math.max(newest - MINUTES + 1, minuteNow - MINUTES + 1); minute <= newest; minute++) {
            sum += ring[slot(minute)];
        }
        return sum;
    }

    public List<Total> totals(long time) {
        long minuteNow = Math.floorDiv(time, MINUTE);
        List<Total> totals = new ArrayList<>();
        counts.forEach((item, ring) -> {
            long sum = total(ring, minuteNow);
            if (sum > 0) {
                totals.add(new Total(item, sum));
            }
        });
        totals.sort((a, b) -> Long.compare(b.count(), a.count()));
        return totals;
    }

    public boolean isEmpty(long time) {
        return totals(time).isEmpty();
    }

    /**
     * How many colony minutes the totals at {@code time} cover, never less than one. After a catch-up that is more than
     * the {@link #MINUTES} of game time the window spans; a log kept without steps uses its own age.
     */
    public double minutes(long time) {
        double sum = 0;
        if (newest != Long.MIN_VALUE) {
            for (long minute = Math.max(newest - MINUTES + 1, Math.floorDiv(time, MINUTE) - MINUTES + 1); minute <= newest; minute++) {
                sum += simulated[slot(minute)];
            }
        }
        if (sum > 0) {
            return Math.max(1, sum);
        }
        if (start < 0) {
            return 1;
        }
        long from = Math.max(start, (Math.floorDiv(time, MINUTE) - MINUTES + 1) * MINUTE);
        return Mth.clamp((time - from) / (double) MINUTE, 1, MINUTES);
    }

    public double perMinute(long time, Item item) {
        return total(time, item) / minutes(time);
    }

    /** Writes the log: every item to a save, the items most brought in to a client ({@code sync}). */
    public void save(ValueOutput output, boolean sync) {
        ValueOutput child = output.child("production");
        child.putLong("newest", newest);
        child.putLong("start", start);
        int[] minutes = new int[MINUTES];
        for (int i = 0; i < MINUTES; i++) {
            minutes[i] = Float.floatToIntBits((float) simulated[slot(newest - MINUTES + 1 + i)]);
        }
        child.putIntArray("simulated", minutes);
        ValueOutput.TypedOutputList<Entry> list = child.list("items", Entry.CODEC);
        List<Map.Entry<Item, int[]>> entries = new ArrayList<>(counts.entrySet());
        if (sync && entries.size() > SYNCED) {
            entries.sort(Comparator.comparingLong((Map.Entry<Item, int[]> entry) -> sum(entry.getValue())).reversed());
            entries = entries.subList(0, SYNCED);
        }
        for (Map.Entry<Item, int[]> entry : entries) {
            List<Integer> ordered = new ArrayList<>(MINUTES);
            for (long minute = newest - MINUTES + 1; minute <= newest; minute++) {
                ordered.add(entry.getValue()[slot(minute)]);
            }
            list.add(new Entry(entry.getKey(), ordered));
        }
    }

    private static long sum(int[] ring) {
        return Arrays.stream(ring).asLongStream().sum();
    }

    /** Loads a saved or synced log; with none in {@code input} it keeps what it has. */
    public void load(ValueInput input) {
        input.child("production").ifPresent(child -> {
            counts.clear();
            Arrays.fill(simulated, 0);
            newest = child.getLongOr("newest", Long.MIN_VALUE);
            start = child.getLongOr("start", -1);
            if (newest == Long.MIN_VALUE) {
                start = -1;
                return;
            }
            for (Entry entry : child.listOrEmpty("items", Entry.CODEC)) {
                int[] ring = new int[MINUTES];
                for (int i = 0; i < Math.min(MINUTES, entry.counts().size()); i++) {
                    ring[slot(newest - MINUTES + 1 + i)] = Math.max(0, entry.counts().get(i));
                }
                counts.put(entry.item(), ring);
            }
            int[] minutes = child.getIntArray("simulated").orElse(null);
            if (minutes != null) {
                for (int i = 0; i < Math.min(MINUTES, minutes.length); i++) {
                    simulated[slot(newest - MINUTES + 1 + i)] = Math.max(0, Float.intBitsToFloat(minutes[i]));
                }
            } else if (start >= 0) {
                // Saved before steps were counted: one minute for each minute since it began.
                for (long minute = Math.max(newest - MINUTES + 1, Math.floorDiv(start, MINUTE)); minute <= newest; minute++) {
                    simulated[slot(minute)] = 1;
                }
            }
        });
    }
}
