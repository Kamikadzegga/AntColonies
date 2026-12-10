package com.antcolonies.content.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/** A Guard Ant in its tube: its species, Soldier Strength (1 to 10) and health when picked up ({@code -1}: full). */
public record GuardData(ResourceLocation species, int strength, float health) {
    public static final Codec<GuardData> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("species").forGetter(GuardData::species),
            Codec.intRange(1, 10).optionalFieldOf("strength", 1).forGetter(GuardData::strength),
            Codec.FLOAT.optionalFieldOf("health", -1.0F).forGetter(GuardData::health)
    ).apply(i, GuardData::new));
    public static final StreamCodec<ByteBuf, GuardData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.IDENTIFIER, GuardData::species,
            ByteBufCodecs.VAR_INT, GuardData::strength,
            ByteBufCodecs.FLOAT, GuardData::health,
            GuardData::new);
}
