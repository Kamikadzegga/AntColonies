package com.antcolonies.colony.research;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.core.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.HolderLookup;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * What one owner (a player or a team) has found out. Immutable; nothing in it is ever forgotten.
 *
 * @param research research entries discovered by scanning their material
 * @param species  species met in person: scanned, caught, kept in a colony or made in the laboratory
 * @param analysed species whose Queens have been analysed for compatibility
 */
public record Knowledge(Set<ResourceLocation> research, Set<ResourceLocation> species, Set<ResourceLocation> analysed) {
    public static final Knowledge EMPTY = new Knowledge(Set.of(), Set.of(), Set.of());

    private static final Codec<Set<ResourceLocation>> IDS = ResourceLocation.CODEC.listOf().xmap(Knowledge::ordered, List::copyOf);

    public static final Codec<Knowledge> CODEC = RecordCodecBuilder.create(i -> i.group(
            IDS.optionalFieldOf("research", Set.of()).forGetter(Knowledge::research),
            IDS.optionalFieldOf("species", Set.of()).forGetter(Knowledge::species),
            IDS.optionalFieldOf("analysed", Set.of()).forGetter(Knowledge::analysed)
    ).apply(i, Knowledge::new));

    private static final StreamCodec<ByteBuf, Set<ResourceLocation>> IDS_STREAM =
            ByteBufCodecs.IDENTIFIER.apply(ByteBufCodecs.list(4096)).map(Knowledge::ordered, List::copyOf);

    public static final StreamCodec<ByteBuf, Knowledge> STREAM_CODEC = StreamCodec.composite(
            IDS_STREAM, Knowledge::research,
            IDS_STREAM, Knowledge::species,
            IDS_STREAM, Knowledge::analysed,
            Knowledge::new);

    /** The three kinds of things an owner can come to know. */
    public enum Kind {
        RESEARCH,
        SPECIES,
        ANALYSIS;

        public static final StreamCodec<ByteBuf, Kind> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(id -> values()[Mth.clamp(id, 0, values().length - 1)],
                Kind::ordinal);
    }

    public Knowledge {
        research = ordered(research);
        species = ordered(species);
        analysed = ordered(analysed);
    }

    private static Set<ResourceLocation> ordered(Iterable<ResourceLocation> ids) {
        Set<ResourceLocation> set = new LinkedHashSet<>();
        ids.forEach(set::add);
        return Collections.unmodifiableSet(set);
    }

    public boolean knows(Kind kind, ResourceLocation id) {
        return switch (kind) {
            case RESEARCH -> research.contains(id);
            // Common Ants are where every player starts.
            case SPECIES -> species.contains(id) || ModRegistries.COMMON.equals(id);
            case ANALYSIS -> analysed.contains(id);
        };
    }

    public boolean knowsResearch(ResourceLocation id) {
        return knows(Kind.RESEARCH, id);
    }

    public boolean knowsSpecies(ResourceLocation id) {
        return knows(Kind.SPECIES, id);
    }

    /** Whether a species is known to the reader: met, or found in the world and so known from the start. */
    public boolean knowsSpecies(HolderLookup.@Nullable Provider registries, ResourceLocation id) {
        return knowsSpecies(id) || wild(registries, id);
    }

    /** A species that lives in the wild (it has spawn biomes): every player knows it from the start, like Common Ants. */
    public static boolean wild(HolderLookup.@Nullable Provider registries, ResourceLocation id) {
        AntSpecies species = ModRegistries.species(registries, id);
        return species != null && species.spawn().isPresent();
    }

    public boolean hasAnalysed(ResourceLocation id) {
        return knows(Kind.ANALYSIS, id);
    }

    public Knowledge with(Kind kind, ResourceLocation id) {
        return switch (kind) {
            case RESEARCH -> new Knowledge(plus(research, id), species, analysed);
            case SPECIES -> new Knowledge(research, plus(species, id), analysed);
            case ANALYSIS -> new Knowledge(research, species, plus(analysed, id));
        };
    }

    /** Everything either of the two knows: a player's own knowledge together with the team's. */
    public Knowledge union(Knowledge other) {
        return new Knowledge(both(research, other.research), both(species, other.species), both(analysed, other.analysed));
    }

    public boolean isEmpty() {
        return research.isEmpty() && species.isEmpty() && analysed.isEmpty();
    }

    private static Set<ResourceLocation> plus(Set<ResourceLocation> set, ResourceLocation id) {
        List<ResourceLocation> next = new ArrayList<>(set);
        next.add(id);
        return ordered(next);
    }

    private static Set<ResourceLocation> both(Set<ResourceLocation> a, Set<ResourceLocation> b) {
        List<ResourceLocation> next = new ArrayList<>(a);
        next.addAll(b);
        return ordered(next);
    }
}
