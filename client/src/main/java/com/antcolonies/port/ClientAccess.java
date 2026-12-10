package com.antcolonies.port;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Client-only lookups for the shims in common code; only called on a client. */
public final class ClientAccess {
    public static Player player() {
        return Minecraft.getInstance().player;
    }

    public static RegistryAccess registryAccess() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() != null) {
            return minecraft.getConnection().registryAccess();
        }
        // A payload decoded on the network thread before the login packet is handled: the built-in registries are enough.
        return RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
    }

    public static @Nullable RegistryAccess registryAccessOrNull() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getConnection() == null ? null : minecraft.getConnection().registryAccess();
    }

    private ClientAccess() {}
}
