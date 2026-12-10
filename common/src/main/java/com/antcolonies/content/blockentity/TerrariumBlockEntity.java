package com.antcolonies.content.blockentity;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.antcolonies.client.ClientHooks;
import com.antcolonies.colony.genetics.Trait;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ColonyAccess;
import com.antcolonies.colony.model.ColonyNetwork;
import com.antcolonies.colony.model.ColonyStatus;
import com.antcolonies.colony.model.Founding;
import com.antcolonies.colony.research.Discovery;
import com.antcolonies.colony.resource.ColonyStorage;
import com.antcolonies.colony.upgrade.UpgradeEffects;
import com.antcolonies.content.block.BroodClusterBlock;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.ComparatorSource;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.content.item.Tooltips;
import com.antcolonies.content.item.TweezersItem;
import com.antcolonies.core.advancement.ModTriggers;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.colony.evolution.EvolutionLogic;
import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.UpgradeItem;
import com.antcolonies.content.menu.TerrariumMenu;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModCapabilities;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModDataMaps;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.core.registry.ModSounds;
import com.antcolonies.colony.simulation.CatchUpTurns;
import com.antcolonies.colony.simulation.ColonySimulator;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.colony.species.Climate;
import com.antcolonies.colony.upgrade.UpgradeType;

import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import com.antcolonies.port.Menus;
import com.antcolonies.port.DataComponents;
import com.antcolonies.port.ItemData;
import com.antcolonies.port.PortBlockEntity;
import net.minecraft.nbt.CompoundTag;
import com.antcolonies.port.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** The heart of a colony: holds its numbers and its Queen, takes what is fed to it, and runs its simulation steps. */
public class TerrariumBlockEntity extends PortBlockEntity implements Menus.ClientSideData, ItemComponents, WorldlyContainer, MenuProvider, Nameable, ComparatorSource, GlassDye.Holder, FrameWood.Holder {
    @Override
    public int comparatorSignal() {
        return ComparatorSource.fill(colony.food(), colony.stats().foodCapacity());
    }

    public static final int SLOT_QUEEN = 0;
    public static final int SLOT_FEED = 1;
    public static final int SLOT_OUTPUT = 2;
    /** Food only, so food never blocks the feed slot (Test Tubes, ants, catalysts and evolution materials). */
    public static final int SLOT_FOOD = 3;
    public static final int UPGRADE_SLOTS = 4;

    /** Eggs (or larvae) one Ant Egg Cluster (or Larva Cluster) adds to a working colony of its species (config clusterBrood). */
    public static int clusterBrood() {
        return AntConfig.get(AntConfig.CLUSTER_BROOD);
    }
    /** Block events the client turns into effects. */
    public static final int EVENT_EVOLVED = 1;
    public static final int EVENT_ABSORBED = 2;
    public static final int EVENT_QUEEN = 3;
    public static final int EVENT_QUEEN_GREW = 4;
    private static final int RESCAN_INTERVAL = 200;
    /** The five-second sync check falls on one of ten slots, ten ticks apart, picked by the block's place. */
    private static final int SYNC_SLOTS = 10;
    private static final int SYNC_SLOT_TICKS = 10;
    private static final int FEED_INTERVAL = 10;
    private static final int EVOLUTION_INTERVAL = 40;

    private final Colony colony = new Colony();
    private NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
    private final SimpleContainer upgrades = new SimpleContainer(UPGRADE_SLOTS) {
        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return acceptsUpgrade(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            TerrariumBlockEntity.this.setChanged();
        }
    };
    private long scannedVersion = -1;
    // "Long ago", not Long.MIN_VALUE: "now - then" would overflow and the timers would never come due.
    private long scannedAt = Long.MIN_VALUE / 2;
    private int feedStatus;
    private long lastEvolutionAttempt = Long.MIN_VALUE / 2;
    private int lastSyncHash;
    /** Fewest ticks between a sync and one asked for by {@link #syncSoon}. */
    private static final int ASKED_SYNC_TICKS = 5;
    private boolean syncWanted;
    private long lastSyncAt = Long.MIN_VALUE / 2;
    private boolean caughtUp;
    /** Minutes of catch-up still to run (a few steps a tick, so a long one doesn't stall the server); saved, so unloading loses none. */
    private double catchUpLeft;
    /** Minutes one catch-up step simulates. */
    private static final double CATCH_UP_STEP_MINUTES = 2;
    /** The bounds of the last scan's walk, to tell which changes of the dimension can concern this colony; null before one. */
    private ColonyNetwork.@Nullable Reach reach;
    // Climate, looked up now and then.
    private float temperature = 0.8F;
    /** The climate the block under the Terrarium gives it (see {@link Climate#ofFloor}), if any. Synced for the screens. */
    private @Nullable Climate floor;
    private boolean underground;
    private boolean nether;
    private boolean end;
    private long climateAt = Long.MIN_VALUE / 2;
    /** Whether the colony is built upright (see {@link #updateStance}); saved, since a build half one way keeps what it was. */
    private boolean upright;
    /** The client's animation state (TerrariumVisuals, or NestVisuals while upright); untyped so the server never loads client classes. */
    public @Nullable Object clientVisuals;
    /** A name given to the Formicarium's item in an anvil; it keeps it when broken and placed again. */
    private @Nullable Component customName;
    /** Its glass's dye colour, null for clear. */
    private @Nullable DyeColor glassDye;
    /** The wood of the frame; null is oak. */
    private @Nullable FrameWood frameWood;

    public TerrariumBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TERRARIUM.get(), pos, state);
    }

    public Colony colony() {
        return colony;
    }

    public SimpleContainer upgrades() {
        return upgrades;
    }

    public int feedStatus() {
        return feedStatus;
    }

    public static boolean acceptsUpgrade(ItemStack stack) {
        return stack.getItem() instanceof UpgradeItem upgrade
                && UpgradeEffects.TerrariumAccepts.types().contains(upgrade.type());
    }

    public int upgradeTier(UpgradeType type) {
        int sum = 0;
        for (int slot = 0; slot < upgrades.getContainerSize(); slot++) {
            if (upgrades.getItem(slot).getItem() instanceof UpgradeItem upgrade && upgrade.type() == type) {
                sum += upgrade.tier();
            }
        }
        return sum;
    }

    // --- Climate ---

    private void updateClimate(Level level) {
        if (level.getGameTime() - climateAt < 600) {
            return;
        }
        climateAt = level.getGameTime();
        temperature = level.getBiome(worldPosition).value().getBaseTemperature();
        underground = !level.canSeeSky(worldPosition.above());
        end = level.dimension() == Level.END;
        nether = level.dimensionType().ultraWarm();
    }

    private void updateFloor(Level level) {
        Climate now = Climate.ofFloor(level.getBlockState(worldPosition.below()));
        if (now != floor) {
            floor = now;
            syncNow();
        }
    }

    public @Nullable Climate floor() {
        return floor;
    }

    public double climateMismatch(Climate climate) {
        if (floor == climate) {
            return 0;
        }
        return climate.mismatch(temperature, underground, nether, end);
    }

    public boolean tooCold(Climate climate) {
        return climate.tooCold(temperature, nether);
    }

    // --- Ticking ---

    public static void serverTick(Level level, BlockPos pos, BlockState state, TerrariumBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        long time = level.getGameTime();
        be.updateClimate(level);
        // Every second, and on every tick until the first step after loading, so the catch-up knows the floor's climate.
        if (time % 20 == 0 || !be.caughtUp) {
            be.updateFloor(level);
        }
        if (time % FEED_INTERVAL == 0) {
            be.processSlots(serverLevel);
        }
        long version = ColonyNetwork.version(level);
        boolean changed = version != be.scannedVersion && time - be.scannedAt >= 10;
        if (changed && !ColonyNetwork.concerns(level, be.scannedVersion, be.reach)) {
            // Every change since the last scan was out of this colony's reach: seen, and no rescan.
            be.scannedVersion = version;
            changed = false;
        }
        // The regular rescan comes on a tick of its own place, so the Formicaria of a world don't all rescan at once.
        if (changed || rescanDue(time, pos) || time - be.scannedAt >= RESCAN_INTERVAL) {
            be.rescan(serverLevel);
        }
        if (be.catchUpLeft > 0) {
            be.catchUp(serverLevel);
        }
        int interval = AntConfig.get(AntConfig.SIMULATION_INTERVAL);
        if ((time + Math.floorMod(pos.asLong(), interval)) % interval == 0) {
            be.simulate(serverLevel, time, interval);
        }
        if (be.syncWanted && time - be.lastSyncAt >= ASKED_SYNC_TICKS) {
            be.syncNow();
        }
        // Sync every second while a screen is open, every five otherwise (on one of ten slots by place, so not all at once).
        boolean slot = syncCheckDue(time, pos);
        if (time % 20 == 0 || slot) {
            if (be.hasViewer(serverLevel)) {
                if (time % 20 == 0) {
                    be.syncNow();
                }
            } else if (slot) {
                be.syncIfChanged();
            }
        }
    }

    /** A block's own tick in every {@code period}: from a hash of its place, so even a grid of them spreads out. */
    public static int phase(BlockPos pos, int period) {
        return (int) Math.floorMod(HashCommon.murmurHash3(pos.asLong()), (long) period);
    }

    /** Whether the regular rescan of a Formicarium at this place is due on this tick: once every {@link #RESCAN_INTERVAL} ticks. */
    public static boolean rescanDue(long time, BlockPos pos) {
        return (time + phase(pos, RESCAN_INTERVAL)) % RESCAN_INTERVAL == 0;
    }

    /** Whether the five-second "sync if changed" of a Formicarium at this place is due on this tick. */
    public static boolean syncCheckDue(long time, BlockPos pos) {
        return (time + (long) SYNC_SLOT_TICKS * phase(pos, SYNC_SLOTS)) % (SYNC_SLOT_TICKS * SYNC_SLOTS) == 0;
    }

    private boolean hasViewer(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (views(player)) {
                return true;
            }
        }
        return false;
    }

    private boolean views(Player player) {
        return player.containerMenu instanceof TerrariumMenu menu && menu.terrarium() == this;
    }

    private void checkAdvancements(ServerLevel level, ServerPlayer player) {
        ModTriggers.COLONY.get().trigger(player, colony,
                ModRegistries.species(level.registryAccess(), colony.species()));
    }

    private void simulate(ServerLevel level, long time, int interval) {
        long last = ColonyAccess.lastSimTime(colony);
        caughtUp = true;
        // Unloaded, or loaded but out of ticking range: either way the time is made up, never past the allowance.
        if (last != Long.MIN_VALUE && time - last > interval * 2L) {
            int extra = simulationMinutes();
            catchUpLeft = Math.min(catchUpAllowance(extra), catchUpLeft + catchUpMinutes(time - last, extra));
            catchUp(level);
        }
        ColonySimulator.step(this, level, interval / 1200.0);
        // Colony advancements, for the players close enough to watch it (every five seconds).
        if (time % 100 < interval) {
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().distSqr(worldPosition) < 16 * 16) {
                    checkAdvancements(level, player);
                }
            }
        }
        ColonyAccess.setLastSimTime(colony, time);
        setChanged();
    }

    /** Runs part of the catch-up, the few short steps the level's share gives it this tick: hours of it in one tick would freeze the server. */
    private void catchUp(ServerLevel level) {
        if (catchUpLeft <= 0) {
            return;
        }
        int wanted = (int) Math.min(CatchUpTurns.STEPS_PER_COLONY, Math.ceil(catchUpLeft / CATCH_UP_STEP_MINUTES));
        int steps = CatchUpTurns.grant(level, worldPosition, wanted);
        for (int n = 0; n < steps && catchUpLeft > 0; n++) {
            double dt = Math.min(CATCH_UP_STEP_MINUTES, catchUpLeft);
            ColonySimulator.step(this, level, dt);
            catchUpLeft -= dt;
        }
        if (catchUpLeft <= 0) {
            CatchUpTurns.done(level, worldPosition);
        }
        if (steps > 0) {
            setChanged();
        }
    }

    /** Minutes of catch-up still to run. */
    public double catchUpLeft() {
        return catchUpLeft;
    }

    /** Minutes a colony catches up on after {@code awayTicks} without a step: at most its allowance. */
    public static double catchUpMinutes(long awayTicks, int upgradeMinutes) {
        return Math.max(0, Math.min(awayTicks / 1200.0, catchUpAllowance(upgradeMinutes)));
    }

    /** The most a colony ever has left to catch up on: the config's minutes and those of its Simulation Upgrades. */
    public static double catchUpAllowance(int upgradeMinutes) {
        return AntConfig.get(AntConfig.OFFLINE_CATCH_UP_MINUTES) + upgradeMinutes;
    }

    /** Catch-up minutes its Simulation Upgrades add: each upgrade the minutes of its own tier. */
    public int simulationMinutes() {
        int sum = 0;
        for (int slot = 0; slot < upgrades.getContainerSize(); slot++) {
            if (upgrades.getItem(slot).getItem() instanceof UpgradeItem upgrade && upgrade.type() == UpgradeType.SIMULATION) {
                sum += AntConfig.simulationUpgradeMinutes(Math.min(UpgradeType.MAX_TIER, upgrade.tier()));
            }
        }
        return sum;
    }

    public void rescan(ServerLevel level) {
        scannedVersion = ColonyNetwork.version(level);
        scannedAt = level.getGameTime();
        ColonyNetwork.Reach walked = new ColonyNetwork.Reach(worldPosition);
        colony.setLayout(ColonyNetwork.scan(level, worldPosition, walked));
        reach = walked;
        updateStance(level);
        linkDecor(level);
    }

    /** The game time of the last scan of the colony's build. */
    public long scannedAt() {
        return scannedAt;
    }

    public ColonyNetwork.@Nullable Reach reach() {
        return reach;
    }

    /** Tells the colony's decorative blocks whose they are: only their look uses it. */
    private void linkDecor(ServerLevel level) {
        for (BlockPos pos : colony.layout().decor()) {
            if (level.getBlockEntity(pos) instanceof DecorBlockEntity decor) {
                decor.linkTo(worldPosition);
            }
        }
    }

    /** Sets the whole colony upright when more of its blocks are stacked than not, flat when fewer; a tie keeps what it was. */
    private void updateStance(ServerLevel level) {
        Set<BlockPos> parts = new HashSet<>(colony.layout().all());
        // Decorative blocks count as any block of the build.
        parts.addAll(colony.layout().decor());
        parts.add(worldPosition);
        int stacked = 0;
        for (BlockPos part : parts) {
            if (parts.contains(part.above()) || parts.contains(part.below())) {
                stacked++;
            }
        }
        int flat = parts.size() - stacked;
        boolean now = stacked > flat || stacked == flat && upright;
        if (now != upright) {
            upright = now;
            setChanged();
        }
        for (BlockPos part : parts) {
            BlockState state = level.getBlockState(part);
            if (state.getBlock() instanceof ColonyPartBlock
                    && state.getValue(ColonyPartBlock.UPRIGHT) != upright) {
                level.setBlock(part, state.setValue(ColonyPartBlock.UPRIGHT, upright), Block.UPDATE_CLIENTS);
            }
        }
    }

    public boolean upright() {
        return upright;
    }

    /** Handles the Queen and feed slots (every few ticks; game tests call it directly). */
    public void processSlots(ServerLevel level) {
        ItemStack queenSlot = items.get(SLOT_QUEEN);
        QueenData queen = ItemData.get(queenSlot, ModDataComponents.QUEEN.get());
        if (queen != null && queenSlot.is(ModItems.QUEEN_TEST_TUBE.get()) && colony.queen() == null && queenMayEnter()
                && giveBack(new ItemStack(ModItems.TEST_TUBE.get()))) {
            // The Queen moves in; her empty tube goes to the output, so the slot is free for taking her out again.
            boolean alone = colony.isEmptyOfAnts();
            colony.setQueen(queen);
            if (alone) {
                // A lone Queen in an empty Terrarium starts founding; ants or brood put in later (in this same pass too) end it.
                colony.startFounding();
            }
            items.set(SLOT_QUEEN, ItemStack.EMPTY);
            level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_QUEEN, 0);
            level.playSound(null, worldPosition, ModSounds.QUEEN_ACTIVITY.get(), SoundSource.BLOCKS, 0.8F, 1.0F);
            setChanged();
        } else if (queenSlot.is(ModItems.TEST_TUBE.get()) && colony.queen() != null) {
            // An empty Test Tube in the Queen slot takes her out, into the output.
            removeQueen();
        }
        feedStatus = 0;
        // The food slot: eaten as the food bar has room. A full bar is no problem, the food just waits.
        ItemStack food = items.get(SLOT_FOOD);
        boolean ate = !food.isEmpty() && ModDataMaps.food(food) != null && eat(level, food);
        ItemStack feed = items.get(SLOT_FEED);
        if (feed.isEmpty()) {
            // Marked changed only when it ate: every mark tells the neighbours (comparators, other mods' pipes).
            if (ate) {
                setChanged();
            }
            return;
        }
        AntSample ants = ItemData.get(feed, ModDataComponents.ANTS.get());
        ResourceLocation species = ItemData.get(feed, ModDataComponents.SPECIES.get());
        if (ants != null && feed.is(ModItems.ANT_TEST_TUBE.get())) {
            // Ants of the species the colony is changing from (taken out meanwhile) may come back, as what they are.
            boolean former = ants.species().equals(colony.formerSpecies());
            if (!former && !accepts(ants.species()) || ants.caste() == Caste.QUEEN) {
                feedStatus = ColonyStatus.INCOMPATIBLE_SPECIES.bit();
                return;
            }
            if (!giveBack(new ItemStack(ModItems.TEST_TUBE.get()))) {
                feedStatus = ColonyStatus.STORAGE_FULL.bit();
                return;
            }
            if (former) {
                colony.addFormerWorkers(ants.count());
            } else {
                adopt(ants.species());
                // Caught soldiers join as workers: colonies have no soldiers.
                colony.addWorkers(ants.count());
            }
            feed.shrink(1);
        } else if (feed.is(ModItems.TEST_TUBE.get())) {
            // Empty Test Tubes fill with the colony's workers, a tube at a time into the output: this is how a colony moves.
            if (!items.get(SLOT_OUTPUT).isEmpty()) {
                feedStatus = ColonyStatus.STORAGE_FULL.bit();
                return;
            }
            Colony.Taken taken = colony.nextTaken(AntSample.MAX);
            if (taken.count() <= 0) {
                feedStatus = ColonyStatus.NO_WORKERS.bit();
                return;
            }
            colony.take(taken);
            items.set(SLOT_OUTPUT, TweezersItem.antTube(new AntSample(taken.species(), Caste.WORKER, taken.count())));
            feed.shrink(1);
            syncNow();
        } else if (feed.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof BroodClusterBlock cluster) {
            // A brood cluster: only a working colony (a Queen and workers, past founding) of its species takes it in.
            if (colony.queen() == null) {
                feedStatus = ColonyStatus.NO_QUEEN.bit();
                return;
            }
            if (colony.founding().active() || colony.workers() < 1) {
                feedStatus = ColonyStatus.NO_WORKERS.bit();
                return;
            }
            if (species == null || !species.equals(colony.species())) {
                feedStatus = ColonyStatus.INCOMPATIBLE_SPECIES.bit();
                return;
            }
            if (cluster.eggs()) {
                colony.addEggs(feed.getCount() * (double) clusterBrood());
            } else {
                colony.addLarvae(feed.getCount() * (double) clusterBrood());
            }
            feed.setCount(0);
        } else if (species != null && (feed.is(ModItems.ANT_EGG.get()) || feed.is(ModItems.ANT_LARVA.get()))) {
            if (!accepts(species)) {
                feedStatus = ColonyStatus.INCOMPATIBLE_SPECIES.bit();
                return;
            }
            adopt(species);
            if (feed.is(ModItems.ANT_EGG.get())) {
                colony.addEggs(feed.getCount() * 4.0);
            } else {
                colony.addLarvae(feed.getCount() * 4.0);
            }
            feed.setCount(0);
        } else if (feed.is(ModItems.EVOLUTION_CATALYST.get())) {
            colony.addCatalyst(feed.getCount());
            feed.setCount(0);
        } else if (EvolutionLogic.find(level.registryAccess(), colony, feed) != null) {
            if (level.getGameTime() - lastEvolutionAttempt < EVOLUTION_INTERVAL) {
                return;
            }
            lastEvolutionAttempt = level.getGameTime();
            EvolutionLogic.Result result = EvolutionLogic.attempt(level.registryAccess(), colony, feed, upgradeTier(UpgradeType.EVOLUTION),
                    level.dimension(), level.getRandom());
            switch (result.outcome()) {
                case NOT_READY -> feedStatus = ColonyStatus.INSUFFICIENT_MATERIALS.bit();
                case WRONG_DIMENSION -> feedStatus = ColonyStatus.WRONG_DIMENSION.bit();
                case ABSORBED -> {
                    absorb(feed);
                    level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_ABSORBED, 0);
                    level.playSound(null, worldPosition, ModSounds.QUEEN_ACTIVITY.get(), SoundSource.BLOCKS, 0.6F, 1.4F);
                }
                case EVOLVED -> {
                    absorb(feed);
                    level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_EVOLVED, 0);
                    level.playSound(null, worldPosition, ModSounds.EVOLUTION.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
                    syncNow();
                }
                case NONE -> {
                }
            }
        } else if (EvolutionLogic.findLaboratory(level.registryAccess(), colony, feed) != null) {
            // A species mutation's material: the Queen keeps it and the screen says where that mutation is made.
            feedStatus = ColonyStatus.NEEDS_LABORATORY.bit();
            return;
        } else {
            // Food left in the feed slot (from before the food slot): eaten like the food slot's.
            if (ModDataMaps.food(feed) == null) {
                feedStatus = ColonyStatus.INCOMPATIBLE_SPECIES.bit();
                return;
            }
            if (!eat(level, feed) && !ate) {
                return;
            }
        }
        setChanged();
    }

    /**
     * Eats from a stack while the food bar (or, for the species' special food, its special store) has room; the rest waits.
     * Returns whether it ate any.
     */
    private boolean eat(ServerLevel level, ItemStack stack) {
        ModDataMaps.AntFood value = ModDataMaps.food(stack);
        if (value == null) {
            return false;
        }
        int before = stack.getCount();
        double capacity = colony.stats().foodCapacity() > 0 ? colony.stats().foodCapacity() : AntConfig.get(AntConfig.TERRARIUM_FOOD_CAPACITY);
        double specialRoom = capacity / 4;
        String kind = value.specialKind();
        boolean special = !kind.isEmpty() && kind.equals(speciesDiet(level)) && value.special() > 0;
        // A founding Queen waits for a full bar: the last item may top it up (the bit over is lost), or she would wait for ever.
        boolean topUp = colony.founding() == Founding.FEEDING && value.food() > 0;
        while (!stack.isEmpty() && (value.food() > 0 && colony.food() + value.food() <= capacity || topUp && colony.food() < capacity
                || special && colony.specialFood() < specialRoom)) {
            colony.addFood(Math.min(value.food(), Math.max(0, capacity - colony.food())), special ? value.special() : 0);
            stack.shrink(1);
        }
        return stack.getCount() != before;
    }

    public static boolean isFood(ItemStack stack) {
        return ModDataMaps.food(stack) != null;
    }

    /** Whether a stack belongs in the feed slot: what the colony takes in there, and a laboratory material (it says so). */
    public boolean isFeed(ItemStack stack) {
        return feedRole(stack) || level != null && EvolutionLogic.findLaboratory(level.registryAccess(), colony, stack) != null;
    }

    private String speciesDiet(Level level) {
        var data = ModRegistries.species(level.registryAccess(), colony.species());
        return data == null ? "" : data.diet().specialKind();
    }

public void queenGrew(ServerLevel level, int stage, List<Trait> raised) {
    level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_QUEEN_GREW, 0);
    level.playSound(null, worldPosition, ModSounds.QUEEN_ACTIVITY.get(), SoundSource.BLOCKS, 1.0F, 1.2F);
    MutableComponent traits = Component.empty();
    for (int i = 0; i < raised.size(); i++) {
        if (i > 0) {
            traits.append(", ");
        }
        traits.append(Component.translatable(raised.get(i).translationKey()).withStyle(ChatFormatting.GREEN));
    }
    Component message = Component.translatable("message.antcolonies.queen_grew", Tooltips.species(colony.species()),
            stage, traits);
    for (ServerPlayer player : level.players()) {
        if (player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) < 48 * 48) {
            player.sendSystemMessage(message);
        }
    }
    syncNow();
    setChanged();
}

    /** Whether caught ants may join: their own species, or an empty colony. Brood counts: another species' ants would wipe it. */
    private boolean accepts(ResourceLocation species) {
        return species.equals(colony.species()) || colony.queen() == null && colony.isEmptyOfAnts();
    }

    /** An empty colony takes on the species of the first ants put in. */
    private void adopt(ResourceLocation species) {
        colony.adoptSpecies(species);
    }

    /** The Queen takes one of the evolution material; what it leaves behind (a bucket) goes to the output slot, or drops. */
    private void absorb(ItemStack feed) {
        ItemStack remainder = feed.hasCraftingRemainingItem() ? feed.getCraftingRemainingItem() : null;
        feed.shrink(1);
        if (remainder != null && level != null) {
            ItemStack left = remainder.copy();
            if (!giveBack(left)) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                        worldPosition.getZ() + 0.5, left);
            }
        }
    }

    private boolean giveBack(ItemStack stack) {
        ItemStack output = items.get(SLOT_OUTPUT);
        if (output.isEmpty()) {
            items.set(SLOT_OUTPUT, stack);
            return true;
        }
        if (ItemStack.isSameItemSameTags(output, stack) && output.getCount() + stack.getCount() <= output.getMaxStackSize()) {
            output.grow(stack.getCount());
            return true;
        }
        return false;
    }

    /** The Queen leaves into an empty Test Tube in the Queen slot; her tube goes to the output. Waits while the output is taken. */
    public boolean removeQueen() {
        QueenData queen = colony.queen();
        ItemStack slot = items.get(SLOT_QUEEN);
        if (queen == null || !slot.is(ModItems.TEST_TUBE.get()) || !items.get(SLOT_OUTPUT).isEmpty()) {
            return false;
        }
        ItemStack tube = new ItemStack(ModItems.QUEEN_TEST_TUBE.get());
        ItemData.set(tube, ModDataComponents.QUEEN.get(), queen);
        slot.shrink(1);
        items.set(SLOT_OUTPUT, tube);
        ColonyAccess.killQueen(colony);
        // Keep the tube from flowing straight back in.
        colonyQueenRemovedAt = level == null ? 0 : level.getGameTime();
        syncNow();
        setChanged();
        return true;
    }

    private long colonyQueenRemovedAt = Long.MIN_VALUE;

    /** Whether a Queen Test Tube in the Queen slot should move in now (not right after she was taken out). */
    public boolean queenMayEnter() {
        return level == null || colonyQueenRemovedAt == Long.MIN_VALUE || level.getGameTime() - colonyQueenRemovedAt > 40;
    }

    // --- Syncing ---

    private int syncHash() {
        int hash = Long.hashCode(colony.adults());
        hash = hash * 31 + Long.hashCode(colony.eggs());
        hash = hash * 31 + Long.hashCode(colony.larvae());
        hash = hash * 31 + (int) colony.food();
        hash = hash * 31 + colony.status();
        hash = hash * 31 + colony.stage();
        hash = hash * 31 + colony.species().hashCode();
        hash = hash * 31 + (colony.queen() == null ? 0 : colony.queen().hashCode());
        hash = hash * 31 + jobsHash();
        hash = hash * 31 + (int) (colony.health() * 100);
        hash = hash * 31 + feedStatus;
        hash = hash * 31 + Objects.hashCode(colony.formerSpecies());
        hash = hash * 31 + (int) Math.round(colony.conversion() * 10);
        hash = hash * 31 + (int) colony.stats().foodCapacity();
        // What the ants seen at work show, as coarsely as the client reads it.
        Colony.Activity activity = colony.activity();
        hash = hash * 31 + Math.round(activity.scavenging() * 10) + Math.round(activity.farming() * 10) * 7
                + Math.round(activity.maintenance() * 10) * 13 + Math.round(activity.processing() * 10) * 17;
        hash = hash * 31 + (activity.laying() ? 1 : 0) + (activity.starving() ? 2 : 0) + (activity.feeding() ? 4 : 0);
        return hash;
    }

    /** The job list as a screen shows it once opened, without the rates: those change each step and go out with the screen open. */
    private int jobsHash() {
        int hash = 1;
        for (Colony.Assignment job : colony.assignments()) {
            hash = hash * 31 + Objects.hash(job.pos(), job.kind(), job.assigned(), job.requested(), job.capacity(), job.status(),
                    job.mode(), job.priority(), job.enabled());
        }
        return hash;
    }

    private void syncIfChanged() {
        if (changedSinceSync()) {
            syncNow();
        }
    }

    /** Whether anything a client shows without the screen open changed since the last sync. */
    public boolean changedSinceSync() {
        return syncHash() != lastSyncHash;
    }

    public void syncNow() {
        if (level instanceof ServerLevel serverLevel) {
            lastSyncHash = syncHash();
            syncWanted = false;
            lastSyncAt = level.getGameTime();
            if (!hasViewer(serverLevel)) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
                return;
            }
            Set<ServerPlayer> players = new LinkedHashSet<>(serverLevel.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false));
            for (ServerPlayer player : serverLevel.players()) {
                if (views(player)) {
                    players.add(player);
                }
            }
            sendSync(serverLevel, players);
        }
    }

    /** Sends the colony to these players: those with its screen open get the screen's details too, the others only what they see. */
    public void sendSync(ServerLevel level, Iterable<ServerPlayer> players) {
        Packet<ClientGamePacketListener> plain = null;
        Packet<ClientGamePacketListener> detailed = null;
        for (ServerPlayer player : players) {
            if (views(player)) {
                if (detailed == null) {
                    detailed = ClientboundBlockEntityDataPacket.create(this, be -> detailedTag(level, level.registryAccess()));
                }
                player.connection.send(detailed);
            } else {
                if (plain == null) {
                    plain = ClientboundBlockEntityDataPacket.create(this);
                }
                player.connection.send(plain);
            }
        }
    }

    /** Syncs within {@link #ASKED_SYNC_TICKS} ticks: a burst of clicks sends the colony once, not once a click. */
    public void syncSoon() {
        syncWanted = true;
    }

    /** Whether a sync was asked for and has not gone out yet. */
    public boolean syncPending() {
        return syncWanted;
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (level != null && level.isClientSide()) {
            ClientHooks.terrariumEvent(this, id);
        }
        return true;
    }

    // --- Container ---

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, count);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        int limit = Math.min(getMaxStackSize(), stack.getMaxStackSize());
        if (stack.getCount() > limit) {
            stack.setCount(limit);
        }
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_QUEEN -> stack.is(ModItems.QUEEN_TEST_TUBE.get()) || stack.is(ModItems.TEST_TUBE.get());
            case SLOT_FEED -> isFeed(stack);
            case SLOT_FOOD -> isFood(stack);
            default -> false;
        };
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    private static final int[] FEED = {SLOT_FOOD, SLOT_FEED, SLOT_OUTPUT};

    private final SidedCaps<IItemHandler> itemCaps = new SidedCaps<>(side -> ModCapabilities.items(this, side));

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
        return capability == ForgeCapabilities.ITEM_HANDLER ? itemCaps.get(side).cast() : super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCaps.invalidate();
    }

    /** Hoppers put food in the food slot and anything else in the feed slot, and take empty tubes from the output slot. */
    @Override
    public int[] getSlotsForFace(Direction side) {
        return FEED;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return (slot == SLOT_FOOD || slot == SLOT_FEED && feedRole(stack)) && canPlaceItem(slot, stack);
    }

    /** Whether the feed slot uses a stack up: ants, brood, empty tubes, catalysts and this colony's evolution material. */
    private boolean feedRole(ItemStack stack) {
        return stack.is(ModItems.TEST_TUBE.get()) || stack.is(ModItems.ANT_TEST_TUBE.get()) || stack.is(ModItems.ANT_EGG.get())
                || stack.is(ModItems.ANT_LARVA.get()) || stack.is(ModItems.EVOLUTION_CATALYST.get())
                || stack.getItem() instanceof BlockItem block
                        && block.getBlock() instanceof BroodClusterBlock
                || level != null && EvolutionLogic.find(level.registryAccess(), colony, stack) != null;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot == SLOT_OUTPUT;
    }

    // --- Menu ---

    @Override
    public Component getName() {
        return customName != null ? customName : Component.translatable("block.antcolonies.terrarium");
    }

    @Override
    public @Nullable Component getCustomName() {
        return customName;
    }

    /** Its screen's title: its own name, if it was given one. */
    @Override
    public Component getDisplayName() {
        return getName();
    }

    @Override
    public @Nullable DyeColor glassDye() {
        return glassDye;
    }

    @Override
    public void setGlassDye(@Nullable DyeColor dye) {
        glassDye = dye;
    }

    @Override
    public @Nullable FrameWood frameWood() {
        return frameWood;
    }

    @Override
    public void setFrameWood(@Nullable FrameWood wood) {
        frameWood = wood;
    }

    @Override
    public void applyImplicitComponents(ItemStack components) {
        customName = ItemData.get(components, DataComponents.CUSTOM_NAME);
        glassDye = GlassDye.fromItem(components);
        frameWood = FrameWood.fromItem(components);
    }

    /** The loot table copies the name and the glass colour back onto the dropped item. */
    @Override
    public void collectImplicitComponents(ItemStack components) {
        ItemData.set(components, DataComponents.CUSTOM_NAME, customName);
        GlassDye.toItem(components, glassDye);
        FrameWood.toItem(components, frameWood);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        // A spectator only looks: no advancements and no species met.
        if (!player.isSpectator()) {
            if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
                checkAdvancements(serverLevel, serverPlayer);
            }
            // Looking into a living colony is meeting its species.
            if (colony.queen() != null || !colony.isEmptyOfAnts()) {
                Discovery.species(player, colony.species());
            }
        }
        return new TerrariumMenu(containerId, inventory, this);
    }

    /** Its place, for the client's screen: written on every opening (a spectator's and a machine's too). */
    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(worldPosition);
    }

    public AABB getRenderBox() {
        return new AABB(worldPosition).inflate(0.25);
    }

    // --- Breaking ---

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null) {
            Containers.dropContents(level, pos, items);
            Containers.dropContents(level, pos, upgrades);
        }
    }

    // A broken Terrarium keeps no colony: its Queen and ants leave only in Test Tubes (the Queen and feed slots).

    // --- Saving ---

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        upright = input.getBooleanOr("upright", false);
        items = NonNullList.withSize(4, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input.tag(), items);
        upgrades.clearContent();
        int slot = 0;
        for (ItemStack stack : input.listOrEmpty("upgrades", ItemData.OPTIONAL_CODEC)) {
            if (slot < UPGRADE_SLOTS) {
                upgrades.setItem(slot++, stack);
            }
        }
        input.child("colony").ifPresent(colony::load);
        catchUpLeft = Math.max(0, input.getDoubleOr("catch_up", 0));
        feedStatus = input.getIntOr("feed_status", 0);
        floor = input.getString("floor").flatMap(name ->
                Arrays.stream(Climate.values()).filter(c -> c.getSerializedName().equals(name)).findFirst()).orElse(null);
        customName = input.read("CustomName", ExtraCodecs.COMPONENT).orElse(null);
        DyeColor before = glassDye;
        glassDye = GlassDye.load(input);
        GlassDye.loaded(this, before, glassDye);
        FrameWood beforeWood = frameWood;
        frameWood = FrameWood.load(input);
        FrameWood.loaded(this, beforeWood, frameWood);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output.tag(), items);
        saveUpgrades(output);
        output.putBoolean("upright", upright);
        if (catchUpLeft > 0) {
            output.putDouble("catch_up", catchUpLeft);
        }
        colony.save(output.child("colony"), false);
        output.storeNullable("CustomName", ExtraCodecs.COMPONENT, customName);
        GlassDye.save(output, glassDye);
        FrameWood.save(output, frameWood);
    }

    private void saveUpgrades(ValueOutput output) {
        ValueOutput.TypedOutputList<ItemStack> list = output.list("upgrades", ItemData.OPTIONAL_CODEC);
        for (int slot = 0; slot < UPGRADE_SLOTS; slot++) {
            list.add(upgrades.getItem(slot));
        }
    }

    /** Clients get the colony with its last step's results, for the GUI and the animation. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return updateTag(null, registries);
    }

    /** The update for a player with the screen open: its pages need the history, the Storage's contents and the network too. */
    public CompoundTag detailedTag(ServerLevel level, HolderLookup.Provider registries) {
        return updateTag(level, registries);
    }

    private CompoundTag updateTag(@Nullable ServerLevel detailsFrom, HolderLookup.Provider registries) {
        ValueOutput output = ValueOutput.of(new CompoundTag(), registries);
        ContainerHelper.saveAllItems(output.tag(), items);
        // The upgrades too: loading clears them, so an update without them would empty the slots on the client.
        saveUpgrades(output);
        ValueOutput colonyOutput = output.child("colony");
        colony.save(colonyOutput, true);
        if (detailsFrom != null) {
            ColonyStorage.summarize(detailsFrom, colony);
            colony.saveDetails(colonyOutput);
        }
        output.putInt("feed_status", feedStatus);
        if (floor != null) {
            output.putString("floor", floor.getSerializedName());
        }
        // Its name too, for whatever shows it on the client; and its glass colour.
        output.storeNullable("CustomName", ExtraCodecs.COMPONENT, customName);
        GlassDye.save(output, glassDye);
        FrameWood.save(output, frameWood);
        return output.tag();
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
