package com.antcolonies.core.registry;

import java.util.function.Supplier;

import com.antcolonies.AntColonies;
import com.antcolonies.companion.FreeGuardAntRecipe;
import com.antcolonies.content.recipe.CentrifugingRecipe;
import com.antcolonies.content.recipe.FrameWoodRecipe;
import com.antcolonies.content.recipe.GlassDyeRecipe;
import com.antcolonies.port.CodecRecipeSerializer;
import com.antcolonies.port.DeferredRegister;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

/** The mod's one recipe type: the Droplet Centrifuge's (an item spun into a fluid). */
public final class ModRecipes {
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, AntColonies.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, AntColonies.MODID);

    public static final Supplier<RecipeType<CentrifugingRecipe>> CENTRIFUGING = RECIPE_TYPES.register("centrifuging",
            () -> RecipeType.simple(AntColonies.id("centrifuging")));
    public static final Supplier<RecipeSerializer<CentrifugingRecipe>> CENTRIFUGING_SERIALIZER = RECIPE_SERIALIZERS.register("centrifuging",
            () -> new CodecRecipeSerializer<>(CentrifugingRecipe.MAP_CODEC, CentrifugingRecipe.STREAM_CODEC, CentrifugingRecipe::withId));
    /** A Guard Ant's tube with a name tag loses its owner. */
    public static final Supplier<RecipeSerializer<FreeGuardAntRecipe>> FREE_GUARD_ANT = RECIPE_SERIALIZERS.register("free_guard_ant",
            () -> new CodecRecipeSerializer<>(FreeGuardAntRecipe.MAP_CODEC, FreeGuardAntRecipe.STREAM_CODEC, FreeGuardAntRecipe::withId));
    /** A colony block and a dye: the block with glass of that colour. */
    public static final Supplier<RecipeSerializer<GlassDyeRecipe>> GLASS_DYE = RECIPE_SERIALIZERS.register("glass_dye",
            () -> new CodecRecipeSerializer<>(GlassDyeRecipe.MAP_CODEC, GlassDyeRecipe.STREAM_CODEC, GlassDyeRecipe::withId));
    /** A colony block and a plank: the block with a frame of that wood. */
    public static final Supplier<RecipeSerializer<FrameWoodRecipe>> FRAME_WOOD = RECIPE_SERIALIZERS.register("frame_wood",
            () -> new CodecRecipeSerializer<>(FrameWoodRecipe.MAP_CODEC, FrameWoodRecipe.STREAM_CODEC, FrameWoodRecipe::withId));

    private ModRecipes() {}
}
