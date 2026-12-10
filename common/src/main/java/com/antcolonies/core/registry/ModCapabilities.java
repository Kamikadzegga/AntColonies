package com.antcolonies.core.registry;

import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/**
 * Item, energy and fluid access for hoppers, pipes and other mods; the block entities' {@code WorldlyContainer} rules pick
 * the slots. On 1.20.1 each block entity hands these out from its own getCapability.
 */
public final class ModCapabilities {
    /** The face asked for when a mod gives none: every block here has the same rules on all its faces. */
    private static final Direction ANY_FACE = Direction.UP;

    /** A block's items through one face; with no face (a mod that gives none) the same rules, not every slot unguarded. */
    public static IItemHandler items(WorldlyContainer container, @Nullable Direction side) {
        return new SidedInvWrapper(container, side == null ? ANY_FACE : side);
    }

    private ModCapabilities() {}
}
