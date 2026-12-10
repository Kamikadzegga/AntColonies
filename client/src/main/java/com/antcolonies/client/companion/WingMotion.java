package com.antcolonies.client.companion;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/** How far each winged ant in sight has its wings out. Only the client keeps this, and only while the ant is loaded. */
final class WingMotion {
    private static final Map<Mob, WingMotion> MOTIONS = new WeakHashMap<>();
    /** How much of the way out or in the wings go a tick. */
    private static final float SPREAD_RATE = 0.25F;
    /** Radians of a beat a tick: a beat every four or five ticks. */
    private static final float BEAT_RATE = 1.4F;

    private float spread;
    private float last = -1;

    static CompanionLook.Wings of(Mob mob, float partialTicks) {
        return MOTIONS.computeIfAbsent(mob, m -> new WingMotion()).next(mob, partialTicks);
    }

    private CompanionLook.Wings next(Mob mob, float partialTicks) {
        float time = mob.tickCount + partialTicks;
        boolean flying = !mob.onGround() && !mob.isPassenger() && mob.isAlive();
        if (last < 0 || time < last || time - last > 20) {
            spread = flying ? 1 : 0;
        } else {
            spread = Mth.approach(spread, flying ? 1 : 0, (time - last) * SPREAD_RATE);
        }
        last = time;
        // Eased, so the wings start and settle softly; ants do not beat in step.
        float eased = spread * spread * (3 - 2 * spread);
        return new CompanionLook.Wings(eased, time * BEAT_RATE + (mob.getId() % 7));
    }
}
