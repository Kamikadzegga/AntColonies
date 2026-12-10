package com.antcolonies.content.item;

import com.antcolonies.colony.species.Caste;
import com.antcolonies.colony.species.RetiredSpecies;
import com.antcolonies.core.config.AntConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Ants caught in a Test Tube: their species, caste and how many (a tube holds up to {@link #MAX}). */
public record AntSample(ResourceLocation species, Caste caste, int count) {
    public static final int MAX = 1000;
    /** How many a pinch of the Tweezers takes from a Terrarium (the Terrarium's buttons take a whole tube; config tweezersAnts). */
    public static int pinch() {
        return AntConfig.get(AntConfig.TWEEZERS_ANTS);
    }
    public static final Codec<AntSample> CODEC = RecordCodecBuilder.create(i -> i.group(
            RetiredSpecies.CODEC.fieldOf("species").forGetter(AntSample::species),
            Caste.CODEC.optionalFieldOf("caste", Caste.WORKER).forGetter(AntSample::caste),
            Codec.intRange(1, MAX).optionalFieldOf("count", 1).forGetter(AntSample::count)
    ).apply(i, AntSample::new));
    public static final StreamCodec<ByteBuf, AntSample> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.IDENTIFIER, AntSample::species,
            Caste.STREAM_CODEC, AntSample::caste,
            ByteBufCodecs.VAR_INT, AntSample::count,
            AntSample::new);

    public AntSample withCount(int count) {
        return new AntSample(species, caste, Mth.clamp(count, 1, MAX));
    }
}
