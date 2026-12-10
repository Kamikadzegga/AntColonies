package com.antcolonies.core.advancement;

import java.util.Optional;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.species.AntSpecies;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** {@code antcolonies:colony}: a player is near (or opens) a Terrarium whose colony matches. Every condition is optional. */
public class ColonyTrigger extends SimpleCriterionTrigger<ColonyTrigger.TriggerInstance> {
    public static final ResourceLocation ID = AntColonies.id("colony");

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected TriggerInstance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new TriggerInstance(player, bool(json, "has_queen"), MinMaxBounds.Ints.fromJson(json.get("stage")),
                MinMaxBounds.Doubles.fromJson(json.get("adults")),
                Optional.ofNullable(json.get("species")).map(JsonElement::getAsString).map(ResourceLocation::new),
                Optional.ofNullable(json.get("category")).map(JsonElement::getAsString), MinMaxBounds.Ints.fromJson(json.get("best_trait")),
                bool(json, "queen_founded"), bool(json, "linked"));
    }

    private static Optional<Boolean> bool(JsonObject json, String key) {
        return Optional.ofNullable(json.get(key)).map(JsonElement::getAsBoolean);
    }

    public void trigger(ServerPlayer player, Colony colony, @Nullable AntSpecies species) {
        trigger(player, instance -> instance.matches(colony, species));
    }

    public static class TriggerInstance extends AbstractCriterionTriggerInstance {
        private final Optional<Boolean> hasQueen;
        private final MinMaxBounds.Ints stage;
        private final MinMaxBounds.Doubles adults;
        private final Optional<ResourceLocation> species;
        private final Optional<String> category;
        private final MinMaxBounds.Ints bestTrait;
        private final Optional<Boolean> queenFounded;
        private final Optional<Boolean> linked;

        public TriggerInstance(ContextAwarePredicate player, Optional<Boolean> hasQueen, MinMaxBounds.Ints stage, MinMaxBounds.Doubles adults,
                               Optional<ResourceLocation> species, Optional<String> category, MinMaxBounds.Ints bestTrait,
                               Optional<Boolean> queenFounded, Optional<Boolean> linked) {
            super(ID, player);
            this.hasQueen = hasQueen;
            this.stage = stage;
            this.adults = adults;
            this.species = species;
            this.category = category;
            this.bestTrait = bestTrait;
            this.queenFounded = queenFounded;
            this.linked = linked;
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            hasQueen.ifPresent(value -> json.addProperty("has_queen", value));
            json.add("stage", stage.serializeToJson());
            json.add("adults", adults.serializeToJson());
            species.ifPresent(value -> json.addProperty("species", value.toString()));
            category.ifPresent(value -> json.addProperty("category", value));
            json.add("best_trait", bestTrait.serializeToJson());
            queenFounded.ifPresent(value -> json.addProperty("queen_founded", value));
            linked.ifPresent(value -> json.addProperty("linked", value));
            return json;
        }

        boolean matches(Colony colony, @Nullable AntSpecies data) {
            if (hasQueen.isPresent() && hasQueen.get() != (colony.queen() != null)) {
                return false;
            }
            if (!stage.matches(colony.stage()) || !adults.matches(colony.adults())) {
                return false;
            }
            if (species.isPresent() && !species.get().equals(colony.species())) {
                return false;
            }
            if (category.isPresent() && (data == null || !category.get().equals(data.category().getSerializedName()))) {
                return false;
            }
            if (queenFounded.isPresent() && queenFounded.get() != colony.queenFounded()) {
                return false;
            }
            // Linked: another colony is online on one of its Colony Connector channels.
            if (linked.isPresent() && linked.get() != colony.network().stream().anyMatch(link -> link.online() && !link.self())) {
                return false;
            }
            if (!bestTrait.isAny()) {
                if (colony.queen() == null) {
                    return false;
                }
                int best = 0;
                for (int level : colony.queen().genome().levels()) {
                    best = Math.max(best, level);
                }
                return bestTrait.matches(best);
            }
            return true;
        }
    }
}
