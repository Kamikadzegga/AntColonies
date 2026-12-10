package com.antcolonies.port;

import java.util.function.BiFunction;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * The newer game's {@code new RecipeSerializer<>(mapCodec, streamCodec)} on 1.20.1, where a recipe also carries its id:
 * the codecs make the recipe and {@code withId} gives it the id it was loaded under.
 */
public final class CodecRecipeSerializer<T extends Recipe<?>> implements RecipeSerializer<T> {
    private final MapCodec<T> codec;
    private final StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec;
    private final BiFunction<T, ResourceLocation, T> withId;

    public CodecRecipeSerializer(MapCodec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec,
                                 BiFunction<T, ResourceLocation, T> withId) {
        this.codec = codec;
        this.streamCodec = streamCodec;
        this.withId = withId;
    }

    public MapCodec<T> codec() {
        return codec;
    }

    @Override
    public T fromJson(ResourceLocation id, JsonObject json) {
        T recipe = codec.codec().parse(JsonOps.INSTANCE, json).getOrThrow(false, error -> {});
        return withId.apply(recipe, id);
    }

    @Override
    public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
        return withId.apply(streamCodec.decode(new RegistryFriendlyByteBuf(buffer, Network.registryAccessOrNull())), id);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, T recipe) {
        streamCodec.encode(new RegistryFriendlyByteBuf(buffer, Network.registryAccessOrNull()), recipe);
    }
}
