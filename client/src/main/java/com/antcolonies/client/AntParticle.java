package com.antcolonies.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/** The mod's particles, all tinted by their option's color; the {@link Kind} sets how each moves and fades. */
public class AntParticle extends SingleQuadParticle {
    public enum Kind {
        SOIL, CRUMB, SPARKLE, GENE, EVOLUTION
    }

    /** Ticks between two sparks on the same spot of a Colony Connector link (ClientHooks lights each spot once a cycle). */
    public static final int LINK_CYCLE = 12;
    /** Set by {@link #addLinkSpark} while it adds one (client thread only). */
    private static boolean addingLinkSpark;

    private final SpriteSet sprites;
    private final Kind kind;
    private final float baseSize;
    private final float spin;
    /** A link spark goes at this age, as the next one takes its spot (0: it lives its whole lifetime). */
    private int removeAt;

    /** Adds a Colony Connector link spark: a sparkle that lives one link cycle and does not collide with blocks. */
    public static void addLinkSpark(Level level, ParticleOptions options, double x, double y, double z) {
        addingLinkSpark = true;
        try {
            level.addParticle(options, x, y, z, 0, 0, 0);
        } finally {
            addingLinkSpark = false;
        }
    }

    protected AntParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites, Kind kind) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.kind = kind;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.spin = (random.nextFloat() - 0.5F) * 0.2F;
        switch (kind) {
            case SOIL -> {
                lifetime = 14 + random.nextInt(10);
                quadSize = 0.035F + random.nextFloat() * 0.03F;
                gravity = 0.6F;
                hasPhysics = true;
            }
            case CRUMB -> {
                lifetime = 18 + random.nextInt(12);
                quadSize = 0.03F + random.nextFloat() * 0.02F;
                gravity = 0.4F;
                hasPhysics = true;
            }
            case SPARKLE -> {
                lifetime = 20 + random.nextInt(20);
                quadSize = 0.05F + random.nextFloat() * 0.05F;
                gravity = -0.01F;
                friction = 0.9F;
            }
            case GENE -> {
                lifetime = 30 + random.nextInt(20);
                quadSize = 0.06F + random.nextFloat() * 0.04F;
                gravity = -0.02F;
                friction = 0.95F;
            }
            case EVOLUTION -> {
                lifetime = 40 + random.nextInt(20);
                quadSize = 0.1F + random.nextFloat() * 0.08F;
                gravity = -0.015F;
                friction = 0.92F;
            }
        }
        if (addingLinkSpark && kind == Kind.SPARKLE) {
            // Its lifetime still paces its sprite, so it looks as a longer-lived sparkle does at the same age.
            removeAt = LINK_CYCLE - 1;
            hasPhysics = false;
        }
        baseSize = quadSize;
        roll = random.nextFloat() * Mth.TWO_PI;
        oRoll = roll;
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        if (removeAt > 0 && age >= removeAt) {
            remove();
            return;
        }
        super.tick();
        if (removed) {
            return;
        }
        setSpriteFromAge(sprites);
        oRoll = roll;
        roll += spin;
        float life = age / (float) lifetime;
        switch (kind) {
            case SPARKLE -> alpha = removeAt > 0 ? linkAlpha() : twinkle(age);
            case GENE -> {
                // Spiral up.
                xd += Mth.cos(age * 0.4F) * 0.002;
                zd += Mth.sin(age * 0.4F) * 0.002;
                alpha = 1 - life;
            }
            case EVOLUTION -> {
                quadSize = baseSize * (1 + life * 1.5F);
                alpha = 1 - life * life;
            }
            default -> alpha = 1 - life * 0.8F;
        }
    }

    private static float twinkle(int age) {
        return 0.5F + 0.5F * Mth.sin(age * 0.8F);
    }

    /** A link spark shines as the sparks one and two cycles older on its spot did together, while they would still live. */
    private float linkAlpha() {
        float clear = 1;
        for (int older = age; older < lifetime; older += LINK_CYCLE) {
            clear *= 1 - twinkle(older);
        }
        return 1 - clear;
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return kind == Kind.SOIL || kind == Kind.CRUMB ? super.getLightCoords(partialTick) : LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<ColorParticleOption> {
        private final SpriteSet sprites;
        private final Kind kind;

        public Provider(SpriteSet sprites, Kind kind) {
            this.sprites = sprites;
            this.kind = kind;
        }

        @Override
        public Particle createParticle(ColorParticleOption options, ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                                       RandomSource random) {
            AntParticle particle = new AntParticle(level, x, y, z, xd, yd, zd, sprites, kind);
            particle.setColor(options.getRed(), options.getGreen(), options.getBlue());
            return particle;
        }
    }
}
