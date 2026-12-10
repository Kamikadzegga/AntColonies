package com.antcolonies.port;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/** 1.20.1 stand-in for the newer game's ByteBufCodecs, plus the vanilla STREAM_CODEC fields 1.20.1 lacks. */
public final class ByteBufCodecs {
    public static final StreamCodec<ByteBuf, Boolean> BOOL = StreamCodec.of(ByteBuf::writeBoolean, ByteBuf::readBoolean);
    public static final StreamCodec<ByteBuf, Byte> BYTE = StreamCodec.of((buf, v) -> buf.writeByte(v), ByteBuf::readByte);
    public static final StreamCodec<ByteBuf, Short> SHORT = StreamCodec.of((buf, v) -> buf.writeShort(v), ByteBuf::readShort);
    public static final StreamCodec<ByteBuf, Integer> INT = StreamCodec.of(ByteBuf::writeInt, ByteBuf::readInt);
    public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of((buf, v) -> wrap(buf).writeVarInt(v), buf -> wrap(buf).readVarInt());
    public static final StreamCodec<ByteBuf, Long> LONG = StreamCodec.of(ByteBuf::writeLong, ByteBuf::readLong);
    public static final StreamCodec<ByteBuf, Long> VAR_LONG = StreamCodec.of((buf, v) -> wrap(buf).writeVarLong(v), buf -> wrap(buf).readVarLong());
    public static final StreamCodec<ByteBuf, Float> FLOAT = StreamCodec.of(ByteBuf::writeFloat, ByteBuf::readFloat);
    public static final StreamCodec<ByteBuf, Double> DOUBLE = StreamCodec.of(ByteBuf::writeDouble, ByteBuf::readDouble);
    public static final StreamCodec<ByteBuf, byte[]> BYTE_ARRAY = StreamCodec.of((buf, v) -> wrap(buf).writeByteArray(v), buf -> wrap(buf).readByteArray());
    public static final StreamCodec<ByteBuf, String> STRING_UTF8 = stringUtf8(32767);
    public static final StreamCodec<ByteBuf, CompoundTag> COMPOUND_TAG = StreamCodec.of((buf, v) -> wrap(buf).writeNbt(v), buf -> {
        CompoundTag tag = wrap(buf).readNbt();
        return tag == null ? new CompoundTag() : tag;
    });
    public static final StreamCodec<ByteBuf, CompoundTag> TRUSTED_COMPOUND_TAG = COMPOUND_TAG;

    // --- Vanilla STREAM_CODEC fields of the newer game ---

    public static final StreamCodec<ByteBuf, BlockPos> BLOCK_POS = StreamCodec.of((buf, v) -> wrap(buf).writeBlockPos(v), buf -> wrap(buf).readBlockPos());
    public static final StreamCodec<ByteBuf, ResourceLocation> IDENTIFIER =
            StreamCodec.of((buf, v) -> wrap(buf).writeResourceLocation(v), buf -> wrap(buf).readResourceLocation());
    public static final StreamCodec<ByteBuf, UUID> UUID = StreamCodec.of((buf, v) -> wrap(buf).writeUUID(v), buf -> wrap(buf).readUUID());
    public static final StreamCodec<ByteBuf, Component> COMPONENT = StreamCodec.of((buf, v) -> wrap(buf).writeComponent(v), buf -> wrap(buf).readComponent());
    public static final StreamCodec<ByteBuf, ItemStack> ITEM_STACK = StreamCodec.of((buf, v) -> wrap(buf).writeItem(v), buf -> wrap(buf).readItem());
    public static final StreamCodec<ByteBuf, DyeColor> DYE_COLOR = idMapper(DyeColor::byId, DyeColor::getId);

    public static StreamCodec<ByteBuf, String> stringUtf8(int maxLength) {
        return StreamCodec.of((buf, v) -> wrap(buf).writeUtf(v, maxLength), buf -> wrap(buf).readUtf(maxLength));
    }

    public static <T> StreamCodec<ByteBuf, T> idMapper(IntFunction<T> byId, ToIntFunction<T> toId) {
        return StreamCodec.of((buf, v) -> wrap(buf).writeVarInt(toId.applyAsInt(v)), buf -> byId.apply(wrap(buf).readVarInt()));
    }

    public static <B extends ByteBuf, V> StreamCodec<B, Optional<V>> optional(StreamCodec<? super B, V> codec) {
        return StreamCodec.of((buf, v) -> {
            buf.writeBoolean(v.isPresent());
            v.ifPresent(value -> codec.encode(buf, value));
        }, buf -> buf.readBoolean() ? Optional.of(codec.decode(buf)) : Optional.empty());
    }

    public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec<B, C> collection(IntFunction<C> factory,
                                                                                             StreamCodec<? super B, V> codec, int max) {
        return StreamCodec.of((buf, values) -> {
            if (values.size() > max) {
                throw new EncoderException(values.size() + " elements is more than the limit of " + max);
            }
            wrap(buf).writeVarInt(values.size());
            for (V value : values) {
                codec.encode(buf, value);
            }
        }, buf -> {
            int size = wrap(buf).readVarInt();
            if (size > max) {
                throw new DecoderException(size + " elements is more than the limit of " + max);
            }
            C values = factory.apply(Math.min(size, 65536));
            for (int i = 0; i < size; i++) {
                values.add(codec.decode(buf));
            }
            return values;
        });
    }

    public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec<B, C> collection(IntFunction<C> factory,
                                                                                             StreamCodec<? super B, V> codec) {
        return collection(factory, codec, Integer.MAX_VALUE);
    }

    public static <B extends ByteBuf, V> StreamCodec.CodecOperation<B, V, List<V>> list() {
        return codec -> collection(ArrayList::new, codec);
    }

    public static <B extends ByteBuf, V> StreamCodec.CodecOperation<B, V, List<V>> list(int max) {
        return codec -> collection(ArrayList::new, codec, max);
    }

    public static <B extends ByteBuf, K, V, M extends Map<K, V>> StreamCodec<B, M> map(IntFunction<? extends M> factory,
                                                                                     StreamCodec<? super B, K> keys,
                                                                                     StreamCodec<? super B, V> values, int max) {
        return StreamCodec.of((buf, map) -> {
            wrap(buf).writeVarInt(map.size());
            map.forEach((k, v) -> {
                keys.encode(buf, k);
                values.encode(buf, v);
            });
        }, buf -> {
            int size = wrap(buf).readVarInt();
            if (size > max) {
                throw new DecoderException(size + " elements is more than the limit of " + max);
            }
            M map = factory.apply(Math.min(size, 65536));
            for (int i = 0; i < size; i++) {
                K k = keys.decode(buf);
                map.put(k, values.decode(buf));
            }
            return map;
        });
    }

    public static <B extends ByteBuf, K, V, M extends Map<K, V>> StreamCodec<B, M> map(IntFunction<? extends M> factory,
                                                                                     StreamCodec<? super B, K> keys,
                                                                                     StreamCodec<? super B, V> values) {
        return map(factory, keys, values, Integer.MAX_VALUE);
    }

    /** A value sent as NBT through its codec, with no registry access. */
    public static <T> StreamCodec<ByteBuf, T> fromCodec(Codec<T> codec) {
        return StreamCodec.of((buf, v) -> wrap(buf).writeNbt(asCompound(codec.encodeStart(NbtOps.INSTANCE, v).getOrThrow(false, error -> {}))),
                buf -> codec.parse(NbtOps.INSTANCE, unwrap(wrap(buf).readNbt())).getOrThrow(false, error -> {}));
    }

    public static <T> StreamCodec<ByteBuf, T> fromCodecTrusted(Codec<T> codec) {
        return fromCodec(codec);
    }

    /** A value sent as NBT through its codec, with the buffer's registries (for holders of datapack registries). */
    public static <T> StreamCodec<RegistryFriendlyByteBuf, T> fromCodecWithRegistries(Codec<T> codec) {
        return StreamCodec.of((buf, v) -> {
            RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, buf.registryAccess());
            buf.writeNbt(asCompound(codec.encodeStart(ops, v).getOrThrow(false, error -> {})));
        }, buf -> {
            RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, buf.registryAccess());
            return codec.parse(ops, unwrap(buf.readNbt())).getOrThrow(false, error -> {});
        });
    }

    /** 1.20.1's FriendlyByteBuf only writes compounds: other tags travel inside one. */
    private static CompoundTag asCompound(Tag tag) {
        CompoundTag holder = new CompoundTag();
        holder.put("v", tag);
        return holder;
    }

    private static Tag unwrap(CompoundTag holder) {
        Tag tag = holder == null ? null : holder.get("v");
        if (tag == null) {
            throw new DecoderException("Missing value");
        }
        return tag;
    }

    public static FriendlyByteBuf wrap(ByteBuf buf) {
        return buf instanceof FriendlyByteBuf friendly ? friendly : new FriendlyByteBuf(buf);
    }

    private ByteBufCodecs() {}
}
