package com.antcolonies.colony.expedition;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.antcolonies.colony.PortCodecs;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.SpeciesOutput;
import com.antcolonies.core.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A simulated expedition into another dimension, run from a Nether or End Foraging Site; that dimension is never loaded.
 *
 * @param adapted the species (a species tag) that can go
 * @param rate    finds compared to an ordinary Foraging Site's
 * @param home    the dimension the expedition goes to
 */
public record Expedition(StructureKind site, TagKey<AntSpecies> adapted, double rate, ResourceKey<Level> home, Optional<Trail> trail,
                         List<Find> outputs) {
    public static final Codec<Expedition> CODEC = RecordCodecBuilder.create(i -> i.group(
            StructureKind.CODEC.fieldOf("site").forGetter(Expedition::site),
            TagKey.codec(ModRegistries.SPECIES).fieldOf("adapted").forGetter(Expedition::adapted),
            Codec.doubleRange(0, 1000).optionalFieldOf("rate", 1.0).forGetter(Expedition::rate),
            Level.RESOURCE_KEY_CODEC.fieldOf("home").forGetter(Expedition::home),
            Trail.CODEC.optionalFieldOf("trail").forGetter(Expedition::trail),
            Find.CODEC.listOf().optionalFieldOf("outputs", List.of()).forGetter(Expedition::outputs)
    ).apply(i, Expedition::new));

    /**
     * The trail pheromone a colony living in the expedition's dimension finds while foraging there, each find a chance.
     * Ants adapted to that dimension find it anywhere else too, at {@code awayChance}: far smaller, 0 for never.
     */
    public record Trail(Holder<Item> item, double chance, double awayChance) {
        public static final Codec<Trail> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("item").forGetter(Trail::item),
                Codec.doubleRange(0, 1).fieldOf("chance").forGetter(Trail::chance),
                Codec.doubleRange(0, 1).optionalFieldOf("away_chance", 0.0).forGetter(Trail::awayChance)
        ).apply(i, Trail::new));
    }

    /** One find: a species output (item or tag, weight, stage, rare...), and the species that make it (empty: every adapted one). */
    public record Find(SpeciesOutput output, List<ResourceLocation> species) {
        public static final Codec<Find> CODEC = PortCodecs.validate(RecordCodecBuilder.<Find>create(i -> i.group(
                SpeciesOutput.MAP_CODEC.forGetter(Find::output),
                ResourceLocation.CODEC.listOf().optionalFieldOf("species", List.of()).forGetter(Find::species)
        ).apply(i, Find::new)), find -> SpeciesOutput.validate(find.output()).map(output -> find));

        public boolean foundBy(ResourceLocation speciesId) {
            return species.isEmpty() || species.contains(speciesId);
        }
    }

    /** Expedition pace by species tier, 0 to 4: weak ants bring back less of the dimension's loot. */
    private static final double[] PACE = {0.3, 0.3, 0.6, 0.8, 1.0};

    /** The share of an expedition's finds ants of this species bring home, by their tier. */
    public static double pace(AntSpecies species) {
        return PACE[Mth.clamp(species.tier(), 0, PACE.length - 1)];
    }

    public List<SpeciesOutput> outputsFor(ResourceLocation speciesId) {
        return outputs.stream().filter(find -> find.foundBy(speciesId)).map(Find::output).toList();
    }

    public boolean adapted(HolderLookup.@Nullable Provider registries, ResourceLocation speciesId) {
        if (registries == null) {
            return false;
        }
        return registries.lookup(ModRegistries.SPECIES)
                .flatMap(lookup -> lookup.get(ResourceKey.create(ModRegistries.SPECIES, speciesId)))
                .map(holder -> holder.is(adapted))
                .orElse(false);
    }

    public List<ResourceLocation> adaptedSpecies(HolderLookup.@Nullable Provider registries) {
        if (registries == null) {
            return List.of();
        }
        return registries.lookup(ModRegistries.SPECIES)
                .flatMap(lookup -> lookup.get(adapted))
                .map(set -> set.stream().map(holder -> holder.unwrapKey().map(ResourceKey::location).orElse(null))
                        .filter(Objects::nonNull).toList())
                .orElse(List.of());
    }

    public static @Nullable Expedition forSite(HolderLookup.@Nullable Provider registries, StructureKind kind) {
        if (registries == null || !kind.expedition()) {
            return null;
        }
        return registries.lookup(ModRegistries.EXPEDITION)
                .flatMap(lookup -> lookup.listElements().map(Holder::value).filter(e -> e.site() == kind).findFirst())
                .orElse(null);
    }

    public static List<Expedition> all(HolderLookup.@Nullable Provider registries) {
        if (registries == null) {
            return List.of();
        }
        return registries.lookup(ModRegistries.EXPEDITION).map(lookup -> lookup.listElements().map(Holder::value).toList()).orElse(List.of());
    }
}
