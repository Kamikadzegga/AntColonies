package com.antcolonies.colony;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.CraftingHelper;

/** 1.20.1 stand-ins for codecs newer vanilla has (Ingredient.CODEC, Item.CODEC, RGB colours, compact lists, validate). */
public final class PortCodecs {
    /** Item.CODEC: an item id as a holder. */
    public static final Codec<Holder<Item>> ITEM = BuiltInRegistries.ITEM.holderByNameCodec();

    /** Ingredient.CODEC: "id", "#tag" or a list of them as in the newer data files; the 1.20.1 object form also reads. */
    public static final Codec<Ingredient> INGREDIENT = ExtraCodecs.JSON.flatXmap(PortCodecs::readIngredient,
            ingredient -> DataResult.success(ingredient.toJson()));

    /** ExtraCodecs.RGB_COLOR_CODEC: a packed int or [r, g, b] in 0-1. */
    public static final Codec<Integer> RGB_COLOR = Codec.either(Codec.INT, ExtraCodecs.VECTOR3F).xmap(
            either -> either.map(Function.identity(), v -> 0xFF000000 | channel(v.x()) << 16 | channel(v.y()) << 8 | channel(v.z())),
            Either::left);

    private PortCodecs() {
    }

    /** ExtraCodecs.compactListCodec: one element alone or a list. */
    public static <T> Codec<List<T>> compactList(Codec<T> element) {
        return Codec.either(element.listOf(), element).xmap(either -> either.map(Function.identity(), List::of),
                list -> list.size() == 1 ? Either.right(list.get(0)) : Either.left(list));
    }

    /** Codec.validate. */
    public static <T> Codec<T> validate(Codec<T> codec, Function<T, DataResult<T>> check) {
        return ExtraCodecs.validate(codec, check);
    }

    /** MapCodec.validate. */
    public static <T> MapCodec<T> validate(MapCodec<T> codec, Function<T, DataResult<T>> check) {
        return ExtraCodecs.validate(codec, check);
    }

    private static int channel(float value) {
        return Mth.floor(value * 255.0F) & 0xFF;
    }

    private static DataResult<Ingredient> readIngredient(JsonElement json) {
        try {
            if (json.isJsonPrimitive()) {
                return DataResult.success(Ingredient.fromValues(Stream.of(value(json.getAsString()))));
            }
            if (json.isJsonArray() && allStrings(json.getAsJsonArray())) {
                List<Ingredient.Value> values = new ArrayList<>();
                for (JsonElement entry : json.getAsJsonArray()) {
                    values.add(value(entry.getAsString()));
                }
                return DataResult.success(Ingredient.fromValues(values.stream()));
            }
            return DataResult.success(CraftingHelper.getIngredient(json, false));
        } catch (JsonParseException | IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static boolean allStrings(JsonArray array) {
        for (JsonElement entry : array) {
            if (!entry.isJsonPrimitive()) {
                return false;
            }
        }
        return true;
    }

    private static Ingredient.Value value(String text) {
        if (text.startsWith("#")) {
            return new Ingredient.TagValue(TagKey.create(Registries.ITEM, new ResourceLocation(text.substring(1))));
        }
        ResourceLocation id = new ResourceLocation(text);
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
        if (item.isEmpty()) {
            throw new JsonParseException("Unknown item '" + id + "'");
        }
        return new Ingredient.ItemValue(new ItemStack(item.get()));
    }
}
