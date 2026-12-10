package com.antcolonies.core.advancement;

import com.antcolonies.AntColonies;
import com.google.gson.JsonObject;

import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/** {@code antcolonies:companion}: something happened with a player's companion ("recruited", "level_10", "sad" and so on). */
public class CompanionTrigger extends SimpleCriterionTrigger<CompanionTrigger.TriggerInstance> {
    public static final ResourceLocation ID = AntColonies.id("companion");

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected TriggerInstance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new TriggerInstance(player, GsonHelper.getAsString(json, "what"));
    }

    public void trigger(ServerPlayer player, String what) {
        trigger(player, instance -> instance.what().equals(what));
    }

    public static class TriggerInstance extends AbstractCriterionTriggerInstance {
        private final String what;

        public TriggerInstance(ContextAwarePredicate player, String what) {
            super(ID, player);
            this.what = what;
        }

        public String what() {
            return what;
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            json.addProperty("what", what);
            return json;
        }
    }
}
