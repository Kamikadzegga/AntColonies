package com.antcolonies.content.recipe;

import java.util.List;

import com.antcolonies.AntColonies;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModRecipes;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.RegistryFriendlyByteBuf;
import com.antcolonies.port.StreamCodec;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/**
 * One Droplet Centrifuge recipe: an item spun into a fluid for FE.
 *
 * @param ingredient what goes in, one per run (a droplet, but any item works)
 * @param result     the fluid and how many millibuckets one item gives
 * @param energy     FE one run takes in all, spread evenly over its time
 * @param time       ticks one run takes
 * @param id         the id the recipe was loaded under (1.20.1 recipes carry it)
 */
public record CentrifugingRecipe(Ingredient ingredient, FluidStack result, int energy, int time, ResourceLocation id)
        implements Recipe<Container> {
    public static final int DEFAULT_ENERGY = 400;
    public static final int DEFAULT_TIME = 40;
    private static final ResourceLocation UNNAMED = AntColonies.id("centrifuging");

    /** 26.x ingredient JSON: an item id, a "#tag", a list of them, or 1.20.1's own object form. */
    private static final Codec<Ingredient> INGREDIENT_CODEC = Codec.PASSTHROUGH.comapFlatMap(dynamic -> {
        try {
            return DataResult.success(Ingredient.fromJson(legacyIngredient(dynamic.convert(JsonOps.INSTANCE).getValue()), false));
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }, ingredient -> new Dynamic<>(JsonOps.INSTANCE, ingredient.toJson()));

    /** The fluid as 26.x writes it: {"id": fluid, "amount": mB}. */
    private static final Codec<FluidStack> FLUID_CODEC = RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.FLUID.byNameCodec().fieldOf("id").forGetter(FluidStack::getFluid),
            ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(FluidStack::getAmount)
    ).apply(i, FluidStack::new));

    public static final MapCodec<CentrifugingRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            INGREDIENT_CODEC.fieldOf("ingredient").forGetter(CentrifugingRecipe::ingredient),
            FLUID_CODEC.fieldOf("result").forGetter(CentrifugingRecipe::result),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("energy", DEFAULT_ENERGY).forGetter(CentrifugingRecipe::energy),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("time", DEFAULT_TIME).forGetter(CentrifugingRecipe::time)
    ).apply(i, CentrifugingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CentrifugingRecipe> STREAM_CODEC = StreamCodec.composite(
            StreamCodec.of((buf, ingredient) -> ingredient.toNetwork(buf), Ingredient::fromNetwork), CentrifugingRecipe::ingredient,
            StreamCodec.of((buf, fluid) -> fluid.writeToPacket(buf), FluidStack::readFromPacket), CentrifugingRecipe::result,
            ByteBufCodecs.VAR_INT, CentrifugingRecipe::energy,
            ByteBufCodecs.VAR_INT, CentrifugingRecipe::time,
            CentrifugingRecipe::new);

    public CentrifugingRecipe(Ingredient ingredient, FluidStack result, int energy, int time) {
        this(ingredient, result, energy, time, UNNAMED);
    }

    public CentrifugingRecipe withId(ResourceLocation id) {
        return new CentrifugingRecipe(ingredient, result, energy, time, id);
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    /** The fluid made, as a stack of one run's amount (1.20.1 has no amountless fluid resource). */
    public FluidStack fluid() {
        return result.copy();
    }

    /** Millibuckets one run makes. */
    public int amount() {
        return result.getAmount();
    }

    public int energyCost() {
        return (int) Math.min(Integer.MAX_VALUE, Math.round(energy * AntConfig.get(AntConfig.CENTRIFUGE_ENERGY_MULTIPLIER)));
    }

    public int duration() {
        return (int) Mth.clamp(Math.round(time * AntConfig.get(AntConfig.CENTRIFUGE_TIME_MULTIPLIER)), 1, 1_000_000);
    }

    public FluidStack createResult() {
        return result.copy();
    }

    @Override
    public boolean matches(Container input, Level level) {
        return ingredient.test(input.getItem(0));
    }

    /** The result is a fluid: there is no item to assemble. */
    @Override
    public ItemStack assemble(Container input, RegistryAccess registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<CentrifugingRecipe> getSerializer() {
        return ModRecipes.CENTRIFUGING_SERIALIZER.get();
    }

    @Override
    public RecipeType<CentrifugingRecipe> getType() {
        return ModRecipes.CENTRIFUGING.get();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY, ingredient);
    }

    /** Turns a 26.x ingredient ("id", "#tag" or a list of them) into 1.20.1 JSON; objects pass unchanged. */
    private static JsonElement legacyIngredient(JsonElement json) {
        if (json.isJsonPrimitive()) {
            String value = json.getAsString();
            JsonObject object = new JsonObject();
            if (value.startsWith("#")) {
                object.addProperty("tag", value.substring(1));
            } else {
                object.addProperty("item", value);
            }
            return object;
        }
        if (json.isJsonArray()) {
            JsonArray array = new JsonArray();
            json.getAsJsonArray().forEach(element -> array.add(legacyIngredient(element)));
            return array;
        }
        return json;
    }

    // --- Looking recipes up ---

    /** The client's copy, for lookups without a level (1.20.1 sends every recipe to every player). */
    private static volatile List<CentrifugingRecipe> clientRecipes = List.of();

    /** Called on the client when the server's recipes arrive, and with an empty list on leaving the world. */
    public static void setClientRecipes(List<CentrifugingRecipe> recipes) {
        clientRecipes = List.copyOf(recipes);
    }

    public static List<CentrifugingRecipe> all(@Nullable Level level) {
        if (level != null) {
            return level.getRecipeManager().getAllRecipesFor(ModRecipes.CENTRIFUGING.get());
        }
        return clientRecipes;
    }

    public static @Nullable CentrifugingRecipe find(@Nullable Level level, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (CentrifugingRecipe recipe : all(level)) {
            if (recipe.ingredient().test(stack)) {
                return recipe;
            }
        }
        return null;
    }
}
