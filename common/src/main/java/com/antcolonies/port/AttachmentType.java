package com.antcolonies.port;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** 1.20.1 stand-in for NeoForge's AttachmentType: data of the mod's own on an entity (see {@link Attachments}). */
public final class AttachmentType<T> {
    final ResourceLocation id;
    final Supplier<T> defaultValue;
    final @Nullable Codec<T> codec;
    final @Nullable Supplier<? extends ValueIOSerializable> serializable;
    final boolean copyOnDeath;
    final @Nullable StreamCodec<? super RegistryFriendlyByteBuf, T> sync;

    private AttachmentType(Builder<T> builder) {
        this.id = builder.id;
        this.defaultValue = builder.defaultValue;
        this.codec = builder.codec;
        this.serializable = builder.serializable;
        this.copyOnDeath = builder.copyOnDeath;
        this.sync = builder.sync;
    }

    public static <T> Builder<T> builder(ResourceLocation id, Supplier<T> defaultValue) {
        return new Builder<>(id, defaultValue, null);
    }

    /** Data that saves itself through ValueOutput and reads itself back. */
    public static <S extends ValueIOSerializable> Builder<S> serializable(ResourceLocation id, Supplier<S> factory) {
        return new Builder<>(id, factory, factory);
    }

    public ResourceLocation id() {
        return id;
    }

    @Nullable
    Tag save(Object value) {
        if (serializable != null) {
            CompoundTag tag = new CompoundTag();
            ((ValueIOSerializable) value).serialize(ValueOutput.of(tag, Network.registryAccessOrNull()));
            return tag;
        }
        @SuppressWarnings("unchecked")
        T typed = (T) value;
        return codec == null ? null : codec.encodeStart(NbtOps.INSTANCE, typed).result().orElse(null);
    }

    @Nullable
    T load(Tag tag) {
        if (serializable != null) {
            T value = defaultValue.get();
            if (tag instanceof CompoundTag compound) {
                ((ValueIOSerializable) value).deserialize(ValueInput.of(compound, Network.registryAccessOrNull()));
            }
            return value;
        }
        return codec == null ? null : codec.parse(NbtOps.INSTANCE, tag).result().orElse(null);
    }

    public static final class Builder<T> {
        private final ResourceLocation id;
        private final Supplier<T> defaultValue;
        private @Nullable Codec<T> codec;
        private final @Nullable Supplier<? extends ValueIOSerializable> serializable;
        private boolean copyOnDeath;
        private @Nullable StreamCodec<? super RegistryFriendlyByteBuf, T> sync;

        private Builder(ResourceLocation id, Supplier<T> defaultValue, @Nullable Supplier<? extends ValueIOSerializable> serializable) {
            this.id = id;
            this.defaultValue = defaultValue;
            this.serializable = serializable;
        }

        public Builder<T> serialize(Codec<T> codec) {
            this.codec = codec;
            return this;
        }

        public Builder<T> serialize(MapCodec<T> codec) {
            this.codec = codec.codec();
            return this;
        }

        public Builder<T> copyOnDeath() {
            this.copyOnDeath = true;
            return this;
        }

        /** Every client that sees the entity gets the value, as it changes. */
        public Builder<T> sync(StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            this.sync = codec;
            return this;
        }

        public AttachmentType<T> build() {
            return new AttachmentType<>(this);
        }
    }
}
