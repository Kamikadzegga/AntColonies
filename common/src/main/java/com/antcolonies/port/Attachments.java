package com.antcolonies.port;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.antcolonies.AntColonies;

import io.netty.buffer.Unpooled;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * The newer game's entity data attachments on 1.20.1: one Forge capability per mob and player holds them, saved with
 * the entity, copied over a player's death when asked, and sent to watching clients when a type syncs.
 */
public final class Attachments {
    /** Where an entity's saved tag keeps them: ForgeCaps, then this id, then each type's id. */
    public static final ResourceLocation CAPABILITY_ID = AntColonies.id("attachments");
    private static final Capability<Holder> HOLDER = CapabilityManager.get(new CapabilityToken<>() {});
    private static final Map<ResourceLocation, AttachmentType<?>> TYPES = new HashMap<>();
    private static final CustomPacketPayload.Type<SyncPayload> SYNC = new CustomPacketPayload.Type<>(AntColonies.id("attachment"));

    public static <T> AttachmentType<T> add(AttachmentType<T> type) {
        TYPES.put(type.id(), type);
        return type;
    }

    // --- The newer game's entity.getData(type) family ---

    public static <T> T get(Entity entity, Supplier<AttachmentType<T>> type) {
        Holder holder = holder(entity);
        @SuppressWarnings("unchecked")
        T value = (T) holder.values.computeIfAbsent(type.get(), t -> t.defaultValue.get());
        return value;
    }

    public static <T> @Nullable T getExistingOrNull(Entity entity, Supplier<AttachmentType<T>> type) {
        Holder holder = holderOrNull(entity);
        @SuppressWarnings("unchecked")
        T value = holder == null ? null : (T) holder.values.get(type.get());
        return value;
    }

    public static boolean has(Entity entity, Supplier<? extends AttachmentType<?>> type) {
        Holder holder = holderOrNull(entity);
        return holder != null && holder.values.containsKey(type.get());
    }

    public static <T> void set(Entity entity, Supplier<AttachmentType<T>> type, T value) {
        holder(entity).values.put(type.get(), value);
        sync(entity, type.get());
    }

    public static void remove(Entity entity, Supplier<? extends AttachmentType<?>> type) {
        Holder holder = holderOrNull(entity);
        if (holder != null && holder.values.remove(type.get()) != null) {
            sync(entity, type.get());
        }
    }

    /** A type's saved data inside a saved entity tag, if it has some. */
    public static Optional<CompoundTag> saved(CompoundTag entityTag, ResourceLocation typeId) {
        CompoundTag all = entityTag.getCompound("ForgeCaps").getCompound(CAPABILITY_ID.toString());
        return all.contains(typeId.toString(), Tag.TAG_COMPOUND) ? Optional.of(all.getCompound(typeId.toString())) : Optional.empty();
    }

    // --- Wiring ---

    public static void register(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener((RegisterCapabilitiesEvent event) -> event.register(Holder.class));
        gameBus.addGenericListener(Entity.class, Attachments::attach);
        gameBus.addListener(Attachments::onClone);
        gameBus.addListener(Attachments::onStartTracking);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(AntColonies.NETWORK_VERSION).playToClient(SYNC, SyncPayload.STREAM_CODEC, Attachments::receive);
    }

    private static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Mob || event.getObject() instanceof Player) {
            event.addCapability(CAPABILITY_ID, new Holder());
        }
    }

    private static void onClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        original.reviveCaps();
        Holder from = holderOrNull(original);
        Holder to = holderOrNull(event.getEntity());
        if (from != null && to != null) {
            from.values.forEach((type, value) -> {
                if (!event.isWasDeath() || type.copyOnDeath) {
                    Tag saved = type.save(value);
                    Object copy = saved == null ? null : type.load(saved);
                    if (copy != null) {
                        to.values.put(type, copy);
                    }
                }
            });
        }
        original.invalidateCaps();
    }

    private static void onStartTracking(PlayerEvent.StartTracking event) {
        Holder holder = holderOrNull(event.getTarget());
        if (holder != null && event.getEntity() instanceof ServerPlayer player) {
            holder.values.keySet().stream().filter(type -> type.sync != null)
                    .forEach(type -> PacketDistributor.sendToPlayer(player, payload(event.getTarget(), type, holder)));
        }
    }

    private static void sync(Entity entity, AttachmentType<?> type) {
        if (type.sync != null && !entity.level().isClientSide()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload(entity, type, holder(entity)));
        }
    }

    @SuppressWarnings("unchecked")
    private static SyncPayload payload(Entity entity, AttachmentType<?> type, Holder holder) {
        Object value = holder.values.get(type);
        byte[] bytes = new byte[0];
        if (value != null) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), entity.level().registryAccess());
            ((StreamCodec<RegistryFriendlyByteBuf, Object>) type.sync).encode(buf, value);
            bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
        }
        return new SyncPayload(entity.getId(), type.id(), value != null, bytes);
    }

    private static void receive(SyncPayload payload, IPayloadContext context) {
        Player player = context.player();
        Entity entity = player == null ? null : player.level().getEntity(payload.entity());
        AttachmentType<?> type = TYPES.get(payload.typeId());
        Holder holder = entity == null || type == null || type.sync == null ? null : holderOrNull(entity);
        if (holder == null) {
            return;
        }
        if (!payload.present()) {
            holder.values.remove(type);
            return;
        }
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(payload.bytes()), entity.level().registryAccess());
        holder.values.put(type, type.sync.decode(buf));
    }

    private static Holder holder(Entity entity) {
        Holder holder = holderOrNull(entity);
        if (holder == null) {
            throw new IllegalStateException(entity + " can hold no attachments");
        }
        return holder;
    }

    private static @Nullable Holder holderOrNull(Entity entity) {
        return entity.getCapability(HOLDER).resolve().orElse(null);
    }

    /** One entity's attachments, saved by each type's codec under its id. */
    static final class Holder implements ICapabilitySerializable<CompoundTag> {
        final Map<AttachmentType<?>, Object> values = new HashMap<>();
        private final LazyOptional<Holder> self = LazyOptional.of(() -> this);

        @Override
        public <C> LazyOptional<C> getCapability(Capability<C> capability, @Nullable Direction side) {
            return HOLDER.orEmpty(capability, self);
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            values.forEach((type, value) -> {
                Tag saved = type.save(value);
                if (saved != null) {
                    tag.put(type.id().toString(), saved);
                }
            });
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            values.clear();
            for (String key : tag.getAllKeys()) {
                AttachmentType<?> type = TYPES.get(new ResourceLocation(key));
                Object value = type == null ? null : type.load(tag.get(key));
                if (value != null) {
                    values.put(type, value);
                }
            }
        }
    }

    record SyncPayload(int entity, ResourceLocation typeId, boolean present, byte[] bytes) implements CustomPacketPayload {
        static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SyncPayload::entity,
                ByteBufCodecs.IDENTIFIER, SyncPayload::typeId,
                ByteBufCodecs.BOOL, SyncPayload::present,
                ByteBufCodecs.BYTE_ARRAY, SyncPayload::bytes,
                SyncPayload::new);

        @Override
        public Type<SyncPayload> type() {
            return SYNC;
        }
    }

    private Attachments() {}
}
