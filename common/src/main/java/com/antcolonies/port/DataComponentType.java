package com.antcolonies.port;

import java.util.function.BiConsumer;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 1.20.1 stand-in for the newer game's item data component: a value kept in the stack's NBT under its id. */
public class DataComponentType<T> {
    private final ResourceLocation id;
    private final @Nullable Codec<T> codec;

    protected DataComponentType(ResourceLocation id, @Nullable Codec<T> codec) {
        this.id = id;
        this.codec = codec;
    }

    public static <T> Builder<T> builder(ResourceLocation id) {
        return new Builder<>(id);
    }

    /** A vanilla component that 1.20.1 keeps somewhere of its own (the custom name, a dye colour...). */
    public static <T> DataComponentType<T> bridge(ResourceLocation id, Function<ItemStack, @Nullable T> getter,
                                                  BiConsumer<ItemStack, @Nullable T> setter) {
        return new DataComponentType<>(id, null) {
            @Override
            public @Nullable T get(ItemStack stack) {
                return getter.apply(stack);
            }

            @Override
            public void set(ItemStack stack, @Nullable T value) {
                setter.accept(stack, value);
            }
        };
    }

    public ResourceLocation id() {
        return id;
    }

    public @Nullable T get(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        Tag value = tag == null ? null : tag.get(id.toString());
        if (value == null || codec == null) {
            return null;
        }
        return codec.parse(NbtOps.INSTANCE, value).result().orElse(null);
    }

    public void set(ItemStack stack, @Nullable T value) {
        if (value == null) {
            CompoundTag tag = stack.getTag();
            if (tag != null) {
                tag.remove(id.toString());
                if (tag.isEmpty()) {
                    stack.setTag(null);
                }
            }
            return;
        }
        if (codec == null) {
            throw new IllegalStateException("Item data " + id + " has no codec");
        }
        codec.encodeStart(NbtOps.INSTANCE, value).result().ifPresent(encoded -> stack.getOrCreateTag().put(id.toString(), encoded));
    }

    @Override
    public String toString() {
        return id.toString();
    }

    public static final class Builder<T> {
        private final ResourceLocation id;
        private @Nullable Codec<T> codec;

        Builder(ResourceLocation id) {
            this.id = id;
        }

        public Builder<T> persistent(Codec<T> codec) {
            this.codec = codec;
            return this;
        }

        /** The whole stack NBT reaches clients in 1.20.1, so the stream codec is not needed. */
        public Builder<T> networkSynchronized(StreamCodec<?, T> codec) {
            return this;
        }

        public DataComponentType<T> build() {
            return new DataComponentType<>(id, codec);
        }
    }
}
