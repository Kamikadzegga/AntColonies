package com.antcolonies.port;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** 1.20.1 stand-in for NeoForge's PacketDistributor: sends payloads from the server. */
public final class PacketDistributor {
    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        Network.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), new Network.Envelope(payload));
    }

    public static void sendToAllPlayers(CustomPacketPayload payload) {
        Network.CHANNEL.send(net.minecraftforge.network.PacketDistributor.ALL.noArg(), new Network.Envelope(payload));
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload payload) {
        Network.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> entity), new Network.Envelope(payload));
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload payload) {
        Network.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), new Network.Envelope(payload));
    }

    private PacketDistributor() {}
}
