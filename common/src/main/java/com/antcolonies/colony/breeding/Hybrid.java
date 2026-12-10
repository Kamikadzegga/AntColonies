package com.antcolonies.colony.breeding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;

/**
 * A hybrid species: a Queen Chamber crossing the two parent species may raise a Queen of {@code result} instead.
 *
 * @param chance          of the hybrid when the parents average {@code minAverageLevel}; better parents raise it, weaker cut it
 * @param minAverageLevel the average trait level the chance is for (no longer a requirement)
 */
public record Hybrid(ResourceLocation first, ResourceLocation second, ResourceLocation result, double chance, double minAverageLevel) {
    public static final Codec<Hybrid> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("first").forGetter(Hybrid::first),
            ResourceLocation.CODEC.fieldOf("second").forGetter(Hybrid::second),
            ResourceLocation.CODEC.fieldOf("result").forGetter(Hybrid::result),
            Codec.doubleRange(0, 1).fieldOf("chance").forGetter(Hybrid::chance),
            Codec.doubleRange(1, 10).optionalFieldOf("min_average_level", 1.0).forGetter(Hybrid::minAverageLevel)
    ).apply(i, Hybrid::new));

    public boolean matches(ResourceLocation a, ResourceLocation b) {
        return first.equals(a) && second.equals(b) || first.equals(b) && second.equals(a);
    }
}
