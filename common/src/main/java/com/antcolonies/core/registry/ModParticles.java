package com.antcolonies.core.registry;

import java.util.function.Supplier;

import com.antcolonies.AntColonies;
import com.antcolonies.port.ColorParticleOption;
import com.antcolonies.port.DeferredRegister;
import com.mojang.serialization.Codec;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;

/** Colored particles: soil and dust, food crumbs, crystal sparkles, genetic glints and the glow of an evolution. */
public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, AntColonies.MODID);

    public static final Supplier<ParticleType<ColorParticleOption>> SOIL = colored("soil");
    public static final Supplier<ParticleType<ColorParticleOption>> CRUMB = colored("crumb");
    public static final Supplier<ParticleType<ColorParticleOption>> SPARKLE = colored("sparkle");
    public static final Supplier<ParticleType<ColorParticleOption>> GENE = colored("gene");
    public static final Supplier<ParticleType<ColorParticleOption>> EVOLUTION = colored("evolution");

    private static Supplier<ParticleType<ColorParticleOption>> colored(String name) {
        return PARTICLE_TYPES.register(name, () -> new ParticleType<ColorParticleOption>(false, ColorParticleOption.DESERIALIZER) {
            @Override
            public Codec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }
        });
    }

    private ModParticles() {}
}
