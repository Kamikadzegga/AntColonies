package com.antcolonies.colony.resource;

import com.antcolonies.AntColonies;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Simulated hunts: one roll of a mob's own loot table, for a stand-in kept off-world and never spawned. No player
 * killed it, so player-only drops don't come.
 */
public final class MobLoot {
    private static final Map<ServerLevel, Map<EntityType<?>, Optional<LivingEntity>>> STAND_INS = new ConcurrentHashMap<>();
    /** Magma cube sizes a spawn picks from, one each: 1, 2 and 4 (bigger ones drop magma cream). */
    private static final int CUBE_SIZES = 3;

    /**
     * What a spawn gives a mob that its loot depends on, given to the stand-in before each roll (finalizeSpawn would
     * also spawn riders and reinforcements). Slimes stay small: only small slimes drop slime balls.
     */
    private static final List<SpawnLook<?>> SPAWN_LOOKS = List.of(
            new SpawnLook<>(MagmaCube.class, (cube, level, pos) -> cube.setSize(1 << level.getRandom().nextInt(CUBE_SIZES), false)),
            new SpawnLook<>(Sheep.class, (sheep, level, pos) -> sheep.setColor(Sheep.getRandomSheepColor(level, pos))));

    private record SpawnLook<T>(Class<T> type, Setter<T> setter) {
        void apply(LivingEntity mob, ServerLevel level, BlockPos pos) {
            if (type.isInstance(mob)) {
                setter.set(type.cast(mob), level, pos);
            }
        }
    }

    @FunctionalInterface
    private interface Setter<T> {
        void set(T mob, ServerLevel level, BlockPos pos);
    }

    /** One hunt's catch of this mob: its loot, or nothing for a mob that can't be made or rolled off-world. */
    public static List<ItemStack> roll(ServerLevel level, EntityType<?> type, BlockPos pos) {
        Map<EntityType<?>, Optional<LivingEntity>> standIns = STAND_INS.computeIfAbsent(level, l -> new HashMap<>());
        Optional<LivingEntity> standIn = standIns.computeIfAbsent(type, t -> create(level, t));
        if (standIn.isEmpty()) {
            return List.of();
        }
        try {
            return drops(level, standIn.get(), pos);
        } catch (RuntimeException e) {
            // A loot table that can't be rolled without a real kill gives no loot from now on, rather than crash the server.
            AntColonies.LOGGER.warn("No hunting loot from {}: its loot table could not be rolled for a hunt", EntityType.getKey(type), e);
            standIns.put(type, Optional.empty());
            return List.of();
        }
    }

    /** One roll of the stand-in's loot table at the hunting ground. */
    private static List<ItemStack> drops(ServerLevel level, LivingEntity mob, BlockPos pos) {
        Optional<ResourceKey<LootTable>> key = mob.getLootTable();
        if (key.isEmpty()) {
            return List.of();
        }
        mob.setPos(Vec3.atCenterOf(pos));
        for (SpawnLook<?> look : SPAWN_LOOKS) {
            look.apply(mob, level, pos);
        }
        LootTable table = level.getServer().reloadableRegistries().getLootTable(key.get());
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, mob)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                .create(LootContextParamSets.ENTITY);
        List<ItemStack> drops = new ArrayList<>();
        table.getRandomItems(params, drops::add);
        drops.removeIf(ItemStack::isEmpty);
        return drops;
    }

    private static Optional<LivingEntity> create(ServerLevel level, EntityType<?> type) {
        try {
            // Never spawned, so the checks on what may spawn are skipped: in Peaceful a hostile mob would not be made.
            Entity entity = type.create(level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true));
            return entity instanceof LivingEntity living ? Optional.of(living) : Optional.empty();
        } catch (RuntimeException e) {
            // Hunt targets come from datapacks and may be any mod's mob: one that can't be made off-world gives no loot.
            AntColonies.LOGGER.warn("No hunting loot from {}: its stand-in could not be created", EntityType.getKey(type), e);
            return Optional.empty();
        }
    }

    /** Forgets a level's stand-ins when it unloads: they hold the level, so the map would keep it alive. */
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            STAND_INS.remove(level);
        }
    }

    private MobLoot() {}
}
