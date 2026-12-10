package com.antcolonies.colony.genetics;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Where a Queen comes from.
 *
 * @param parent     her mother's id
 * @param generation how many generations of rearing lie behind her
 * @param history    every species her line has been, oldest first
 */
public record Lineage(UUID id, String name, Optional<UUID> parent, int generation, List<ResourceLocation> history) {
    public static final Codec<Lineage> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Lineage::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(Lineage::name),
            UUIDUtil.CODEC.optionalFieldOf("parent").forGetter(Lineage::parent),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("generation", 0).forGetter(Lineage::generation),
            ResourceLocation.CODEC.listOf().optionalFieldOf("history", List.of()).forGetter(Lineage::history)
    ).apply(i, Lineage::new));

    public static final StreamCodec<ByteBuf, Lineage> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.UUID, Lineage::id,
            ByteBufCodecs.STRING_UTF8, Lineage::name,
            ByteBufCodecs.optional(ByteBufCodecs.UUID), Lineage::parent,
            ByteBufCodecs.VAR_INT, Lineage::generation,
            ByteBufCodecs.IDENTIFIER.apply(ByteBufCodecs.list(64)), Lineage::history,
            Lineage::new);

    public Lineage withSpecies(ResourceLocation species) {
        List<ResourceLocation> next = new ArrayList<>(history);
        if (next.isEmpty() || !next.get(next.size() - 1).equals(species)) {
            next.add(species);
        }
        // Long lines keep their newest 32 entries.
        while (next.size() > 32) {
            next.remove(0);
        }
        return new Lineage(id, name, parent, generation, List.copyOf(next));
    }
}
