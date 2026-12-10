package com.antcolonies.port;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;

/** 1.20.1 stand-in for the newer game's RegistryFriendlyByteBuf: a buffer that knows the side's registries. */
public class RegistryFriendlyByteBuf extends FriendlyByteBuf {
    private final RegistryAccess registryAccess;

    /** The access is null while a recipe syncs before the client has a level. */
    public RegistryFriendlyByteBuf(ByteBuf source, @org.jspecify.annotations.Nullable RegistryAccess registryAccess) {
        super(source);
        this.registryAccess = registryAccess;
    }

    public RegistryAccess registryAccess() {
        return registryAccess;
    }
}
