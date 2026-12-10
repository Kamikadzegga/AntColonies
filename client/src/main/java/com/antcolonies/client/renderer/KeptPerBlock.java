package com.antcolonies.client.renderer;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * What a renderer keeps per block entity (render thread only): at most one value per loaded colony block entity, gone
 * with it (weak keys), and all of them dropped on logout and when the client's level unloads.
 */
public final class KeptPerBlock<V> {
    private static final List<WeakReference<KeptPerBlock<?>>> ALL = new ArrayList<>();
    private final Map<BlockEntity, V> kept = new WeakHashMap<>();
    /** Test switch, off in play ({@code -Dantcolonies.rebuildGeometry=true}): nothing is kept, every frame makes it all again. */
    public static final boolean REBUILD_EVERY_FRAME = Boolean.getBoolean("antcolonies.rebuildGeometry");

    public KeptPerBlock() {
        ALL.add(new WeakReference<>(this));
    }

    public V get(BlockEntity blockEntity, Supplier<V> make) {
        if (REBUILD_EVERY_FRAME) {
            return make.get();
        }
        V value = kept.get(blockEntity);
        if (value == null) {
            value = make.get();
            kept.put(blockEntity, value);
        }
        return value;
    }

    /** Block entities with a kept value (stale ones are counted out first). */
    public int size() {
        return kept.size();
    }

    public void clear() {
        kept.clear();
    }

    /** Drops what every renderer keeps: on logout and when the client's level unloads. */
    public static void clearAll() {
        ALL.removeIf(ref -> ref.get() == null);
        for (WeakReference<KeptPerBlock<?>> ref : ALL) {
            KeptPerBlock<?> kept = ref.get();
            if (kept != null) {
                kept.clear();
            }
        }
    }
}
