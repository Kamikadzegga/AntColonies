package com.antcolonies.port;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;

/** 1.20.1 stand-in for the newer game's ValueOutput: typed writes into a CompoundTag. */
public class ValueOutput {
    private final CompoundTag tag;
    private final HolderLookup.@Nullable Provider lookup;
    private @Nullable DynamicOps<Tag> ops;

    protected ValueOutput(CompoundTag tag, HolderLookup.@Nullable Provider lookup) {
        this.tag = tag;
        this.lookup = lookup;
    }

    public static ValueOutput of(CompoundTag tag, HolderLookup.@Nullable Provider lookup) {
        return new ValueOutput(tag, lookup);
    }

    /** With the registries of the side this runs on (see {@link Network#registryAccess}). */
    public static ValueOutput of(CompoundTag tag) {
        return new ValueOutput(tag, Network.registryAccessOrNull());
    }

    public CompoundTag tag() {
        return tag;
    }

    /** Made once and handed to children: 1.20.1's RegistryOps.create builds a new registry lookup cache on every call. */
    private DynamicOps<Tag> ops() {
        if (ops == null) {
            ops = lookup == null ? NbtOps.INSTANCE : RegistryOps.create(NbtOps.INSTANCE, lookup);
        }
        return ops;
    }

    public <T> void store(String name, Codec<T> codec, T value) {
        codec.encodeStart(ops(), value).result().ifPresent(encoded -> tag.put(name, encoded));
    }

    public <T> void storeNullable(String name, Codec<T> codec, @Nullable T value) {
        if (value != null) {
            store(name, codec, value);
        }
    }

    public <T> void store(MapCodec<T> codec, T value) {
        codec.encoder().encodeStart(ops(), value).result().ifPresent(encoded -> {
            if (encoded instanceof CompoundTag fields) {
                tag.merge(fields);
            }
        });
    }

    /** Copies every entry of a tag in (NeoForge's ValueOutputExtension.store). */
    public void store(CompoundTag other) {
        tag.merge(other);
    }

    public void putBoolean(String name, boolean value) {
        tag.putBoolean(name, value);
    }

    public void putByte(String name, byte value) {
        tag.putByte(name, value);
    }

    public void putShort(String name, short value) {
        tag.putShort(name, value);
    }

    public void putInt(String name, int value) {
        tag.putInt(name, value);
    }

    public void putLong(String name, long value) {
        tag.putLong(name, value);
    }

    public void putFloat(String name, float value) {
        tag.putFloat(name, value);
    }

    public void putDouble(String name, double value) {
        tag.putDouble(name, value);
    }

    public void putString(String name, String value) {
        tag.putString(name, value);
    }

    public void putIntArray(String name, int[] value) {
        tag.putIntArray(name, value);
    }

    public ValueOutput child(String name) {
        CompoundTag child = new CompoundTag();
        tag.put(name, child);
        ValueOutput output = new ValueOutput(child, lookup);
        output.ops = ops();
        return output;
    }

    public ValueOutputList childrenList(String name) {
        ListTag list = new ListTag();
        tag.put(name, list);
        return new ValueOutputList(list, lookup, ops());
    }

    public <T> TypedOutputList<T> list(String name, Codec<T> codec) {
        ListTag list = new ListTag();
        tag.put(name, list);
        return new TypedOutputList<>(list, codec, ops());
    }

    public void discard(String name) {
        tag.remove(name);
    }

    public boolean isEmpty() {
        return tag.isEmpty();
    }

    public static final class TypedOutputList<T> {
        private final ListTag list;
        private final Codec<T> codec;
        private final DynamicOps<Tag> ops;

        TypedOutputList(ListTag list, Codec<T> codec, DynamicOps<Tag> ops) {
            this.list = list;
            this.codec = codec;
            this.ops = ops;
        }

        public void add(T value) {
            codec.encodeStart(ops, value).result().ifPresent(list::add);
        }

        public boolean isEmpty() {
            return list.isEmpty();
        }
    }

    public static final class ValueOutputList {
        private final ListTag list;
        private final HolderLookup.@Nullable Provider lookup;
        private final DynamicOps<Tag> ops;

        ValueOutputList(ListTag list, HolderLookup.@Nullable Provider lookup, DynamicOps<Tag> ops) {
            this.list = list;
            this.lookup = lookup;
            this.ops = ops;
        }

        public ValueOutput addChild() {
            CompoundTag child = new CompoundTag();
            list.add(child);
            ValueOutput output = new ValueOutput(child, lookup);
            output.ops = ops;
            return output;
        }

        public void discardLast() {
            list.remove(list.size() - 1);
        }

        public boolean isEmpty() {
            return list.isEmpty();
        }
    }
}
