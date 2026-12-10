package com.antcolonies.companion;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.antcolonies.AntColonies;
import com.antcolonies.companion.goal.CompanionTravel;
import com.antcolonies.companion.menu.RosterPayload;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import com.antcolonies.port.PacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * Every Guard Ant that is out in the world, with its owner and where it was last seen, saved with the world: an owner can
 * list theirs and call one from wherever it is. An ant in a tube is not on it.
 */
public final class CompanionRoster extends SavedData {
    /** How long a called ant has to turn up (to load, or for ground beside its owner) before the call is given up, in ticks. */
    private static final int CALL_TICKS = 300;
    /** Chunks around a called ant that are loaded: enough for the one in the middle to tick. */
    private static final int CALL_CHUNKS = 2;

    /** One ant: who it is and where it was last seen. */
    public record Entry(UUID id, UUID owner, String name, ResourceLocation species, int level, ResourceKey<Level> dimension, BlockPos pos) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
                UUIDUtil.CODEC.fieldOf("owner").forGetter(Entry::owner),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Entry::name),
                ResourceLocation.CODEC.fieldOf("species").forGetter(Entry::species),
                Codec.INT.optionalFieldOf("level", 1).forGetter(Entry::level),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Entry::dimension),
                BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos)
        ).apply(i, Entry::new));
    }

    public static final Codec<CompanionRoster> CODEC = Entry.CODEC.listOf().fieldOf("companions").codec()
            .xmap(CompanionRoster::new, roster -> List.copyOf(roster.entries.values()));
    /** The file name under data/: 1.20.1 names saved data by a plain name. */
    private static final String NAME = AntColonies.MODID + "_companions";

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    /** A call on its way: who made it, until when (overworld game time), and whether a pheromone was paid for it. */
    private record Call(UUID caller, long until, boolean paid) {}

    /** Ants that were called and have not come yet (not loaded, or no ground beside their owner). Not saved. */
    private final Map<UUID, Call> called = new HashMap<>();

    public CompanionRoster() {
    }

    private CompanionRoster(List<Entry> saved) {
        saved.forEach(entry -> entries.put(entry.id(), entry));
    }

    public static CompanionRoster of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CompanionRoster::load, CompanionRoster::new, NAME);
    }

    private static CompanionRoster load(CompoundTag tag) {
        return CODEC.parse(NbtOps.INSTANCE, tag).result().orElseGet(CompanionRoster::new);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CODEC.encodeStart(NbtOps.INSTANCE, this).result().ifPresent(saved -> tag.merge((CompoundTag) saved));
        return tag;
    }

    // --- Keeping it ---

    /** Writes down a companion as it is now. */
    public void note(Mob mob, CompanionData data) {
        if (data.owner().isEmpty()) {
            return;
        }
        Entry entry = new Entry(data.id(), data.owner().get().id(), mob.hasCustomName() ? mob.getCustomName().getString() : "", data.species(),
                data.level(), mob.level().dimension(), mob.blockPosition());
        if (!entry.equals(entries.put(entry.id(), entry))) {
            setDirty();
        }
    }

    /** An ant that died or went into a tube. A call it had keeps going until its caller is given the pheromone back. */
    public void forget(UUID id) {
        if (entries.remove(id) != null) {
            setDirty();
        }
    }

    public int count(UUID owner) {
        return (int) entries.values().stream().filter(entry -> entry.owner().equals(owner)).count();
    }

    /** Where this ant was last seen out in the world, or null: it is not on the roster (new, or back from a tube or a capture). */
    public @Nullable Entry entry(UUID id) {
        return entries.get(id);
    }

    // --- Showing it ---

    /** Sends a player their roster, the loaded ants as they are this moment. */
    public void show(ServerPlayer player) {
        CompanionIndex.of(player.getUUID()).forEach(mob -> note(mob, Companions.get(mob)));
        List<RosterPayload.Row> rows = entries.values().stream().filter(entry -> entry.owner().equals(player.getUUID()))
                .map(entry -> new RosterPayload.Row(entry.id(), entry.name(), entry.species(), entry.level(), entry.dimension().location(), entry.pos(),
                        called.containsKey(entry.id()))).toList();
        PacketDistributor.sendToPlayer(player, new RosterPayload(rows, AntConfig.get(AntConfig.COMPANION_MAX)));
    }

    // --- Calling ---

    /**
     * Brings one of a player's ants to them from wherever it is, for a Rally Pheromone; it waits for ground beside them if need be.
     * Says whether the roster changed (the ant came, is on its way, or is gone), so it is worth sending again.
     */
    public boolean call(ServerPlayer player, UUID id) {
        Entry entry = entries.get(id);
        if (entry == null || !entry.owner().equals(player.getUUID()) || called.containsKey(id) || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        Mob mob = CompanionIndex.byId(id);
        if (mob != null && !mob.isAlive()) {
            // A dying ant comes to nobody, and costs nothing.
            return false;
        }
        ServerLevel level = mob != null && mob.level() instanceof ServerLevel own ? own : player.level().getServer().getLevel(entry.dimension());
        if (level == null) {
            // Its dimension is no more.
            forget(id);
            return true;
        }
        boolean paid = !player.getAbilities().instabuild;
        if (paid && !takePheromone(player)) {
            player.displayClientMessage(Component.translatable("message.antcolonies.companion.call.pheromone").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (mob != null && arrive(mob, player)) {
            return true;
        }
        // Its chunks are held for a while: it loads (or waits for ground beside its owner), and is brought once it can be.
        hold(level, mob != null ? mob.blockPosition() : entry.pos());
        called.put(id, new Call(player.getUUID(), now(level.getServer()) + CALL_TICKS, paid));
        if (mob != null) {
            player.displayClientMessage(Component.translatable("message.antcolonies.companion.call.waiting", mob.getDisplayName()), true);
        }
        return true;
    }

    private static boolean takePheromone(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(ModItems.RALLY_PHEROMONE.get())) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** Puts a called ant down beside its owner and has it follow; false, and nothing changes, while there is no ground there. */
    private static boolean arrive(Mob mob, ServerPlayer player) {
        BlockPos spot = CompanionTravel.beside(mob, player, 0);
        if (spot == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        Companions.command(mob, Companions.get(mob), CompanionCommand.FOLLOW);
        CompanionTravel.put(mob, level, spot);
        player.displayClientMessage(Component.translatable("message.antcolonies.companion.call.came", mob.getDisplayName())
                .withStyle(ChatFormatting.GREEN), true);
        return true;
    }

    /** Brings a player's called ants that can come now. A call given up gives its pheromone back; an ant that never turned up is gone. */
    void answerCalls(ServerPlayer player) {
        if (called.isEmpty()) {
            return;
        }
        long now = now(player.level().getServer());
        for (Map.Entry<UUID, Call> pending : List.copyOf(called.entrySet())) {
            UUID id = pending.getKey();
            Call call = pending.getValue();
            if (!call.caller().equals(player.getUUID())) {
                continue;
            }
            Mob mob = CompanionIndex.byId(id);
            boolean there = mob != null && mob.isAlive();
            if (!entries.containsKey(id)) {
                // It died or went into a tube on its way.
                end(id, call, player);
            } else if (there && arrive(mob, player)) {
                called.remove(id);
            } else if (call.until() < now) {
                end(id, call, player);
                if (there) {
                    player.displayClientMessage(Component.translatable("message.antcolonies.companion.call.no_room", mob.getDisplayName())
                            .withStyle(ChatFormatting.RED), true);
                } else {
                    forget(id);
                    player.displayClientMessage(Component.translatable("message.antcolonies.companion.call.lost").withStyle(ChatFormatting.RED), true);
                }
            } else if (there && mob.level() instanceof ServerLevel level) {
                hold(level, mob.blockPosition());
            }
        }
    }

    /** A player who left is not waiting for anyone: their calls end, and each one's pheromone comes back. */
    void dropCalls(ServerPlayer player) {
        for (Map.Entry<UUID, Call> pending : List.copyOf(called.entrySet())) {
            if (pending.getValue().caller().equals(player.getUUID())) {
                end(pending.getKey(), pending.getValue(), player);
            }
        }
    }

    private void end(UUID id, Call call, ServerPlayer player) {
        called.remove(id);
        if (call.paid()) {
            Companions.give(player, new ItemStack(ModItems.RALLY_PHEROMONE.get()));
        }
    }

    private static void hold(ServerLevel level, BlockPos at) {
        level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(at), CALL_CHUNKS, at);
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }
}
