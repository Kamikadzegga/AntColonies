package com.antcolonies.client.screen;

import java.util.ArrayDeque;

import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ColonyHistory;

import org.jspecify.annotations.Nullable;

/**
 * A colony's per-minute rates as the Formicarium's screen shows them: the average of the last minute of steps it saw (each
 * step's own figure jumps: finds come in loads). Until a minute is seen, the history stands in for the time before it opened.
 */
public final class MinuteRates {
    public static final int EGGS = 0;
    public static final int RAISED = 1;
    public static final int FOOD_IN = 2;
    public static final int FOOD_OUT = 3;
    public static final int DIED = 4;
    /** The minute the rates are averaged over, in ticks. */
    public static final long WINDOW = 1200;
    /** How many of the history's newest samples stand in, and the seconds each stands for (a live sample stands for one). */
    private static final int HISTORY_SAMPLES = 2;
    private static final double HISTORY_WEIGHT = ColonyHistory.INTERVAL / 20.0;

    /** Samples, oldest first: the time it stands at, its weight in seconds, and the five rates. */
    private final ArrayDeque<double[]> samples = new ArrayDeque<>();
    private Colony.@Nullable Stats last;
    /** When the first live sample was taken: the history stands in for the minute before it. */
    private long firstLive = Long.MIN_VALUE;
    /** The detail syncs the colony had had when this screen first looked, and whether the history has stood in since. */
    private int detailsAtOpen = -1;
    private boolean seeded;

    /**
     * One frame: the colony's stats now (a new object after each sync) and its history. The history stands in only once a
     * detail sync came after the screen opened: the copy the client kept from an earlier look may be hours old.
     */
    public void observe(long time, Colony.Stats stats, ColonyHistory history, int detailSyncs) {
        if (detailsAtOpen < 0) {
            detailsAtOpen = detailSyncs;
        }
        if (stats != last) {
            last = stats;
            if (firstLive == Long.MIN_VALUE) {
                firstLive = time;
            }
            samples.addLast(new double[] {time, 1, stats.eggsLaid(), stats.adultsRaised(), stats.foodIn(), stats.foodOut(), stats.deaths()});
        }
        if (!seeded && detailSyncs != detailsAtOpen) {
            seeded = true;
            seed(history, firstLive == Long.MIN_VALUE ? time : firstLive);
        }
        while (samples.size() > 1 && samples.peekFirst()[0] < time - WINDOW) {
            samples.removeFirst();
        }
    }

    /** The history's newest samples, each standing for its 30 seconds just before {@code before}, put ahead of the live ones. */
    private void seed(ColonyHistory history, long before) {
        float[] eggs = history.values(ColonyHistory.Series.EGGS_LAID);
        float[] raised = history.values(ColonyHistory.Series.BORN);
        float[] in = history.values(ColonyHistory.Series.FOOD_IN);
        float[] out = history.values(ColonyHistory.Series.FOOD_OUT);
        float[] died = history.values(ColonyHistory.Series.DIED);
        for (int age = 0; age < Math.min(HISTORY_SAMPLES, eggs.length); age++) {
            int i = eggs.length - 1 - age;
            samples.addFirst(new double[] {before - 1 - age * (long) ColonyHistory.INTERVAL, HISTORY_WEIGHT,
                    eggs[i], raised[i], in[i], out[i], died[i]});
        }
    }

    /** One rate ({@link #EGGS} to {@link #DIED}) a minute, averaged by each sample's weight. */
    public double average(int rate) {
        double sum = 0;
        double weight = 0;
        for (double[] sample : samples) {
            sum += sample[1] * sample[2 + rate];
            weight += sample[1];
        }
        return weight <= 0 ? 0 : sum / weight;
    }
}
