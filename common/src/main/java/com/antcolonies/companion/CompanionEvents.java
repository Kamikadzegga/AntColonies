package com.antcolonies.companion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.antcolonies.companion.goal.CompanionDefence;
import com.antcolonies.companion.goal.CompanionGoals;
import com.antcolonies.companion.goal.OwnerBlows;
import com.antcolonies.companion.menu.CompanionCartMenu;
import com.antcolonies.companion.menu.CompanionMenu;
import com.antcolonies.content.entity.GuardAnt;
import com.antcolonies.content.item.GuardAntItem;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModAttachments;
import com.antcolonies.core.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** The game's events as companions see them. */
public final class CompanionEvents {
    /** Further than this in one tick is no walk, ride or flight: the player was moved (a teleport, a portal, a respawn). */
    private static final double JUMP = 24;
    /** Followers this near the place a player was moved from go with them. */
    private static final double NEARBY = 30;
    /** How often a player's calls are looked at, in ticks. */
    private static final int CALL_CHECK_TICKS = 10;
    /** How long a blow counts toward a player's kill, in ticks: as long as the game counts a player's or a tamed wolf's. */
    private static final int PLAYER_KILL_TICKS = 100;

    /** Where a player was a tick ago. */
    private record Place(ResourceKey<Level> dimension, Vec3 pos) {}

    private static final Map<UUID, Place> LAST = new HashMap<>();

    public static void register(IEventBus bus) {
        // Last, and only when no other mod turned the ant away.
        bus.addListener(EventPriority.LOWEST, CompanionEvents::onJoin);
        bus.addListener(CompanionEvents::onLeave);
        bus.addListener(EventPriority.HIGHEST, CompanionEvents::onStrangerInteract);
        bus.addListener(EventPriority.HIGHEST, CompanionEvents::onStrangerInteractAt);
        bus.addListener(EventPriority.HIGH, CompanionEvents::onInteract);
        bus.addListener(CompanionEvents::onImpact);
        bus.addListener(CompanionEvents::onLogin);
        bus.addListener(CompanionEvents::onTarget);
        bus.addListener(CompanionEvents::onDamage);
        bus.addListener(CompanionEvents::onHurt);
        // Last, so the damage it reads is what lands.
        bus.addListener(EventPriority.LOWEST, CompanionEvents::creditOwner);
        bus.addListener(CompanionEvents::onDrops);
        bus.addListener(EventPriority.LOWEST, CompanionEvents::onDeath);
        bus.addListener(CompanionEvents::onPlayerTick);
        bus.addListener(CompanionEvents::onLogout);
        bus.addListener(CompanionEvents::onStopped);
        bus.addListener(CompanionEvents::onLevelUnload);
        bus.addListener(CompanionXp::onEffect);
        bus.addListener(EventPriority.LOWEST, CompanionXp::onDeath);
    }

    // --- Coming and going ---

    private static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        if (mob instanceof GuardAnt guard) {
            guard.becomeCompanion();
        }
        if (!Companions.isCompanion(mob)) {
            return;
        }
        CompanionRoster roster = CompanionRoster.of(level.getServer());
        if (!event.loadedFromDisk() && overTheLimit(level, mob, roster)) {
            // Let out by another mod's catcher past the limit: it goes into its tube in its owner's pack instead.
            event.setCanceled(true);
            return;
        }
        // Who hurt it before it was saved (or before a tube or a portal) is no fight of now: a saved attacker would be bitten on sight.
        mob.setLastHurtByMob(null);
        // Adding it may give a copy an id of its own, so its data is read after.
        Mob known = CompanionIndex.add(mob);
        if (known != null) {
            // The same ant twice. In this world the game turns the second away; one alive in another is a copy (a machine's), no companion.
            if (known.level() != level) {
                Companions.disown(mob);
            }
            return;
        }
        CompanionData data = Companions.get(mob);
        CompanionRoster.Entry seen = roster.entry(data.id());
        if (seen != null && seen.dimension() != level.dimension() && data.post().isPresent()) {
            // Pushed into another dimension: a Stay or Guard post there is where it came out, not the old spot's numbers.
            data = data.withCommand(data.command(), mob.blockPosition());
            mob.setData(ModAttachments.COMPANION, data);
        }
        data = nameOwner(mob, data, level.getServer());
        CompanionStats.apply(mob, data);
        CompanionGoals.attach(mob);
        roster.note(mob, data);
    }

    /**
     * Whether a companion let out by something other than its tube (another mod's catcher) would take its owner past the
     * limit; if so, and its owner is here with room, it is put in its tube in their pack. Nothing of it is lost: a loaded
     * cart, an owner away or a full pack lets it stay out.
     */
    private static boolean overTheLimit(ServerLevel level, Mob mob, CompanionRoster roster) {
        CompanionData data = Companions.get(mob);
        int most = AntConfig.get(AntConfig.COMPANION_MAX);
        if (data == null || data.owner().isEmpty() || most <= 0 || roster.entry(data.id()) != null
                || roster.count(data.owner().get().id()) < most) {
            return false;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(data.owner().get().id());
        if (owner == null || !CompanionCart.of(mob).isEmpty() || owner.getInventory().getFreeSlot() < 0) {
            return false;
        }
        ItemStack tube = GuardAntItem.tube(mob);
        if (tube.isEmpty() || !owner.getInventory().add(tube)) {
            return false;
        }
        owner.sendOverlayMessage(Component.translatable("message.antcolonies.companion.too_many", most).withStyle(ChatFormatting.RED));
        return true;
    }

    /** An owner whose name was not known when the ant became theirs (an old Guard Ant, its owner away) is named once they are here. */
    private static CompanionData nameOwner(Mob mob, CompanionData data, MinecraftServer server) {
        if (data.owner().isEmpty() || !data.owner().get().name().isEmpty()) {
            return data;
        }
        ServerPlayer owner = server.getPlayerList().getPlayer(data.owner().get().id());
        if (owner == null) {
            return data;
        }
        CompanionData named = data.withOwner(new CompanionData.Owner(owner.getUUID(), owner.getGameProfile().name()));
        mob.setData(ModAttachments.COMPANION, named);
        return named;
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            for (Mob mob : CompanionIndex.of(player.getUUID())) {
                nameOwner(mob, Companions.get(mob), player.level().getServer());
            }
        }
    }

    private static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        // Dead, unloaded, in a tube or in another world: no fight or effect it is remembered for keeps it in memory.
        CompanionXp.forget(living);
        if (!(living instanceof Mob mob)) {
            return;
        }
        CompanionDefence.forget(mob);
        CompanionData data = Companions.get(mob);
        Entity.RemovalReason reason = mob.getRemovalReason();
        // With no reason it is only hidden, in a chunk going away: it may come back without joining, so it stays known.
        if (reason != null) {
            CompanionIndex.remove(mob);
        }
        if (data == null || level.getServer().isStopped()) {
            return;
        }
        // Dead or in a tube it is gone from the roster; unloaded, the roster keeps where it was.
        if (reason == Entity.RemovalReason.KILLED || reason == Entity.RemovalReason.DISCARDED) {
            CompanionRoster.of(level.getServer()).forget(data.id());
        } else {
            CompanionRoster.of(level.getServer()).note(mob, data);
        }
    }

    private static void onStopped(ServerStoppedEvent event) {
        CompanionIndex.clear();
        LAST.clear();
        CompanionXp.clear();
        CompanionTrips.clear();
        Companions.clear();
        CompanionDefence.clear();
        CompanionGoals.clear();
        OwnerBlows.clear();
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            CompanionIndex.forgetLevel(level);
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
        OwnerBlows.forget(event.getEntity().getUUID());
        CompanionTrips.forget(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player) {
            CompanionRoster.of(player.level().getServer()).dropCalls(player);
        }
    }

    /**
     * A player who was moved all at once takes the followers at their side along: through a portal, by a teleport of any
     * mod, or to where they wake up after dying. Each goes once there is ground beside them.
     */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        Place now = new Place(level.dimension(), player.position());
        Place last = LAST.put(player.getUUID(), now);
        if (player.tickCount % CALL_CHECK_TICKS == 0) {
            CompanionRoster.of(level.getServer()).answerCalls(player);
        }
        CompanionTrips.tick(player);
        if (last == null || player.isSpectator()) {
            return;
        }
        boolean otherWorld = last.dimension() != now.dimension();
        if (otherWorld ? !AntConfig.get(AntConfig.COMPANION_DIMENSIONS) : last.pos().distanceToSqr(now.pos()) < JUMP * JUMP) {
            return;
        }
        List<Mob> going = new ArrayList<>();
        for (Mob mob : CompanionIndex.of(player.getUUID())) {
            CompanionData data = Companions.get(mob);
            if (data != null && data.command() == CompanionCommand.FOLLOW && mob.isAlive() && mob.level().dimension() == last.dimension()
                    && mob.position().distanceToSqr(last.pos()) <= NEARBY * NEARBY && !mob.isLeashed() && !mob.isPassenger()) {
                going.add(mob);
            }
        }
        if (!going.isEmpty()) {
            CompanionTrips.start(player, going);
        }
    }

    // --- Interaction ---

    /** A stranger is turned away first of all, before any other mod's handler (a catcher's) can act on the ant. */
    private static void onStrangerInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getTarget() instanceof Mob mob && mob.isAlive() && !player.isSpectator()
                && Companions.get(mob) instanceof CompanionData data && !Companions.isOwner(data, player)) {
            event.setCanceled(true);
            event.setCancellationResult(stranger(data, player, event.getHand()));
        }
    }

    /** The same for the click at a spot on the ant, which this game version fires as its own event before the one above. */
    private static void onStrangerInteractAt(PlayerInteractEvent.EntityInteractSpecific event) {
        Player player = event.getEntity();
        if (event.getTarget() instanceof Mob mob && mob.isAlive() && !player.isSpectator()
                && Companions.get(mob) instanceof CompanionData data && !Companions.isOwner(data, player)) {
            event.setCanceled(true);
            event.setCancellationResult(stranger(data, player, event.getHand()));
        }
    }

    private static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Mob mob) || event.getEntity().isSpectator()) {
            return;
        }
        Player player = event.getEntity();
        ItemStack stack = player.getItemInHand(event.getHand());
        CompanionData data = Companions.get(mob);
        InteractionResult result = !mob.isAlive() ? dying(mob, data, stack)
                : data == null ? recruit(mob, player, stack)
                : Companions.isOwner(data, player) ? owner(mob, data, player, event.getHand(), stack)
                : null;
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    /**
     * Anything thrown by anyone but its owner (a snowball, a potion, another mod's catching ball) or by no one (a
     * dispenser) passes a companion by. Arrows, tridents and fireballs still hit, and a mob's throw does too.
     */
    private static void onImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && event.getProjectile() instanceof ThrowableItemProjectile thrown
                && Companions.get(hit.getEntity()) instanceof CompanionData data) {
            Entity thrower = thrown.getOwner();
            boolean ownersOrAMobs = thrower != null && (data.ownedBy(thrower.getUUID()) || thrower instanceof Mob);
            if (!ownersOrAMobs) {
                event.setCanceled(true);
            }
        }
    }

    /** A dying ant takes nothing more: no recruiting, no gear, no tube. Other mobs are left to the game. */
    private static InteractionResult dying(Mob mob, CompanionData data, ItemStack stack) {
        boolean ours = data != null || stack.is(ModItems.RALLY_PHEROMONE.get()) && Companions.companionable(mob);
        return ours ? InteractionResult.CONSUME : null;
    }

    private static InteractionResult owner(Mob mob, CompanionData data, Player player, InteractionHand hand, ItemStack stack) {
        closeScreens(mob);
        return CompanionInteractions.run(new CompanionInteractions.Context(mob, data, player, hand, stack));
    }

    /** An open screen of this ant holds a copy of what it wears: it is shut before a hand changes that. */
    private static void closeScreens(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer viewer : level.getServer().getPlayerList().getPlayers()) {
            if (viewer.containerMenu instanceof CompanionMenu menu && menu.mob() == mob
                    || viewer.containerMenu instanceof CompanionCartMenu cart && cart.mob() == mob) {
                viewer.closeContainer();
            }
        }
    }

    /** Nobody but its owner names, leashes, equips or opens a companion. */
    private static InteractionResult stranger(CompanionData data, Player player, InteractionHand hand) {
        if (!player.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
            player.sendOverlayMessage(Component.translatable("message.antcolonies.companion.not_yours",
                    data.owner().map(CompanionData.Owner::name).orElse("?")).withStyle(ChatFormatting.RED));
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult recruit(Mob mob, Player player, ItemStack stack) {
        if (!stack.is(ModItems.RALLY_PHEROMONE.get()) || !Companions.companionable(mob)) {
            return null;
        }
        if (!player.level().isClientSide()) {
            Component refusal = Companions.refusal(mob, player);
            if (refusal != null) {
                player.sendOverlayMessage(refusal.copy().withStyle(ChatFormatting.RED));
            } else {
                Companions.recruit(mob, player);
                stack.consume(1, player);
            }
        }
        return InteractionResult.SUCCESS;
    }

    // --- Fighting ---

    /** The last word on whom a companion goes for, whichever of its goals picked it. */
    private static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target != null && event.getEntity() instanceof Mob mob && !mob.level().isClientSide()) {
            CompanionData data = Companions.get(mob);
            if (data != null && !CompanionGoals.mayFight(mob, data, target)) {
                event.setCanceled(true);
            }
        }
    }

    /**
     * Any harm, a fire's or a fall's too, ends a companion's peace for a while; one from someone calls its pack, as wolves do.
     * And whom an owner hurts, by a trident or a spell too, is their companions' to fight.
     */
    private static void onHurt(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof ServerPlayer owner && CompanionIndex.hasAny(owner.getUUID())) {
            OwnerBlows.note(owner, event.getEntity(), event.getSource());
        }
        if (event.getInflictedDamage() > 0 && event.getSource().getEntity() instanceof Mob biter && Companions.isCompanion(biter)) {
            CompanionDefence.bit(biter);
        }
        if (!(event.getEntity() instanceof Mob mob) || !(Companions.get(mob) instanceof CompanionData data)) {
            return;
        }
        Companions.hurt(mob);
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != mob) {
            CompanionDefence.alertPack(mob, data, attacker);
        }
    }

    /**
     * A Guard Ant's bite or beam counts as its owner's for what a kill drops (experience, loot only a player's kill
     * gives), as a tamed wolf's does; an old Guard Ant, a tame animal, has the game do it. Only while the owner is here.
     * It names no attacker: the victim's anger and the ants' own reasons to fight are as they were.
     */
    private static void creditOwner(LivingDamageEvent.Pre event) {
        // Before the blow lands: a killing blow drops the loot before the damage's later events.
        if (event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof Mob biter) || biter instanceof TamableAnimal pet && pet.isTame()
                || !(Companions.get(biter) instanceof CompanionData data)) {
            return;
        }
        ServerPlayer owner = Companions.owner(biter, data);
        if (owner != null && event.getEntity() != owner) {
            event.getEntity().setLastHurtByPlayer(owner, PLAYER_KILL_TICKS);
        }
    }

    /** A companion's blow never lands on a friend, whatever it was meant for, unless that friend hurt it (a wolf bites back too). */
    private static void onDamage(LivingIncomingDamageEvent event) {
        // A crowd at its owner's side is no harm to itself.
        if (event.getSource().is(DamageTypes.CRAMMING) && Companions.isCompanion(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION) && Companions.isCompanion(event.getEntity())) {
            event.setAmount(CompanionStats.blast(event.getEntity(), event.getAmount()));
        }
        if (event.getSource().getEntity() instanceof Mob mob && mob != event.getEntity()) {
            CompanionData data = Companions.get(mob);
            LivingEntity victim = event.getEntity();
            if (data != null && Companions.friend(mob, data, victim) && !CompanionDefence.attacker(mob, data, victim)) {
                event.setCanceled(true);
            }
        }
    }

    /** What it wore and carried is left behind when it dies. */
    private static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        CompanionData data = Companions.get(mob);
        if (data == null) {
            return;
        }
        List<ItemStack> left = new ArrayList<>();
        for (int slot = 0; slot < CompanionData.GEAR_SLOTS; slot++) {
            left.add(data.gear().get(slot).copy());
        }
        left.addAll(CompanionCart.of(mob).removeAllItems());
        for (ItemStack stack : left) {
            if (!stack.isEmpty()) {
                ItemEntity item = new ItemEntity(level, mob.getX(), mob.getY(), mob.getZ(), stack);
                item.setDefaultPickUpDelay();
                event.getDrops().add(item);
            }
        }
        mob.setData(ModAttachments.COMPANION, data.withGear(CompanionData.Gear.EMPTY));
    }

    /** Its owner hears of its death as of a pet's, when the game tells of deaths; an old Guard Ant, a tame animal, tells them itself. */
    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)
                || mob instanceof TamableAnimal pet && pet.isTame()) {
            return;
        }
        CompanionData data = Companions.get(mob);
        if (data == null || data.owner().isEmpty() || !level.getGameRules().get(GameRules.SHOW_DEATH_MESSAGES)) {
            return;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(data.owner().get().id());
        if (owner != null) {
            owner.sendSystemMessage(mob.getCombatTracker().getDeathMessage());
        }
    }

    private CompanionEvents() {}
}
