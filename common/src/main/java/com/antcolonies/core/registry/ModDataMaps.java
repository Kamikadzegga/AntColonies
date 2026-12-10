package com.antcolonies.core.registry;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.antcolonies.AntColonies;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.CustomPacketPayload;
import com.antcolonies.port.IPayloadContext;
import com.antcolonies.port.PacketDistributor;
import com.antcolonies.port.RegisterPayloadHandlersEvent;
import com.antcolonies.port.StreamCodec;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import org.jspecify.annotations.Nullable;

/**
 * {@code data/<namespace>/data_maps/item/ant_food.json}: what each item is worth as ant food, synced to clients. 1.20.1
 * has no data maps, so this reads NeoForge's file format itself ("values" by item or #tag, "replace", "remove").
 */
public final class ModDataMaps {
    /** An item's plain colony food, plus units of a special food ("mineral", "crystal", "nether"; "" for none). */
    public record AntFood(double food, String specialKind, double special) {
        public static final Codec<AntFood> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1e9).fieldOf("food").forGetter(AntFood::food),
                Codec.STRING.optionalFieldOf("special_kind", "").forGetter(AntFood::specialKind),
                Codec.doubleRange(0, 1e9).optionalFieldOf("special", 0.0).forGetter(AntFood::special)
        ).apply(i, AntFood::new));
        static final StreamCodec<ByteBuf, AntFood> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.DOUBLE, AntFood::food,
                ByteBufCodecs.STRING_UTF8, AntFood::specialKind,
                ByteBufCodecs.DOUBLE, AntFood::special,
                AntFood::new);
    }

    public static final ResourceLocation ANT_FOOD = AntColonies.id("ant_food");
    private static final String PATH = "data_maps/item/ant_food.json";

    /** The loaded entries in file order: an item id, or "#" and a tag id. */
    private static Map<String, AntFood> entries = new LinkedHashMap<>();
    /** The entries resolved to items; rebuilt when tags change. On a client: what the server sent. */
    private static @Nullable Map<Item, AntFood> resolved;

    public static @Nullable AntFood food(ItemStack stack) {
        return stack.isEmpty() ? null : food(stack.getItem());
    }

    public static @Nullable AntFood food(Item item) {
        Map<Item, AntFood> map = resolved;
        if (map == null) {
            map = resolve();
            resolved = map;
        }
        return map.get(item);
    }

    // --- Loading ---

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Map<String, AntFood>>() {
            @Override
            protected Map<String, AntFood> prepare(ResourceManager manager, ProfilerFiller profiler) {
                return load(manager);
            }

            @Override
            protected void apply(Map<String, AntFood> loaded, ResourceManager manager, ProfilerFiller profiler) {
                entries = loaded;
                resolved = null;
            }
        });
    }

    private static Map<String, AntFood> load(ResourceManager manager) {
        Map<String, AntFood> loaded = new LinkedHashMap<>();
        for (String namespace : manager.getNamespaces()) {
            for (Resource resource : manager.getResourceStack(new ResourceLocation(namespace, PATH))) {
                try (var reader = resource.openAsReader()) {
                    JsonObject json = GsonHelper.parse(reader);
                    if (GsonHelper.getAsBoolean(json, "replace", false)) {
                        loaded.clear();
                    }
                    for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "values", new JsonObject()).entrySet()) {
                        // An entry is the value itself or {"value": ..., "replace": ...}.
                        JsonElement value = entry.getValue().isJsonObject() && entry.getValue().getAsJsonObject().has("value")
                                ? entry.getValue().getAsJsonObject().get("value") : entry.getValue();
                        AntFood.CODEC.parse(JsonOps.INSTANCE, value).resultOrPartial(error ->
                                AntColonies.LOGGER.error("Bad ant food {} in {}: {}", entry.getKey(), resource.sourcePackId(), error))
                                .ifPresent(food -> loaded.put(entry.getKey(), food));
                    }
                    if (json.has("remove")) {
                        json.getAsJsonArray("remove").forEach(removed -> loaded.remove(removed.getAsString()));
                    }
                } catch (Exception e) {
                    AntColonies.LOGGER.error("Could not read {} from {}", PATH, resource.sourcePackId(), e);
                }
            }
        }
        return loaded;
    }

    private static Map<Item, AntFood> resolve() {
        Map<Item, AntFood> map = new HashMap<>();
        entries.forEach((key, food) -> {
            if (key.startsWith("#")) {
                TagKey<Item> tag = TagKey.create(Registries.ITEM, new ResourceLocation(key.substring(1)));
                BuiltInRegistries.ITEM.getTagOrEmpty(tag).forEach(holder -> map.put(holder.value(), food));
            } else {
                BuiltInRegistries.ITEM.getOptional(new ResourceLocation(key)).ifPresent(item -> map.put(item, food));
            }
        });
        return map;
    }

    // --- Sync ---

    private static final CustomPacketPayload.Type<SyncPayload> SYNC = new CustomPacketPayload.Type<>(AntColonies.id("ant_food"));

    /** Server to client: every item's ant food, resolved. */
    record SyncPayload(Map<ResourceLocation, AntFood> foods) implements CustomPacketPayload {
        static final StreamCodec<ByteBuf, SyncPayload> STREAM_CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, AntFood, Map<ResourceLocation, AntFood>>map(
                HashMap::new, ByteBufCodecs.IDENTIFIER, AntFood.STREAM_CODEC).map(SyncPayload::new, SyncPayload::foods);

        @Override
        public Type<SyncPayload> type() {
            return SYNC;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(AntColonies.NETWORK_VERSION).playToClient(SYNC, SyncPayload.STREAM_CODEC, ModDataMaps::receive);
    }

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        // Tags are loaded by now: resolve again for the new data.
        resolved = resolve();
        Map<ResourceLocation, AntFood> foods = new HashMap<>();
        resolved.forEach((item, food) -> foods.put(BuiltInRegistries.ITEM.getKey(item), food));
        SyncPayload payload = new SyncPayload(foods);
        if (event.getPlayer() != null) {
            PacketDistributor.sendToPlayer(event.getPlayer(), payload);
        } else {
            event.getPlayerList().getPlayers().forEach((ServerPlayer player) -> PacketDistributor.sendToPlayer(player, payload));
        }
    }

    private static void receive(SyncPayload payload, IPayloadContext context) {
        Map<Item, AntFood> map = new HashMap<>();
        payload.foods().forEach((id, food) -> BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> map.put(item, food)));
        resolved = map;
    }

    private ModDataMaps() {}
}
