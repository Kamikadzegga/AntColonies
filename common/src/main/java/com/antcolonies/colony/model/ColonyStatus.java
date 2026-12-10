package com.antcolonies.colony.model;

import java.util.ArrayList;
import java.util.List;

import java.util.Locale;
import net.minecraft.ChatFormatting;

/**
 * Problems and notes a colony or one of its structures can show, kept as bit flags: one int in saves and packets. A
 * flag's bit is its place here, so new flags go at the end or into the place of one never set.
 */
public enum ColonyStatus {
    NO_QUEEN(true),
    NO_FOOD(true),
    NO_WORKERS(true),
    /** A Queen Chamber whose colony has fewer adults than raising a Queen takes (in the place of the never set No Soldiers). */
    TOO_FEW_ADULTS(true),
    MISSING_CONNECTION(true),
    STORAGE_FULL(true),
    INCOMPATIBLE_SPECIES(true),
    INSUFFICIENT_MATERIALS(true),
    /** Laying, not room, holds the colony back: new adults only replace the old (in the place of the never set Two Colonies). */
    LAYING_LIMITED(false),
    UNKNOWN_SPECIES(true),
    NO_STORAGE(true),
    NO_SPECIAL_FOOD(true),
    CLIMATE(false),
    LOW_HEALTH(false),
    NO_NEST_CHAMBER(false),
    POPULATION_FULL(false),
    STARVING(true),
    WORKING(false),
    /** A redstone signal has paused this working chamber: it takes no ants. */
    PAUSED(false),
    /** The Queen is fed an evolution material, but this evolution happens only in another dimension. */
    WRONG_DIMENSION(true),
    /** Queen-only founding: the Queen waits for her food bar, or raises her first brood. */
    FOUNDING(false),
    /** Food is running low: the colony works, lays and grows more slowly. */
    LOW_FOOD(false),
    /** A focused Foraging Site's species has no finds of the kind it looks for: it works as if Balanced. */
    NOTHING_TO_FOCUS(false),
    /** The job site is turned off (its screen or the Terrarium's Jobs page): it takes no ants. */
    DISABLED(false),
    /** A Liquid Chamber whose ants' fluid or droplet is not in this game: they make nothing. */
    NO_DROPLET(true),
    /** The feed slot holds a species mutation's material: that mutation is made in the Genetic Laboratory. */
    NEEDS_LABORATORY(true),
    /** The Genetic Laboratory: the chosen mutation has not been researched by this player or their team. */
    NOT_RESEARCHED(true),
    /** The Genetic Laboratory: the Queen has not grown with a colony big enough for the chosen mutation. */
    QUEEN_NOT_GROWN(true),
    /** The Genetic Laboratory: everything is there but the FE the operation takes. */
    NO_POWER(true);

    private final boolean problem;

    ColonyStatus(boolean problem) {
        this.problem = problem;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public boolean in(int flags) {
        return (flags & bit()) != 0;
    }

    public boolean problem() {
        return problem;
    }

    public ChatFormatting color() {
        return this == WORKING ? ChatFormatting.GREEN : problem ? ChatFormatting.RED : ChatFormatting.GOLD;
    }

    public String translationKey() {
        return "status.antcolonies." + name().toLowerCase(Locale.ROOT);
    }

    public static List<ColonyStatus> of(int flags) {
        List<ColonyStatus> list = new ArrayList<>();
        for (ColonyStatus status : values()) {
            if (status.in(flags)) {
                list.add(status);
            }
        }
        return list;
    }
}
