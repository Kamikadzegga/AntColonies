package com.antcolonies.port;

/** 1.20.1 stand-in for NeoForge's PayloadRegistrar: puts a payload on the mod's channel. */
public final class PayloadRegistrar {
    private final String version;

    PayloadRegistrar(String version) {
        this.version = version;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToClient(CustomPacketPayload.Type<T> type,
                                                                       StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                       IPayloadHandler<T> handler) {
        Network.add(version, type, codec, handler, true);
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToServer(CustomPacketPayload.Type<T> type,
                                                                       StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                       IPayloadHandler<T> handler) {
        Network.add(version, type, codec, handler, false);
        return this;
    }
}
