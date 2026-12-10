package com.antcolonies.client.renderer;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.util.Mth;

/** A machine's turning part: an angle per block that speeds up and slows down smoothly when work starts or stops. */
final class Spinner {
    /** How much the speed may change a tick, in degrees a tick. */
    private final float rate;
    private final Map<Object, Turn> turns = new WeakHashMap<>();

    private static final class Turn {
        float angle;
        float speed;
        float time = Float.NaN;
    }

    Spinner(float rate) {
        this.rate = rate;
    }

    /** The part's angle in degrees at {@code now} (ticks), its speed moving toward {@code speed} degrees a tick. */
    float angle(Object block, float now, float speed, float rest) {
        Turn turn = turns.computeIfAbsent(block, key -> {
            Turn fresh = new Turn();
            fresh.angle = rest;
            fresh.speed = speed;
            return fresh;
        });
        float passed = Float.isNaN(turn.time) ? 0 : Math.clamp(now - turn.time, 0, 20);
        turn.time = now;
        float before = turn.speed;
        turn.speed = Mth.approach(turn.speed, speed, rate * passed);
        turn.angle = (turn.angle + (before + turn.speed) / 2 * passed) % 360;
        return turn.angle;
    }
}
