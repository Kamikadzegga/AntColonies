package com.antcolonies.core.advancement;

import java.util.function.Supplier;

import net.minecraft.advancements.CriteriaTriggers;

/** The mod's advancement triggers; 1.20.1 has no registry for them, only CriteriaTriggers.register. */
public final class ModTriggers {
    private static final ColonyTrigger COLONY_TRIGGER = new ColonyTrigger();
    private static final CompanionTrigger COMPANION_TRIGGER = new CompanionTrigger();

    public static final Supplier<ColonyTrigger> COLONY = () -> COLONY_TRIGGER;

    public static final Supplier<CompanionTrigger> COMPANION = () -> COMPANION_TRIGGER;

    public static void register() {
        CriteriaTriggers.register(COLONY_TRIGGER);
        CriteriaTriggers.register(COMPANION_TRIGGER);
    }

    private ModTriggers() {}
}
