package com.antcolonies.port;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;

/** 1.20.1 stand-in for the newer game's CustomData: an immutable CompoundTag value. */
public final class CustomData {
    public static final CustomData EMPTY = new CustomData(new CompoundTag());
    public static final Codec<CustomData> CODEC = CompoundTag.CODEC.xmap(CustomData::of, CustomData::copyTag);
    public static final StreamCodec<ByteBuf, CustomData> STREAM_CODEC = ByteBufCodecs.COMPOUND_TAG.map(CustomData::of, CustomData::copyTag);

    private final CompoundTag tag;

    private CustomData(CompoundTag tag) {
        this.tag = tag;
    }

    public static CustomData of(CompoundTag tag) {
        return new CustomData(tag.copy());
    }

    public CompoundTag copyTag() {
        return tag.copy();
    }

    public boolean isEmpty() {
        return tag.isEmpty();
    }

    public boolean contains(String key) {
        return tag.contains(key);
    }

    @Override
    public boolean equals(Object other) {
        return other == this || other instanceof CustomData data && tag.equals(data.tag);
    }

    @Override
    public int hashCode() {
        return tag.hashCode();
    }

    @Override
    public String toString() {
        return tag.toString();
    }
}
