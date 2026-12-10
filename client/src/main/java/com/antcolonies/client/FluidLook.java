package com.antcolonies.client;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.core.registry.ModRegistries;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.neoforged.neoforge.fluids.FluidStack;

/** How a fluid looks, taken from the game's own fluid models: its still texture and its tint. */
public final class FluidLook {
    /** The pale tone of a fluid with no tint and no Liquid Ants. */
    private static final int PALE = 0xFFBFD8E6;

    /**
     * Each fluid's Liquid Ant crop colour (or {@link #PALE}), per species registry: weak by registry, so a new server's data
     * starts afresh; cleared on logout too (AntColoniesClient). Bounded by the fluids. Client thread only.
     */
    private static final Map<HolderLookup.RegistryLookup<AntSpecies>, Map<Fluid, Integer>> CROP_ACCENTS = new WeakHashMap<>();

    /** The fluid's still texture (on the block atlas). */
    public static TextureAtlasSprite sprite(Fluid fluid) {
        return model(fluid).stillMaterial().sprite();
    }

    /** The fluid's tint, opaque (white for fluids that have none). */
    public static int color(Fluid fluid) {
        FluidTintSource tint = model(fluid).fluidTintSource();
        return ARGB.opaque(tint == null ? -1 : tint.colorAsStack(new FluidStack(fluid, 1)));
    }

    /** One colour for the fluid where its texture can't be shown: its tint, else its Liquid Ants' crop colour, else a pale tone. */
    public static int accent(Fluid fluid) {
        int tint = color(fluid);
        if ((tint & 0xFFFFFF) != 0xFFFFFF) {
            return tint;
        }
        RegistryAccess registries = ClientSpecies.registries();
        HolderLookup.RegistryLookup<AntSpecies> species = registries == null ? null : registries.lookup(ModRegistries.SPECIES).orElse(null);
        if (species == null) {
            return PALE;
        }
        return CROP_ACCENTS.computeIfAbsent(species, key -> new HashMap<>()).computeIfAbsent(fluid, FluidLook::cropAccent);
    }

    private static int cropAccent(Fluid fluid) {
        Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
        for (var species : ClientSpecies.all()) {
            var liquid = species.value().liquid();
            if (liquid.isPresent() && liquid.get().fluid().equals(id) && species.value().look().crop().isPresent()) {
                return ARGB.opaque(species.value().look().crop().get());
            }
        }
        return PALE;
    }

    public static void clearCache() {
        CROP_ACCENTS.clear();
    }

    private static FluidModel model(Fluid fluid) {
        return Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
    }

    private FluidLook() {}
}
