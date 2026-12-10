package com.antcolonies.colony.model;

import java.util.ArrayList;
import java.util.List;

import com.antcolonies.colony.genetics.QueenData;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** The simulation's way into a colony's numbers, apart from what {@link Colony} lets items, GUIs and commands change. */
public final class ColonyAccess {
    public static double workers(Colony colony) {
        return colony.workers;
    }

    public static double eggs(Colony colony) {
        return colony.eggs;
    }

    public static double larvae(Colony colony) {
        return colony.larvae;
    }

    public static double food(Colony colony) {
        return colony.food;
    }

    public static double specialFood(Colony colony) {
        return colony.specialFood;
    }

    public static double health(Colony colony) {
        return colony.health;
    }

    public static double starvedMinutes(Colony colony) {
        return colony.starvedMinutes;
    }

    public static int stage(Colony colony) {
        return colony.stage;
    }

    public static long lastSimTime(Colony colony) {
        return colony.lastSimTime;
    }

    public static void setLastSimTime(Colony colony, long time) {
        colony.lastSimTime = time;
    }

    public static void setHealth(Colony colony, double health) {
        colony.health = Mth.clamp(health, 0, 1);
    }

    public static void setFood(Colony colony, double food, double starvedMinutes) {
        colony.food = Math.max(0, food);
        colony.starvedMinutes = Math.max(0, starvedMinutes);
    }

    public static void setSpecialFood(Colony colony, double special) {
        colony.specialFood = Math.max(0, special);
    }

    public static void setPopulation(Colony colony, double eggs, double larvae, double workers) {
        colony.eggs = Math.max(0, eggs);
        colony.larvae = Math.max(0, larvae);
        colony.workers = Math.max(0, workers);
    }

    /** New adults of the current species join: once (almost) every adult is of it, the former species is gone. */
    public static void addAdults(Colony colony, double workers) {
        double before = colony.workers;
        double added = workers;
        colony.workers += workers;
        if (colony.formerSpecies != null && added > 0) {
            double after = before + added;
            colony.conversion = after <= 0 ? 1 : Math.min(1, (colony.conversion * before + added) / after);
            if (colony.conversion > 0.995) {
                colony.conversion = 1;
                colony.formerSpecies = null;
            }
        }
    }

    /** The share of adults of the current species after old age took each kind by its own lifespan. */
    public static void setConversion(Colony colony, double conversion) {
        if (colony.formerSpecies == null) {
            return;
        }
        colony.conversion = Mth.clamp(conversion, 0, 1);
        if (colony.conversion > 0.995) {
            colony.conversion = 1;
            colony.formerSpecies = null;
        }
    }

    /** The stage earned over time (0: none), the adults it was earned with, progress to the next one and the minutes left (-1: not earning). */
    public static void setEarning(Colony colony, int earnedStage, double earnedAdults, double progress, double minutesLeft) {
        colony.earnedStage = earnedStage;
        colony.earnedAdults = earnedAdults;
        colony.earnProgress = Mth.clamp(progress, 0, 1);
        colony.earnMinutesLeft = minutesLeft;
    }

    public static double earnedAdults(Colony colony) {
        return colony.earnedAdults;
    }

    public static void killWorker(Colony colony) {
        colony.workers = Math.max(0, colony.workers - 1);
    }

    public static void countFound(Colony colony, int count) {
        colony.totalFound += count;
    }

    public static void countLaid(Colony colony, double count) {
        colony.totalLaid += count;
    }

    public static void killQueen(Colony colony) {
        colony.queen = null;
        colony.endFounding();
        colony.forgetEarnedStage();
    }

    /** The same Queen, grown into a stage: unlike a new Queen she keeps the stage the colony earned with her. */
    public static void growQueen(Colony colony, QueenData grown) {
        colony.queen = grown;
    }

    public static void beginFoundingBrood(Colony colony) {
        if (colony.founding == Founding.FEEDING) {
            colony.founding = Founding.BROOD;
            colony.foundingRaised = 0;
        }
    }

    public static void completeFounding(Colony colony) {
        colony.endFounding();
        colony.queenFounded = true;
    }

    public static double countFoundingRaised(Colony colony, double raised) {
        colony.foundingRaised += Math.max(0, raised);
        return colony.foundingRaised;
    }

    public static void setFoodFactor(Colony colony, double factor) {
        colony.foodFactor = factor;
    }

    public static void setNetwork(Colony colony, List<Colony.NetworkLink> links) {
        colony.network = List.copyOf(links);
    }

    public static void setStored(Colony colony, List<Colony.StoredItem> stored, int used, int slots) {
        colony.stored = List.copyOf(stored);
        colony.storageUsed = used;
        colony.storageSlots = slots;
    }

    /** A job site's own settings changed (a Jobs page click): its entry in the last step's list shows them until the next step. */
    public static void refreshAssignment(Colony colony, BlockPos pos, int requested, int mode, int priority, boolean enabled) {
        List<Colony.Assignment> list = new ArrayList<>(colony.assignments);
        for (int i = 0; i < list.size(); i++) {
            Colony.Assignment old = list.get(i);
            if (old.pos().equals(pos)) {
                list.set(i, new Colony.Assignment(old.pos(), old.kind(), old.assigned(), requested, old.capacity(), old.status(), old.rate(),
                        mode, priority, enabled));
            }
        }
        colony.assignments = List.copyOf(list);
    }

    public static void finish(Colony colony, int stage, int status, Colony.Stats stats, Colony.Activity activity,
                              List<Colony.Assignment> assignments, int maintenance) {
        colony.stage = stage;
        colony.status = status;
        colony.stats = stats;
        colony.activity = activity;
        colony.assignments = List.copyOf(assignments);
        colony.maintenanceWorkers = maintenance;
    }

    private ColonyAccess() {}
}
