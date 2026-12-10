package com.antcolonies.port;

import java.util.function.Supplier;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.RegistryObject;

/** 1.20.1 stand-in for NeoForge's DeferredHolder, over a Forge RegistryObject. */
public class DeferredHolder<R, T extends R> implements Supplier<T> {
    protected final RegistryObject<T> object;

    protected DeferredHolder(RegistryObject<T> object) {
        this.object = object;
    }

    @Override
    public T get() {
        return object.get();
    }

    public T value() {
        return object.get();
    }

    public ResourceLocation getId() {
        return object.getId();
    }

    @SuppressWarnings("unchecked")
    public ResourceKey<R> getKey() {
        return (ResourceKey<R>) object.getKey();
    }

    public boolean isBound() {
        return object.isPresent();
    }

    public boolean is(ResourceLocation id) {
        return object.getId().equals(id);
    }

    /** The registry holder, for vanilla methods that take one. */
    @SuppressWarnings("unchecked")
    public Holder<R> holder() {
        return (Holder<R>) object.getHolder().orElseThrow();
    }

    public static <R, T extends R> DeferredHolder<R, T> create(ResourceKey<? extends Registry<R>> registry, ResourceLocation id) {
        return new DeferredHolder<>(RegistryObject.create(id, registry, id.getNamespace()));
    }
}
