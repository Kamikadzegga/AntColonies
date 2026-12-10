package com.antcolonies.content.worldgen;

import java.util.List;
import java.util.Locale;

import com.antcolonies.content.entity.WildAnt;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import org.jspecify.annotations.Nullable;

/** An anthill's alarm: all its ants turn on a player who robs its chests, enters its Queen's chamber or strikes one of them. */
public final class AnthillAlarm {
    /** How far from the Queen's spot an anthill's ants are looked for (the largest nests reach 28 blocks out, 46 down). */
    private static final double REACH = 64;
    /** How far from a chest the ants that own it are looked for. */
    private static final double CHEST_REACH = 40;

    /** What raised an alarm (it picks the message the player sees). */
    public enum Reason {
        CHEST, QUEEN, ATTACK;

        public String key() {
            return "message.antcolonies.anthill_alarm." + name().toLowerCase(Locale.ROOT);
        }
    }

    private AnthillAlarm() {}

    /** Players an anthill never turns on: creative, spectators, and machines acting as a player (their ants could never find them). */
    public static boolean exempt(Player player) {
        return player.isCreative() || player.isSpectator() || player instanceof FakePlayer;
    }

    /** Alarms every ant of the anthill at the player (and extends an alarm already on); returns how many were alarmed. */
    public static int raise(ServerLevel level, BlockPos anthill, Player player, Reason reason) {
        long until = level.getGameTime() + AntConfig.get(AntConfig.ANTHILL_ALARM_SECONDS) * 20L;
        List<WildAnt> ants = level.getEntitiesOfClass(WildAnt.class, new AABB(anthill).inflate(REACH), ant -> anthill.equals(ant.anthill()));
        boolean fresh = false;
        for (WildAnt ant : ants) {
            fresh |= !ant.alarmedAt(player);
            ant.alarm(player, until);
        }
        if (fresh) {
            player.displayClientMessage(Component.translatable(reason.key()), true);
            level.playSound(null, player.blockPosition(), ModSounds.SOLDIER_BITE.get(), SoundSource.HOSTILE, 1.0F, 0.6F);
        }
        return ants.size();
    }

    /** The anthill whose ants live nearest a spot (its Queen's spot), or null where none do. */
    public static @Nullable BlockPos anthillNear(ServerLevel level, BlockPos pos) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (WildAnt ant : level.getEntitiesOfClass(WildAnt.class, new AABB(pos).inflate(CHEST_REACH), ant -> ant.anthill() != null)) {
            double distance = ant.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = ant.anthill();
            }
        }
        return best;
    }

    /** Whether the block at a spot is an anthill's container still holding its loot (unopened). */
    public static boolean anthillContainer(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container)) {
            return false;
        }
        // An opened container has no loot table: Set.contains(null) would throw.
        ResourceLocation loot = lootTable(container);
        return loot != null && AnthillPiece.CONTAINER_LOOT.contains(loot);
    }

    /** A container's loot table while unopened, or null: 1.20.1 keeps it in a protected field, so it is read from the saved tag. */
    private static @Nullable ResourceLocation lootTable(RandomizableContainerBlockEntity container) {
        CompoundTag tag = container.saveWithoutMetadata();
        return tag.contains(RandomizableContainerBlockEntity.LOOT_TABLE_TAG, Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString(RandomizableContainerBlockEntity.LOOT_TABLE_TAG)) : null;
    }

    public static boolean containerTouched(ServerLevel level, BlockPos pos, Player player) {
        if (exempt(player) || !anthillContainer(level, pos)) {
            return false;
        }
        BlockPos anthill = anthillNear(level, pos);
        return anthill != null && raise(level, anthill, player, Reason.CHEST) > 0;
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ServerLevel level) {
            containerTouched(level, event.getPos(), event.getEntity());
        }
    }

    public static void onBreakBlock(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            containerTouched(level, event.getPos(), event.getPlayer());
        }
    }
}
