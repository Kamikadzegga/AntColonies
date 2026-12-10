package com.antcolonies.port;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;

/** 1.20.1 stand-in for the newer game's ValueInput: typed, defaulted reads from a CompoundTag. */
public final class ValueInput {
    private final CompoundTag tag;
    private final HolderLookup.Provider lookup;
    private DynamicOps<Tag> ops;

    private ValueInput(CompoundTag tag, HolderLookup.Provider lookup) {
        this.tag = tag;
        this.lookup = lookup;
    }

    public static ValueInput of(CompoundTag tag, HolderLookup.Provider lookup) {
        return new ValueInput(tag, lookup);
    }

    /** With the registries of the side this runs on (see {@link Network#registryAccess}). */
    public static ValueInput of(CompoundTag tag) {
        return new ValueInput(tag, Network.registryAccessOrNull());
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

    public <T> Optional<T> read(String name, Codec<T> codec) {
        Tag value = tag.get(name);
        return value == null ? Optional.empty() : codec.parse(ops(), value).result();
    }

    public <T> Optional<T> read(MapCodec<T> codec) {
        return codec.decoder().parse(new Dynamic<>(ops(), tag)).result();
    }

    public Optional<ValueInput> child(String name) {
        return tag.contains(name, Tag.TAG_COMPOUND) ? Optional.of(childOrEmpty(name)) : Optional.empty();
    }

    public ValueInput childOrEmpty(String name) {
        ValueInput child = new ValueInput(tag.getCompound(name), lookup);
        child.ops = ops();
        return child;
    }

    public ValueInput rawChildOrEmpty(String name) {
        return childOrEmpty(name);
    }

    public Optional<ValueInputList> childrenList(String name) {
        if (!tag.contains(name, Tag.TAG_LIST)) {
            return Optional.empty();
        }
        return Optional.of(childrenListOrEmpty(name));
    }

    public ValueInputList childrenListOrEmpty(String name) {
        ListTag list = tag.getList(name, Tag.TAG_COMPOUND);
        List<ValueInput> children = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            ValueInput child = new ValueInput(list.getCompound(i), lookup);
            child.ops = ops();
            children.add(child);
        }
        return new ValueInputList(children);
    }

    public <T> Optional<TypedInputList<T>> list(String name, Codec<T> codec) {
        return tag.contains(name, Tag.TAG_LIST) ? Optional.of(listOrEmpty(name, codec)) : Optional.empty();
    }

    public <T> TypedInputList<T> listOrEmpty(String name, Codec<T> codec) {
        Tag value = tag.get(name);
        List<T> values = new ArrayList<>();
        if (value instanceof ListTag list) {
            DynamicOps<Tag> ops = ops();
            for (Tag element : list) {
                codec.parse(ops, element).result().ifPresent(values::add);
            }
        }
        return new TypedInputList<>(values);
    }

    public boolean getBooleanOr(String name, boolean defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsByte() != 0 : defaultValue;
    }

    public byte getByteOr(String name, byte defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsByte() : defaultValue;
    }

    public int getShortOr(String name, short defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsShort() : defaultValue;
    }

    public Optional<Integer> getInt(String name) {
        return tag.get(name) instanceof NumericTag number ? Optional.of(number.getAsInt()) : Optional.empty();
    }

    public int getIntOr(String name, int defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsInt() : defaultValue;
    }

    public long getLongOr(String name, long defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsLong() : defaultValue;
    }

    public Optional<Long> getLong(String name) {
        return tag.get(name) instanceof NumericTag number ? Optional.of(number.getAsLong()) : Optional.empty();
    }

    public float getFloatOr(String name, float defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsFloat() : defaultValue;
    }

    public double getDoubleOr(String name, double defaultValue) {
        return tag.get(name) instanceof NumericTag number ? number.getAsDouble() : defaultValue;
    }

    public Optional<String> getString(String name) {
        return tag.contains(name, Tag.TAG_STRING) ? Optional.of(tag.getString(name)) : Optional.empty();
    }

    public String getStringOr(String name, String defaultValue) {
        return tag.contains(name, Tag.TAG_STRING) ? tag.getString(name) : defaultValue;
    }

    public Optional<int[]> getIntArray(String name) {
        return tag.contains(name, Tag.TAG_INT_ARRAY) ? Optional.of(tag.getIntArray(name)) : Optional.empty();
    }

    public Set<String> keySet() {
        return tag.getAllKeys();
    }

    public HolderLookup.Provider lookup() {
        return lookup;
    }

    public static final class TypedInputList<T> implements Iterable<T> {
        private final List<T> values;

        TypedInputList(List<T> values) {
            this.values = values;
        }

        public boolean isEmpty() {
            return values.isEmpty();
        }

        public Stream<T> stream() {
            return values.stream();
        }

        @Override
        public Iterator<T> iterator() {
            return values.iterator();
        }
    }

    public static final class ValueInputList implements Iterable<ValueInput> {
        private final List<ValueInput> children;

        ValueInputList(List<ValueInput> children) {
            this.children = children;
        }

        public boolean isEmpty() {
            return children.isEmpty();
        }

        public Stream<ValueInput> stream() {
            return children.stream();
        }

        @Override
        public Iterator<ValueInput> iterator() {
            return children.iterator();
        }
    }
}
