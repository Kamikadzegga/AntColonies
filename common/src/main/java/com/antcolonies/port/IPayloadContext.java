package com.antcolonies.port;

import java.util.concurrent.CompletableFuture;

import net.minecraft.world.entity.player.Player;

/** 1.20.1 stand-in for NeoForge's IPayloadContext: who sent a payload, and the main thread to work on. */
public interface IPayloadContext {
    /** The sender on the server; the local player on a client. */
    Player player();

    CompletableFuture<Void> enqueueWork(Runnable task);
}
