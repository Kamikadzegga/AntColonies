package com.antcolonies.port;

import java.util.function.UnaryOperator;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import org.jspecify.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

/** The newer game's {@code stack.get(type)} family, as static calls ({@code ItemData.get(stack, type)}). */
public final class ItemData {
    /** The newer game's ItemStack.OPTIONAL_CODEC: an empty stack is {} (1.20.1's codec writes 31 bytes of air); old air entries still read. */
    public static final Codec<ItemStack> OPTIONAL_CODEC = Codec.of(new Encoder<ItemStack>() {
        @Override
        public <T> DataResult<T> encode(ItemStack stack, DynamicOps<T> ops, T prefix) {
            return stack.isEmpty() ? DataResult.success(ops.emptyMap()) : ItemStack.CODEC.encode(stack, ops, prefix);
        }
    }, new Decoder<ItemStack>() {
        @Override
        public <T> DataResult<Pair<ItemStack, T>> decode(DynamicOps<T> ops, T input) {
            boolean empty = ops.getMap(input).result().map(map -> map.entries().findAny().isEmpty()).orElse(false);
            return empty ? DataResult.success(Pair.of(ItemStack.EMPTY, ops.empty())) : ItemStack.CODEC.decode(ops, input);
        }
    });

    public static <T> @Nullable T get(ItemStack stack, DataComponentType<T> type) {
        return stack.isEmpty() ? null : type.get(stack);
    }

    public static <T> T getOrDefault(ItemStack stack, DataComponentType<T> type, T fallback) {
        T value = get(stack, type);
        return value == null ? fallback : value;
    }

    public static boolean has(ItemStack stack, DataComponentType<?> type) {
        return get(stack, type) != null;
    }

    /** Sets the value and returns the old one, as the newer game does. */
    public static <T> @Nullable T set(ItemStack stack, DataComponentType<T> type, @Nullable T value) {
        T old = get(stack, type);
        type.set(stack, value);
        return old;
    }

    public static <T> @Nullable T remove(ItemStack stack, DataComponentType<T> type) {
        return set(stack, type, null);
    }

    public static <T> @Nullable T update(ItemStack stack, DataComponentType<T> type, T fallback, UnaryOperator<T> change) {
        return set(stack, type, change.apply(getOrDefault(stack, type, fallback)));
    }

    private ItemData() {}
}
