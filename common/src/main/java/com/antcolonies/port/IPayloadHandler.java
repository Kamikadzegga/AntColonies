package com.antcolonies.port;

/** Handles one received payload, on the main thread. */
@FunctionalInterface
public interface IPayloadHandler<T extends CustomPacketPayload> {
    void handle(T payload, IPayloadContext context);
}
