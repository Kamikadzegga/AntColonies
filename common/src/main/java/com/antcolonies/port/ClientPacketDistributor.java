package com.antcolonies.port;

/** 1.20.1 stand-in for NeoForge's ClientPacketDistributor: sends payloads from the client. */
public final class ClientPacketDistributor {
    public static void sendToServer(CustomPacketPayload payload) {
        Network.CHANNEL.sendToServer(new Network.Envelope(payload));
    }

    private ClientPacketDistributor() {}
}
