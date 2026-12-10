package com.antcolonies.port;

import net.minecraft.resources.ResourceLocation;

/** 1.20.1 stand-in for the newer game's CustomPacketPayload: a packet with its own id, sent over {@link Network}. */
public interface CustomPacketPayload {
    Type<? extends CustomPacketPayload> type();

    record Type<T extends CustomPacketPayload>(ResourceLocation id) {}
}
