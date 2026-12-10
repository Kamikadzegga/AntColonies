package com.antcolonies.content.blockentity;

import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jspecify.annotations.Nullable;

/** One capability of a block entity on 1.20.1: a LazyOptional per face (and one for no face), made when first asked for. */
public final class SidedCaps<T> {
    private final Function<@Nullable Direction, @Nullable T> factory;
    @SuppressWarnings("unchecked")
    private final LazyOptional<T>[] made = new LazyOptional[Direction.values().length + 1];

    public SidedCaps(Function<@Nullable Direction, @Nullable T> factory) {
        this.factory = factory;
    }

    public LazyOptional<T> get(@Nullable Direction side) {
        int index = side == null ? made.length - 1 : side.ordinal();
        if (made[index] == null || !made[index].isPresent()) {
            T value = factory.apply(side);
            if (value == null) {
                return LazyOptional.empty();
            }
            made[index] = LazyOptional.of(() -> value);
        }
        return made[index];
    }

    /** From the block entity's invalidateCaps: whoever holds one hears it is gone; the next ask makes new ones. */
    public void invalidate() {
        for (int i = 0; i < made.length; i++) {
            if (made[i] != null) {
                made[i].invalidate();
                made[i] = null;
            }
        }
    }

    /** BlockCapabilityCache of the newer game: a capability of each neighbour, asked again only once the last one is gone. */
    public static final class Neighbours<T> {
        private final Capability<T> capability;
        @SuppressWarnings("unchecked")
        private final LazyOptional<T>[] cached = new LazyOptional[Direction.values().length];

        public Neighbours(Capability<T> capability) {
            this.capability = capability;
        }

        /** The capability of the block on this side of {@code pos}, as it shows to {@code pos}; null if it has none. */
        public @Nullable T get(Level level, BlockPos pos, Direction side) {
            LazyOptional<T> known = cached[side.ordinal()];
            if (known == null || !known.isPresent()) {
                BlockEntity be = level.getBlockEntity(pos.relative(side));
                known = be == null ? LazyOptional.empty() : be.getCapability(capability, side.getOpposite());
                cached[side.ordinal()] = known;
            }
            return known.orElse(null);
        }
    }
}
