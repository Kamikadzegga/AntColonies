package com.antcolonies.core.registry;

import com.antcolonies.AntColonies;
import com.google.gson.JsonObject;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

/**
 * A load condition, {@code antcolonies:registered}: an item, fluid or other built-in registry entry exists.
 * It reads only the built-in registries, so a client that loads a mod's data from its own jar decides as the server did.
 *
 * @param registry the registry's id (items when left out)
 * @param value    the entry's id
 */
public record RegisteredCondition(ResourceLocation registry, ResourceLocation value) implements ICondition {
    public static final ResourceLocation ID = AntColonies.id("registered");
    public static final IConditionSerializer<RegisteredCondition> SERIALIZER = new IConditionSerializer<>() {
        @Override
        public void write(JsonObject json, RegisteredCondition condition) {
            json.addProperty("registry", condition.registry().toString());
            json.addProperty("value", condition.value().toString());
        }

        @Override
        public RegisteredCondition read(JsonObject json) {
            return new RegisteredCondition(new ResourceLocation(GsonHelper.getAsString(json, "registry", Registries.ITEM.location().toString())),
                    new ResourceLocation(GsonHelper.getAsString(json, "value")));
        }

        @Override
        public ResourceLocation getID() {
            return ID;
        }
    };

    @Override
    public ResourceLocation getID() {
        return ID;
    }

    @Override
    public boolean test(IContext context) {
        Registry<?> entries = BuiltInRegistries.REGISTRY.get(registry);
        return entries != null && entries.containsKey(value);
    }
}
