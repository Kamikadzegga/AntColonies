package com.antcolonies.port;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import com.antcolonies.AntColonies;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jspecify.annotations.Nullable;

/** The mod's one Forge channel: every payload travels in an {@link Envelope} that names its type. */
public final class Network {
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(AntColonies.id("main"),
            () -> AntColonies.NETWORK_VERSION, AntColonies.NETWORK_VERSION::equals, AntColonies.NETWORK_VERSION::equals);
    private static final Map<ResourceLocation, Entry<?>> ENTRIES = new HashMap<>();

    /** A payload on its way: its id, then its own codec's bytes. */
    public record Envelope(CustomPacketPayload payload) {}

    private record Entry<T extends CustomPacketPayload>(StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler,
                                                         boolean toClient) {}

    /** Puts the envelope on the channel; the payloads add themselves through a {@link RegisterPayloadHandlersEvent}. */
    public static void register() {
        CHANNEL.messageBuilder(Envelope.class, 0)
                .encoder(Network::encode)
                .decoder(Network::decode)
                .consumerMainThread(Network::handle)
                .add();
    }

    static <T extends CustomPacketPayload> void add(String version, CustomPacketPayload.Type<T> type,
                                                   StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler, boolean toClient) {
        if (!AntColonies.NETWORK_VERSION.equals(version)) {
            throw new IllegalStateException("Payload " + type.id() + " registered with version " + version);
        }
        if (ENTRIES.put(type.id(), new Entry<>(codec, handler, toClient)) != null) {
            throw new IllegalStateException("Payload " + type.id() + " registered twice");
        }
    }

    @SuppressWarnings("unchecked")
    private static void encode(Envelope envelope, FriendlyByteBuf buf) {
        ResourceLocation id = envelope.payload().type().id();
        Entry<CustomPacketPayload> entry = (Entry<CustomPacketPayload>) ENTRIES.get(id);
        if (entry == null) {
            throw new IllegalStateException("Unregistered payload " + id);
        }
        buf.writeResourceLocation(id);
        entry.codec().encode(new RegistryFriendlyByteBuf(buf, registryAccess()), envelope.payload());
    }

    private static Envelope decode(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        Entry<?> entry = ENTRIES.get(id);
        if (entry == null) {
            throw new DecoderException("Unknown payload " + id);
        }
        return new Envelope(entry.codec().decode(new RegistryFriendlyByteBuf(buf, registryAccess())));
    }

    @SuppressWarnings("unchecked")
    private static void handle(Envelope envelope, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        Entry<CustomPacketPayload> entry = (Entry<CustomPacketPayload>) ENTRIES.get(envelope.payload().type().id());
        // A payload only counts on the side it is meant for.
        if (entry.toClient() != context.getDirection().getReceptionSide().isClient()) {
            return;
        }
        entry.handler().handle(envelope.payload(), new IPayloadContext() {
            @Override
            public Player player() {
                return entry.toClient() ? ClientAccess.player() : context.getSender();
            }

            @Override
            public CompletableFuture<Void> enqueueWork(Runnable task) {
                return context.enqueueWork(task);
            }
        });
    }

    /** The registries of the side this runs on: the server's when there is one here, else the client's. */
    public static RegistryAccess registryAccess() {
        if (ServerLifecycleHooks.getCurrentServer() != null) {
            return ServerLifecycleHooks.getCurrentServer().registryAccess();
        }
        if (FMLEnvironment.dist == Dist.CLIENT) {
            return ClientAccess.registryAccess();
        }
        throw new IllegalStateException("No registries on this side yet");
    }

    /** As {@link #registryAccess}, or null before there are any (plain NBT is used then). */
    public static @Nullable RegistryAccess registryAccessOrNull() {
        if (ServerLifecycleHooks.getCurrentServer() != null) {
            return ServerLifecycleHooks.getCurrentServer().registryAccess();
        }
        return FMLEnvironment.dist == Dist.CLIENT ? ClientAccess.registryAccessOrNull() : null;
    }

    private Network() {}
}
