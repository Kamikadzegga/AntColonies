package com.antcolonies.client;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.AntSpecies;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** The client's copy of the species data (synced from the server's datapacks). */
public final class ClientSpecies {
    /** Goes up each time the server sends tags or recipes again (AntColoniesClient): screens that show them make their rows again. */
    private static int dataVersion;
    /** Species looked up, by id (misses too), for one set of registries: dropped for other registries and on {@link #dataChanged}. */
    private static volatile Kept kept = new Kept(null);

    private record Kept(WeakReference<HolderLookup.Provider> registries, Map<ResourceLocation, Optional<AntSpecies>> species) {
        Kept(HolderLookup.@Nullable Provider registries) {
            this(new WeakReference<>(registries), new ConcurrentHashMap<>());
        }
    }

    public static int dataVersion() {
        return dataVersion;
    }

    /** Also on logout: the kept species go with the data. */
    public static void dataChanged() {
        dataVersion++;
        kept = new Kept(null);
    }

    public static @Nullable RegistryAccess registries() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            return minecraft.level.registryAccess();
        }
        return minecraft.getConnection() == null ? null : minecraft.getConnection().registryAccess();
    }

    public static @Nullable AntSpecies get(@Nullable ResourceLocation id) {
        return get(registries(), id);
    }

    /** {@link ModRegistries#species}, kept per id while the registries stay the same object (at most one entry per id asked for). */
    public static @Nullable AntSpecies get(HolderLookup.@Nullable Provider registries, @Nullable ResourceLocation id) {
        if (registries == null || id == null) {
            return null;
        }
        Kept now = kept;
        if (now.registries().get() != registries) {
            now = new Kept(registries);
            kept = now;
        }
        Optional<AntSpecies> species = now.species().get(id);
        if (species == null) {
            species = Optional.ofNullable(ModRegistries.species(registries, id));
            now.species().put(id, species);
        }
        return species.orElse(null);
    }

    /** Lookups kept now (for tests). */
    public static int keptCount() {
        return kept.species().size();
    }

    public static AntLook look(@Nullable ResourceLocation id) {
        AntSpecies species = get(id);
        return species == null ? AntLook.UNKNOWN : species.look();
    }

    public static List<Holder.Reference<AntSpecies>> all() {
        RegistryAccess registries = registries();
        if (registries == null) {
            return List.of();
        }
        return registries.lookup(ModRegistries.SPECIES).map(lookup -> lookup.listElements().toList()).orElse(List.of());
    }

    private ClientSpecies() {}
}
