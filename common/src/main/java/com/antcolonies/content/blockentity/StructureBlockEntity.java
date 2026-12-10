package com.antcolonies.content.blockentity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.antcolonies.colony.breeding.QueenRearing;
import com.antcolonies.colony.expedition.Expedition;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ForagingMode;
import com.antcolonies.colony.network.ConnectorNetwork;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.ComparatorSource;
import com.antcolonies.content.block.ExpeditionSiteBlock;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.content.block.StructureBlock;
import com.antcolonies.content.block.TerrariumBlock;
import com.antcolonies.colony.model.ColonyStatus;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.content.item.SpeciesUpgrade;
import com.antcolonies.content.item.UpgradeItem;
import com.antcolonies.content.menu.StructureMenu;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.SpeciesOutput;
import com.antcolonies.colony.upgrade.SpeciesUpgradeKind;
import com.antcolonies.colony.upgrade.UpgradeType;
import com.antcolonies.port.Menus;
import com.antcolonies.port.ItemData;
import com.antcolonies.port.PortBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import com.antcolonies.port.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/** Any colony chamber: its slots, upgrades and settings. Its Terrarium's colony does the simulating and tells it the results. */
public class StructureBlockEntity extends PortBlockEntity implements Menus.ClientSideData, ItemComponents, WorldlyContainer, MenuProvider, ComparatorSource, GlassDye.Holder, FrameWood.Holder {
    @Override
    public int comparatorSignal() {
        return kind.job().any() ? ComparatorSource.fill(assigned, capacityShown) : slotFill();
    }

    /** How full the open slots are: vanilla's reading counts locked Storage slots too and would never reach a full signal. */
    private int slotFill() {
        int open = Math.min(unlockedSlots(), getContainerSize());
        if (open <= 0) {
            return 0;
        }
        float fill = 0;
        for (int slot = 0; slot < open; slot++) {
            ItemStack stack = getItem(slot);
            if (!stack.isEmpty()) {
                fill += (float) stack.getCount() / getMaxStackSize(stack);
            }
        }
        // Mth.lerpDiscrete(fill / open, 0, 15) of the newer game.
        return Mth.floor(fill / open * 14) + (fill > 0 ? 1 : 0);
    }

    /** A structure not linked by any Terrarium for this long counts as disconnected. */
    private static final int LINK_TIMEOUT = 400;
    public static final int DATA_ASSIGNED = 0;
    public static final int DATA_REQUESTED = 1;
    public static final int DATA_CAPACITY = 2;
    public static final int DATA_STATUS = 3;
    public static final int DATA_RATE = 4;
    public static final int DATA_PROGRESS = 5;
    public static final int DATA_REARING = 6;
    public static final int DATA_REARING_STATUS = 7;
    public static final int DATA_COLONY_STATUS = 8;
    public static final int DATA_LINKED = 9;
    public static final int DATA_UNLOCKED = 10;
    public static final int DATA_CONTESTED = 11;
    /** A bit per upgrade slot whose upgrade can't come out now (canRemoveUpgrade). */
    public static final int DATA_UPGRADES_HELD = 12;
    /** Job sites: the Foraging Site's mode, whether the site is turned on, and its priority (0 low, 1 normal, 2 high). */
    public static final int DATA_MODE = 13;
    public static final int DATA_ENABLED = 14;
    public static final int DATA_PRIORITY = 15;
    /** Colony Connectors: their settings, what they moved (food and items per minute, times 10) and why (ConnectorNote ids). */
    public static final int DATA_CHANNEL = 16;
    public static final int DATA_FOOD_MODE = 17;
    public static final int DATA_RESERVE = 18;
    public static final int DATA_TARGET = 19;
    public static final int DATA_FOOD_PACKAGE = 20;
    public static final int DATA_ITEM_MODE = 21;
    public static final int DATA_FOOD_IN = 22;
    public static final int DATA_FOOD_OUT = 23;
    public static final int DATA_ITEMS_OUT = 24;
    public static final int DATA_MEMBERS = 25;
    /** Queen Chambers, what the sample in the slot does: a CrossState, the hybrid's chance in thousandths, the too-low trait average times 10. */
    public static final int DATA_CROSS = 26;
    public static final int DATA_CROSS_CHANCE = 27;
    public static final int DATA_CROSS_LEVEL = 28;
    public static final int DATA_ITEM_PACKAGE = 29;
    public static final int DATA_INTERVAL = 30;
    public static final int DATA_FILTER_MODE = 31;
    public static final int DATA_ORDER = 32;
    public static final int DATA_FOOD_NOTE = 33;
    public static final int DATA_ITEM_NOTE = 34;
    public static final int DATA_ITEMS_IN = 35;
    /** A connector's reach in blocks (ConnectorNetwork.ANY_DISTANCE for no end). */
    public static final int DATA_REACH = 36;
    /** The first of a connector's nine stock amounts, one per filter slot. */
    public static final int DATA_STOCK = 37;
    public static final int DATA_COUNT = DATA_STOCK + ConnectorSettings.FILTER_SLOTS;

    /** Job site priorities: the colony hands out its workers to higher ones first. */
    public static final int PRIORITY_LOW = 0;
    public static final int PRIORITY_NORMAL = 1;
    public static final int PRIORITY_HIGH = 2;

    private final StructureKind kind;
    private NonNullList<ItemStack> items;
    private final SimpleContainer upgrades;
    /** Ants the player wants here; -1 for as many as it can take. */
    private int requested = -1;
    /** The Formicarium whose colony this chamber belongs to (saved): it stays its own while that one exists and reaches it. */
    private @Nullable BlockPos terrarium;
    /** When its colony last worked it; "long ago" (not Long.MIN_VALUE, so "now - then" can't overflow) while it doesn't. */
    private long linkedAt = NEVER;
    private static final long NEVER = Long.MIN_VALUE / 2;
    /** False for a chamber loaded from a save made before chambers kept their Formicarium: it is free, but joins carefully. */
    private boolean settled = true;
    /** Its glass's dye colour, null for clear; its own, whatever colony it is in. */
    private @Nullable DyeColor glassDye;
    /** The wood of the frame; null is oak. */
    private @Nullable FrameWood frameWood;
    private int colonyStatus;
    private int assigned;
    private int capacityShown;
    private int siteStatus;
    private double rate;
    private double progress;
    /** When a Terrarium last found this chamber exactly as near to another colony (it then joins neither). */
    private long contestedAt = Long.MIN_VALUE / 2;
    private double rearingProgress;
    private int rearingStatus;
    /** Finds waiting to be paid out in processed form (Processing upgrades). */
    private final Map<SpeciesOutput, Double> processingCredit = new HashMap<>();
    /** The colony species (and former species) the credit was last checked against; null since loading. */
    private @Nullable String creditCheckedFor;
    private boolean syncPending;
    /** Most ticks a change waits before it goes to clients. */
    private static final int SYNC_TICKS = 10;
    private int queensRaised;
    /** An ordinary Foraging Site's mode (what its workers look for). */
    private ForagingMode mode = ForagingMode.BALANCED;
    /** A job site turned off in the Jobs page takes no ants (like a redstone signal). */
    private boolean enabled = true;
    private int priority = PRIORITY_NORMAL;
    /** A Colony Connector's settings (null for every other chamber). */
    private final @Nullable ConnectorSettings connector;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int id) {
            return switch (id) {
                case DATA_ASSIGNED -> assigned;
                case DATA_REQUESTED -> requested;
                case DATA_CAPACITY -> capacity();
                case DATA_STATUS -> siteStatus;
                case DATA_RATE -> (int) Math.min(Integer.MAX_VALUE, Math.round(rate * 10_000));
                case DATA_PROGRESS -> (int) Math.round(Mth.clamp(progress, 0, 1) * 1000);
                case DATA_REARING -> (int) rearingProgress;
                case DATA_REARING_STATUS -> rearingStatus;
                case DATA_COLONY_STATUS -> colonyStatus;
                case DATA_LINKED -> isLinked() ? 1 : 0;
                case DATA_UNLOCKED -> unlockedSlots();
                case DATA_CONTESTED -> isContested() ? 1 : 0;
                case DATA_UPGRADES_HELD -> upgradesHeld();
                case DATA_MODE -> mode.ordinal();
                case DATA_ENABLED -> enabled ? 1 : 0;
                case DATA_PRIORITY -> priority;
                case DATA_CHANNEL -> connector == null ? 0 : connector.channel;
                case DATA_FOOD_MODE -> connector == null ? 0 : connector.foodMode;
                case DATA_RESERVE -> connector == null ? 0 : connector.reserve;
                case DATA_TARGET -> connector == null ? 0 : connector.target;
                case DATA_FOOD_PACKAGE -> connector == null ? 0 : connector.foodPackage;
                case DATA_ITEM_MODE -> connector == null ? 0 : connector.itemMode;
                case DATA_FOOD_IN -> connector == null ? 0 : (int) Math.round(connector.foodIn * 10);
                case DATA_FOOD_OUT -> connector == null ? 0 : (int) Math.round(connector.foodOut * 10);
                case DATA_ITEMS_OUT -> connector == null ? 0 : (int) Math.round(connector.itemsOut * 10);
                case DATA_MEMBERS -> connector == null ? 0 : connector.members;
                case DATA_CROSS -> cross().state().ordinal();
                case DATA_CROSS_CHANCE -> (int) Math.round(cross().chance() * 1000);
                case DATA_CROSS_LEVEL -> (int) Math.round(cross().level() * 10);
                case DATA_ITEM_PACKAGE -> connector == null ? 0 : connector.itemPackage;
                case DATA_INTERVAL -> connector == null ? 0 : connector.interval;
                case DATA_FILTER_MODE -> connector == null ? 0 : connector.filterMode;
                case DATA_ORDER -> connector == null ? 0 : connector.order;
                case DATA_FOOD_NOTE -> connector == null ? 0 : connector.foodNote.ordinal();
                case DATA_ITEM_NOTE -> connector == null ? 0 : connector.itemNote.ordinal();
                case DATA_ITEMS_IN -> connector == null ? 0 : (int) Math.round(connector.itemsIn * 10);
                // An open connector (from before owners) links only within the config's range, whatever its upgrades.
                case DATA_REACH -> connector == null ? 0 : connector.open ? AntConfig.get(AntConfig.CONNECTOR_RANGE)
                        : ConnectorNetwork.reach(StructureBlockEntity.this);
                default -> connector != null && id >= DATA_STOCK && id < DATA_COUNT ? connector.stock[id - DATA_STOCK] : 0;
            };
        }

        @Override
        public void set(int id, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    /** The client's animation state (NestVisuals, while its colony is upright); untyped so the server never loads client classes. */
    public @Nullable Object clientVisuals;

    public StructureBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STRUCTURE.get(), pos, state);
        this.kind = state.getBlock() instanceof StructureBlock block ? block.structureKind() : StructureKind.STORAGE;
        this.items = NonNullList.withSize(kind.slots(), ItemStack.EMPTY);
        this.connector = kind == StructureKind.COLONY_CONNECTOR ? new ConnectorSettings() : null;
        this.upgrades = new SimpleContainer(kind.upgradeSlots()) {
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
                StructureBlockEntity.this.setChanged();
                contentsChanged();
                // A Range Upgrade changes how far a connector reaches: the network learns it at once.
                if (connector != null) {
                    connectorChanged();
                }
            }
        };
    }

    public StructureKind kind() {
        return kind;
    }

    public SimpleContainer upgrades() {
        return upgrades;
    }

    public ContainerData data() {
        return data;
    }

    // --- Upgrades ---

    public boolean acceptsUpgrade(ItemStack stack) {
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return kind.allows(upgrade.type());
        }
        return stack.is(ModItems.SPECIES_UPGRADE.get()) && kind.takesSpeciesUpgrades() && ItemData.has(stack, ModDataComponents.SPECIES_UPGRADE.get());
    }

    public int upgradeTier(UpgradeType type) {
        if (!kind.allows(type)) {
            return 0;
        }
        int sum = 0;
        for (int slot = 0; slot < upgrades.getContainerSize(); slot++) {
            if (upgrades.getItem(slot).getItem() instanceof UpgradeItem upgrade && upgrade.type() == type) {
                sum += upgrade.tier();
            }
        }
        return sum;
    }

    public int speciesUpgradeTier(ResourceLocation species, SpeciesUpgradeKind upgradeKind) {
        if (!kind.takesSpeciesUpgrades()) {
            return 0;
        }
        int sum = 0;
        for (int slot = 0; slot < upgrades.getContainerSize(); slot++) {
            SpeciesUpgrade upgrade = ItemData.get(upgrades.getItem(slot), ModDataComponents.SPECIES_UPGRADE.get());
            if (upgrade != null && upgrade.kind() == upgradeKind && upgrade.species().equals(species)) {
                sum += upgrade.tier();
            }
        }
        return sum;
    }

    // --- Jobs ---

    /** Ants this site takes at most. */
    public int capacity() {
        if (!kind.job().any()) {
            return 0;
        }
        return AntConfig.get(AntConfig.SITE_BASE_CAPACITY) + AntConfig.get(AntConfig.SITE_CAPACITY_PER_UPGRADE) * upgradeTier(UpgradeType.POPULATION);
    }

    public int requested() {
        return requested;
    }

    public void setRequested(int requested) {
        this.requested = requested < 0 ? -1 : Math.min(requested, capacity());
        setChanged();
    }

    public int assigned() {
        return assigned;
    }

    public double rate() {
        return rate;
    }

    public double progress() {
        return progress;
    }

    public void setProgress(double progress) {
        double now = Math.max(0, progress);
        if (now != this.progress) {
            this.progress = now;
            markUnsaved();
        }
    }

    /** The chunk is saved with this block's new numbers, but no neighbour is told: nothing a comparator reads changed. */
    private void markUnsaved() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public double addProcessingCredit(SpeciesOutput output, double amount) {
        return processingCredit.merge(output, amount, Double::sum);
    }

    public double processingCredit(SpeciesOutput output) {
        return processingCredit.getOrDefault(output, 0.0);
    }

    /** Drops credit for finds the colony can no longer make: after loading (the data may have changed) and when its species changes. */
    private void checkProcessingCredit(ServerLevel level) {
        BlockPos home = terrarium();
        if (processingCredit.isEmpty() || home == null || !level.isLoaded(home)
                || !(level.getBlockEntity(home) instanceof TerrariumBlockEntity terrarium)) {
            return;
        }
        Colony colony = terrarium.colony();
        String species = colony.species() + "/" + colony.formerSpecies();
        if (species.equals(creditCheckedFor)) {
            return;
        }
        creditCheckedFor = species;
        // Every find either species could make here: its own outputs and its expedition finds.
        Set<SpeciesOutput> current = new HashSet<>();
        for (ResourceLocation id : Arrays.asList(colony.species(), colony.formerSpecies())) {
            AntSpecies made = ModRegistries.species(level.registryAccess(), id);
            if (made == null) {
                continue;
            }
            current.addAll(made.production().outputs());
            for (Expedition expedition : Expedition.all(level.registryAccess())) {
                current.addAll(expedition.outputsFor(id));
            }
        }
        if (processingCredit.keySet().retainAll(current)) {
            setChanged();
        }
    }

    /** The colony's step tells the site what it got. */
    public void setAssignment(int assigned, int capacity, int status, double rate) {
        boolean visible = this.assigned != assigned || this.siteStatus != status;
        // The comparator reads the ants against the capacity: only a change there is told to the neighbours.
        boolean signal = this.assigned != assigned || this.capacityShown != capacity;
        boolean changed = visible || signal || this.rate != rate;
        this.assigned = assigned;
        this.capacityShown = capacity;
        this.siteStatus = status;
        this.rate = rate;
        if (visible) {
            contentsChanged();
        }
        if (signal) {
            setChanged();
        } else if (changed) {
            markUnsaved();
        }
        // A Nether or End Foraging Site's portal glows while ants are out on expeditions through it.
        if (kind.expedition() && level != null && getBlockState().hasProperty(ExpeditionSiteBlock.ACTIVE)) {
            boolean active = assigned > 0;
            if (getBlockState().getValue(ExpeditionSiteBlock.ACTIVE) != active) {
                level.setBlock(worldPosition, getBlockState().setValue(ExpeditionSiteBlock.ACTIVE, active),
                        Block.UPDATE_CLIENTS);
            }
        }
    }

    public int siteStatus() {
        return siteStatus;
    }

    public ForagingMode mode() {
        return kind == StructureKind.FORAGING_SITE ? mode : ForagingMode.BALANCED;
    }

    public void setMode(ForagingMode mode) {
        this.mode = mode;
        setChanged();
        contentsChanged();
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        setChanged();
        contentsChanged();
    }

    public int priority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = Mth.clamp(priority, PRIORITY_LOW, PRIORITY_HIGH);
        setChanged();
        contentsChanged();
    }

    public @Nullable ConnectorSettings connector() {
        return connector;
    }

    // --- The link to a colony ---

    public void linkTo(BlockPos terrarium, int colonyStatus) {
        // The scan that took it already set its Formicarium: clients learn of the link only if it was not linked before.
        boolean changed = !terrarium.equals(this.terrarium) || !isLinked();
        this.terrarium = terrarium.immutable();
        settled = true;
        this.colonyStatus = colonyStatus;
        if (level != null) {
            linkedAt = level.getGameTime();
        }
        if (changed) {
            contentsChanged();
        }
    }

    public boolean isLinked() {
        if (level != null && level.isClientSide()) {
            // A client knows only the last sync, so it must not time the link out itself: its screens would forget the colony.
            return clientLinked();
        }
        return terrarium != null && level != null && level.getGameTime() - linkedAt < LINK_TIMEOUT;
    }

    public @Nullable BlockPos terrarium() {
        return isLinked() ? terrarium : null;
    }

    /** The Formicarium it belongs to, worked by it lately or not (while that one is unloaded, say). */
    public @Nullable BlockPos home() {
        return terrarium;
    }

    public boolean settled() {
        return settled;
    }

    /** Its Formicarium's scan takes it: from now on no other colony does, until it lets go or is gone. */
    public void joinColony(BlockPos home) {
        if (!home.equals(terrarium) || !settled) {
            terrarium = home.immutable();
            settled = true;
            setChanged();
        }
    }

    /** Leaves the colony of the Formicarium at {@code home}, if it is in it: free for any. */
    public void leaveColony(BlockPos home) {
        if (home.equals(terrarium)) {
            terrarium = null;
            setChanged();
            lapse();
        }
    }

    /** No colony works it any more: no ants, and a glass case again, whatever its colony was. */
    private void lapse() {
        linkedAt = NEVER;
        assigned = 0;
        contentsChanged();
        if (level != null && ColonyPartBlock.upright(getBlockState())) {
            level.setBlock(worldPosition, getBlockState().setValue(ColonyPartBlock.UPRIGHT, false), Block.UPDATE_CLIENTS);
        }
    }

    public int colonyStatus() {
        return colonyStatus;
    }

    public void markContested() {
        if (level != null) {
            boolean was = isContested();
            contestedAt = level.getGameTime();
            if (!was) {
                contentsChanged();
            }
        }
    }

    public boolean isContested() {
        return level != null && level.getGameTime() - contestedAt < LINK_TIMEOUT && !isLinked();
    }

    // --- Queen Chamber ---

    public double rearingProgress() {
        return rearingProgress;
    }

    public void setRearing(double progress, int status) {
        this.rearingProgress = progress;
        this.rearingStatus = status;
        setChanged();
    }

    public int rearingStatus() {
        return rearingStatus;
    }

    /** What the next Genetic Sample in this Queen Chamber would do to the next Queen it raises. */
    public QueenRearing.Cross cross() {
        if (kind == StructureKind.QUEEN_CHAMBER && level != null && terrarium() != null
                && level.getBlockEntity(terrarium()) instanceof TerrariumBlockEntity home) {
            int slot = QueenRearing.nextSampleSlot(this);
            return QueenRearing.cross(level.registryAccess(), home.colony().species(), home.colony().queen(),
                    slot < 0 ? null : QueenRearing.sampleOf(getItem(slot)));
        }
        return QueenRearing.NO_CROSS;
    }

    public void onQueenRaised() {
        queensRaised++;
        contentsChanged();
    }

    public int queensRaised() {
        return queensRaised;
    }

    // --- Storage ---

    public static final int STORAGE_BASE_SLOTS = 18;

    public int unlockedSlots() {
        return kind != StructureKind.STORAGE ? kind.slots() : storageSlots(upgradeTier(UpgradeType.STORAGE));
    }

    public static int storageSlots(int tier) {
        return Math.min(StructureKind.STORAGE.slots(), STORAGE_BASE_SLOTS + AntConfig.get(AntConfig.STORAGE_SLOTS_PER_UPGRADE) * tier);
    }

    /** How many of an item one slot holds: a Storage's slots hold a stack more per Storage Upgrade tier. */
    public int slotLimit(ItemStack stack) {
        if (kind == StructureKind.COLONY_CONNECTOR) {
            return 1; // a filter names an item; one is enough
        }
        return kind == StructureKind.STORAGE ? slotLimit(stack, upgradeTier(UpgradeType.STORAGE)) : Math.max(1, stack.getMaxStackSize());
    }

    private static int slotLimit(ItemStack stack, int storageTier) {
        return compacted(stack, 1 + storageTier);
    }

    /** A compacting slot of {@code stacks} stacks: an item that does not stack (a damaged sword) still goes one to a slot. */
    public static int compacted(ItemStack stack, int stacks) {
        int max = Math.max(1, stack.getMaxStackSize());
        return max == 1 ? 1 : max * Math.max(1, stacks);
    }

    /** Whether this upgrade can come out: a Storage Upgrade can't while the Storage holds more than it would without it. */
    public boolean canRemoveUpgrade(int upgradeSlot) {
        if (kind != StructureKind.STORAGE || !(upgrades.getItem(upgradeSlot).getItem() instanceof UpgradeItem upgrade)
                || upgrade.type() != UpgradeType.STORAGE) {
            return true;
        }
        int tierWithout = upgradeTier(UpgradeType.STORAGE) - upgrade.tier();
        int slotsWithout = storageSlots(tierWithout);
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            if (!stack.isEmpty() && (slot >= slotsWithout || stack.getCount() > slotLimit(stack, tierWithout))) {
                return false;
            }
        }
        return true;
    }

    private int upgradesHeld() {
        int held = 0;
        for (int slot = 0; slot < upgrades.getContainerSize(); slot++) {
            if (!canRemoveUpgrade(slot)) {
                held |= 1 << slot;
            }
        }
        return held;
    }

    /** One saved slot: the item (as a single) and how many. */
    public record StoredSlot(int slot, ItemStack item, int count) {
        public static final Codec<StoredSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("slot").forGetter(StoredSlot::slot),
                ItemStack.CODEC.fieldOf("item").forGetter(StoredSlot::item),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(StoredSlot::count)
        ).apply(i, StoredSlot::new));
    }

    /** Hoppers, pipes and the screen ask this: a compacting Storage takes more than a stack per slot. */
    public int getMaxStackSize(ItemStack stack) {
        return slotLimit(stack);
    }

    @Override
    public int getMaxStackSize() {
        return kind == StructureKind.STORAGE ? 64 * (1 + upgradeTier(UpgradeType.STORAGE)) : WorldlyContainer.super.getMaxStackSize();
    }

    /** Sets a slot without the change notice (bulk inserts call {@link #contentsChanged()} once). */
    public void setItemQuietly(int slot, ItemStack stack) {
        items.set(slot, stack);
    }

    /** Clients will get the change (the Storage's heap, a site's ants) at the next sync. */
    public void contentsChanged() {
        syncPending = true;
        heapStale = true;
    }

    /** A Storage's stack changed in place (a shift-click that moved part of it): its heap and item count change too. */
    @Override
    public void setChanged() {
        super.setChanged();
        if (kind == StructureKind.STORAGE) {
            contentsChanged();
        }
    }

    // --- The Storage's heap ---

    /** Kinds of item clients are told of, biggest first: the heap on a Storage shows five. */
    public static final int HEAP_KINDS = 5;
    /** A Storage holding more than this many items can't be broken by a player: they take the items out first. */
    public static final int MAX_ITEMS_TO_BREAK = 128;

    /** One kind of item on the heap: the item (as a single) and how many the Storage holds. */
    private record HeapItem(ItemStack item, int count) {
        static final Codec<HeapItem> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(HeapItem::item),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(HeapItem::count)
        ).apply(i, HeapItem::new));
    }

    /** On the server, counted again when the contents change; on a client, the last sync's. */
    private List<ItemStack> heap = List.of();
    private boolean heapStale = true;
    /** On a client: the number of items the Storage holds, as last synced. */
    private int syncedItems;

    /** The kinds of item a Storage holds most of, biggest first; each stack's count is that item's total. */
    public List<ItemStack> storageHeap() {
        if (!clientSide() && heapStale) {
            heap = countHeap();
            heapStale = false;
        }
        return heap;
    }

    /** How many items the Storage holds, locked slots too: all of it drops (a client knows the number of the last sync). */
    public int storedItems() {
        if (clientSide()) {
            return syncedItems;
        }
        int total = 0;
        for (ItemStack stack : items) {
            total += stack.getCount();
        }
        return total;
    }

    /** A Storage too full to break: its items would spill by the thousand. */
    public boolean tooFullToBreak() {
        return kind == StructureKind.STORAGE && storedItems() > MAX_ITEMS_TO_BREAK;
    }

    private boolean clientSide() {
        return level != null && level.isClientSide();
    }

    private List<ItemStack> countHeap() {
        if (kind != StructureKind.STORAGE) {
            return List.of();
        }
        // In slot order, so equal piles keep their places.
        Map<Item, ItemStack> totals = new LinkedHashMap<>();
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                totals.merge(stack.getItem(), stack.copy(), (total, more) -> total.copyWithCount(total.getCount() + more.getCount()));
            }
        }
        return totals.values().stream().sorted(Comparator.comparingInt(ItemStack::getCount).reversed()).limit(HEAP_KINDS).toList();
    }

    // --- Ticking: syncing, automation, losing the link ---

    public static void serverTick(Level level, BlockPos pos, BlockState state, StructureBlockEntity be) {
        long time = level.getGameTime();
        be.returnHeldItems();
        // Not worked for a while: it keeps its Formicarium (only unloaded, perhaps), but has no ants now.
        if (be.linkedAt != NEVER && time - be.linkedAt >= LINK_TIMEOUT) {
            be.lapse();
        }
        // Its Formicarium is gone: it is free.
        if (be.terrarium != null && Math.floorMod(time + pos.asLong(), 20) == 0 && level.isLoaded(be.terrarium)
                && !(level.getBlockState(be.terrarium).getBlock() instanceof TerrariumBlock)) {
            be.leaveColony(be.terrarium);
        }
        if ((time + pos.asLong()) % 20 == 0 && level instanceof ServerLevel serverLevel) {
            // A redstone signal pauses a Storage's automation, as it pauses a job site.
            if (be.kind == StructureKind.STORAGE && be.upgradeTier(UpgradeType.AUTOMATION) > 0 && !level.hasNeighborSignal(pos)) {
                be.pushOut(serverLevel, pos);
            }
            be.checkProcessingCredit(serverLevel);
        }
        if (be.syncPending && syncDue(time, pos)) {
            be.syncPending = false;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /** Whether a chamber's waiting change goes to clients now: on a tick of its own place, so a colony's chambers don't all sync at once. */
    public static boolean syncDue(long time, BlockPos pos) {
        return (time + TerrariumBlockEntity.phase(pos, SYNC_TICKS)) % SYNC_TICKS == 0;
    }

    /** Items each Automation Upgrade tier pushes out a second. */
    private static final int PUSHED_PER_TIER = 16;
    /** Automation fills the container under the Storage first, then those beside it, then the one above. */
    private static final Direction[] PUSH_ORDER = {Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP};

    /** Automation: a Storage empties into the containers around it, never into a colony's own blocks. */
    private void pushOut(ServerLevel level, BlockPos pos) {
        int budget = PUSHED_PER_TIER * upgradeTier(UpgradeType.AUTOMATION);
        for (Direction side : PUSH_ORDER) {
            if (budget <= 0) {
                return;
            }
            BlockPos next = pos.relative(side);
            if (ColonyPartBlock.joins(level.getBlockState(next))) {
                continue;
            }
            BlockEntity neighbour = level.getBlockEntity(next);
            IItemHandler target = neighbour == null ? null : neighbour.getCapability(ForgeCapabilities.ITEM_HANDLER, side.getOpposite()).orElse(null);
            if (target == null && neighbour == null && level.getBlockState(next).getBlock() instanceof WorldlyContainerHolder holder) {
                // A block that is a container without a block entity, such as the composter.
                target = new SidedInvWrapper(holder.getContainer(level.getBlockState(next), level, next), side.getOpposite());
            }
            if (target != null) {
                budget = pushInto(target, budget);
            }
        }
    }

    /** Moves up to {@code budget} items into one container; returns what is left of the budget. */
    private int pushInto(IItemHandler target, int budget) {
        for (int slot = 0; slot < unlockedSlots() && budget > 0; slot++) {
            ItemStack stack = items.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            int moving = Math.min(budget, stack.getCount());
            ItemStack left = ItemHandlerHelper.insertItem(target, stack.copyWithCount(moving), false);
            int inserted = moving - left.getCount();
            if (inserted > 0) {
                stack.shrink(inserted);
                budget -= inserted;
                setChanged();
                contentsChanged();
            }
        }
        return budget;
    }

    // --- Capabilities ---

    /** A Colony Connector's slots only name items: it has no items to give or take. */
    private final SidedCaps<IItemHandler> itemCaps = new SidedCaps<>(side -> kind() == StructureKind.COLONY_CONNECTOR ? null : new StorageItems(this, side));

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
        return capability == ForgeCapabilities.ITEM_HANDLER ? itemCaps.get(side).cast() : super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCaps.invalidate();
    }

    /** Hoppers and pipes by the slot rules; a compacting Storage takes more than a stack per slot (1.20.1's wrapper stops at one). */
    private static final class StorageItems extends SidedInvWrapper {
        private final StructureBlockEntity structure;

        StorageItems(StructureBlockEntity structure, @Nullable Direction side) {
            // A mod that gives no face gets the same rules: every face has the same ones.
            super(structure, side == null ? Direction.UP : side);
            this.structure = structure;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            int index = getSlot(structure, slot, side);
            if (index == -1 || !structure.canPlaceItemThroughFace(index, stack, side) || !structure.canPlaceItem(index, stack)) {
                return stack;
            }
            ItemStack held = structure.getItem(index);
            if (!held.isEmpty() && !ItemHandlerHelper.canItemStacksStack(held, stack)) {
                return stack;
            }
            int moved = Math.min(stack.getCount(), structure.slotLimit(stack) - held.getCount());
            if (moved <= 0) {
                return stack;
            }
            if (!simulate) {
                structure.setItem(index, stack.copyWithCount(held.getCount() + moved));
            }
            return moved == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - moved);
        }
    }

    // --- Container ---

    @Override
    public int getContainerSize() {
        // A connector's filter marks are no items: to anything that walks it as a container it has no slots.
        return connector != null ? 0 : items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        if (connector != null) {
            return ItemStack.EMPTY; // filter marks are not items to take
        }
        ItemStack removed = ContainerHelper.removeItem(items, slot, count);
        if (!removed.isEmpty()) {
            setChanged();
            contentsChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return connector != null ? ItemStack.EMPTY : ContainerHelper.takeItem(items, slot);
    }

    /** Never more than the slot takes, but a slot already over its limit (an old save) may be set back to what it held. */
    @Override
    public void setItem(int slot, ItemStack stack) {
        ItemStack held = getItem(slot);
        int keep = ItemStack.isSameItemSameTags(held, stack) ? held.getCount() : 0;
        items.set(slot, stack);
        int limit = Math.max(getMaxStackSize(stack), keep);
        if (stack.getCount() > limit) {
            stack.setCount(limit);
        }
        setChanged();
        contentsChanged();
    }

    /** Inside a pipe's transaction (perhaps only simulated) the slot just changes: NeoForge marks it changed once on commit. */
    public void setItem(int slot, ItemStack stack, boolean insideTransaction) {
        if (insideTransaction) {
            items.set(slot, stack);
        } else {
            setItem(slot, stack);
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (kind) {
            case STORAGE, FORAGING_SITE, NETHER_FORAGING_SITE, END_FORAGING_SITE, LIQUID_CHAMBER, HUNTING_GROUND, HARVESTING_SITE ->
                    slot < unlockedSlots();

            case QUEEN_CHAMBER -> slot < StructureKind.QUEEN_CHAMBER_MATERIALS
                    && QueenRearing.isMaterial(level == null ? null : level.registryAccess(), colonySpecies(), stack)
                    || slot == StructureKind.QUEEN_CHAMBER_TUBE && stack.is(ModItems.TEST_TUBE.get())
                    || StructureKind.isQueenChamberSample(slot) && stack.is(ModItems.GENETIC_SAMPLE.get());
            default -> false;
        };
    }

    /** The species of this chamber's colony, or null while it has none (or its Formicarium isn't loaded). */
    private @Nullable AntSpecies colonySpecies() {
        if (level == null || terrarium == null || !level.isLoaded(terrarium)
                || !(level.getBlockEntity(terrarium) instanceof TerrariumBlockEntity home)) {
            return null;
        }
        return ModRegistries.species(level.registryAccess(), home.colony().species());
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    private static final int[] NO_SLOTS = {};
    /** The slots pipes reach, kept while their number stays the same (pipes ask for every slot they touch). */
    private int[] faceSlots = NO_SLOTS;

    @Override
    public int[] getSlotsForFace(Direction side) {
        int count = switch (kind) {
            // A Storage's locked slots (a lowered config) can still be emptied: their items count against breaking it.
            case STORAGE, QUEEN_CHAMBER -> items.size();
            case FORAGING_SITE, NETHER_FORAGING_SITE, END_FORAGING_SITE, LIQUID_CHAMBER, HUNTING_GROUND, HARVESTING_SITE -> unlockedSlots();
            default -> 0;
        };
        if (faceSlots.length != count) {
            faceSlots = range(0, count);
        }
        return faceSlots;
    }

    private static int[] range(int from, int to) {
        int[] slots = new int[Math.max(0, to - from)];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = from + i;
        }
        return slots;
    }

    /** Hoppers and pipes may feed Queen Chambers; stores (Storage, a Foraging Site's) are only emptied. */
    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return !kind.stores() && slot != StructureKind.QUEEN_CHAMBER_OUTPUT && canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        // A material slot gives up what is no material: the empty bottle a honey bottle left behind.
        return kind.stores() || kind == StructureKind.QUEEN_CHAMBER
                && (slot == StructureKind.QUEEN_CHAMBER_OUTPUT || slot < StructureKind.QUEEN_CHAMBER_MATERIALS && !canPlaceItem(slot, stack));
    }

    // --- Menu ---

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new StructureMenu(containerId, inventory, this);
    }

    /** Its place, for the client's screen: written on every opening (a spectator's and a machine's too). */
    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(worldPosition);
    }

    /** The Storage's renderer draws its heap from this box. */
    public AABB getRenderBox() {
        return new AABB(worldPosition).inflate(0.5);
    }

    // --- Breaking ---

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (connector != null) {
            returnHeldItems();
            // A connector's filter only names items: there is nothing in it to drop.
            items.clear();
        }
        if (level != null && !level.isClientSide()) {
            dropInStacks(level, pos);
        }
        super.preRemoveSideEffects(pos, state);
        if (level != null) {
            Containers.dropContents(level, pos, items);
            Containers.dropContents(level, pos, upgrades);
            if (connector != null && level instanceof ServerLevel serverLevel) {
                ConnectorNetwork.unregister(serverLevel, pos);
            }
        }
    }

    /**
     * Moves what a slot holds over its limit (a save from before one unstackable item per slot, a lost Storage Upgrade)
     * into empty slots, open ones first; what finds no room stays where it is.
     */
    private void spreadOverfull() {
        if (!kind.stores()) {
            return;
        }
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            int limit = slotLimit(stack);
            for (int target = 0; target < items.size() && stack.getCount() > limit; target++) {
                if (items.get(target).isEmpty()) {
                    items.set(target, stack.split(Math.min(limit, stack.getCount() - limit)));
                }
            }
        }
    }

    /**
     * Drops the slots in whole stacks, never more than the item stacks to: a compacted slot spills as few item entities
     * as it can, and none holds two of an item that does not stack.
     */
    private void dropInStacks(Level level, BlockPos pos) {
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            while (!stack.isEmpty()) {
                ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        stack.split(Math.max(1, stack.getMaxStackSize())));
                level.addFreshEntity(entity);
            }
            items.set(slot, ItemStack.EMPTY);
        }
    }

    /** A Colony Connector joins its channel's network when it loads (the network remembers it while unloaded too). */
    @Override
    public void onLoad() {
        super.onLoad();
        if (connector != null && level instanceof ServerLevel serverLevel) {
            ConnectorNetwork.register(serverLevel, worldPosition, connector, ConnectorNetwork.rangeTiers(this));
        }
    }

    /** A connector saved before its filter became marks holds real items: they drop once, and a mark of each stays. */
    private void returnHeldItems() {
        if (connector == null || !connector.heldItems || level == null || level.isClientSide()) {
            return;
        }
        connector.heldItems = false;
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack held = items.get(slot);
            if (!held.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(), held.copy());
                items.set(slot, held.copyWithCount(1));
            }
        }
        setChanged();
    }

    /** Names an item in a connector's filter slot (an empty stack clears it): a mark, no item is used up. */
    public void setFilter(int slot, ItemStack stack) {
        if (connector == null || slot < 0 || slot >= items.size()) {
            return;
        }
        ItemStack mark = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        // The stock to keep belongs to the item: another item starts without one.
        if (!ItemStack.isSameItemSameTags(items.get(slot), mark)) {
            connector.stock[slot] = 0;
        }
        items.set(slot, mark);
        connectorChanged();
    }

    public void connectorChanged() {
        if (connector != null && level instanceof ServerLevel serverLevel) {
            ConnectorNetwork.register(serverLevel, worldPosition, connector, ConnectorNetwork.rangeTiers(this));
        }
        setChanged();
        contentsChanged();
    }

    /**
     * Makes a player the owner of a Colony Connector that has none (placing it, or its screen's Claim button); a machine
     * acting as a player and a spectator never own one. True if it became theirs.
     */
    public boolean claim(Player player) {
        if (connector == null || connector.owner != null || player instanceof FakePlayer || player.isSpectator()
                || !(level instanceof ServerLevel)) {
            return false;
        }
        connector.claim(player.getUUID(), player.getGameProfile().getName());
        connectorChanged();
        return true;
    }

    /** A Colony Connector belongs to the player who places it; one a machine placed trades with none until a player claims it. */
    public void placedBy(Player player) {
        if (player instanceof FakePlayer) {
            if (connector != null && connector.owner == null && connector.open && level instanceof ServerLevel) {
                connector.open = false;
                connectorChanged();
            }
            return;
        }
        claim(player);
    }

    // --- Saving and syncing ---

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // A client's sync has the heap, not the slots: an open screen's menu sends the slots it shows.
        boolean synced = input.getBooleanOr("synced", false);
        if (!synced) {
            items = NonNullList.withSize(kind.slots(), ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input.tag(), items); // saves from before compacting Storage
            for (StoredSlot stored : input.listOrEmpty("stored", StoredSlot.CODEC)) {
                if (stored.slot() >= 0 && stored.slot() < items.size()) {
                    items.set(stored.slot(), stored.item().copyWithCount(stored.count()));
                }
            }
        }
        heap = input.read("heap", HeapItem.CODEC.listOf()).orElse(List.of()).stream()
                .map(kept -> kept.item().copyWithCount(kept.count())).toList();
        heapStale = !synced;
        syncedItems = input.getIntOr("stored_items", 0);
        creditCheckedFor = null;
        upgrades.clearContent();
        int slot = 0;
        for (ItemStack stack : input.listOrEmpty("upgrades", ItemData.OPTIONAL_CODEC)) {
            if (slot < upgrades.getContainerSize()) {
                upgrades.setItem(slot++, stack);
            }
        }
        if (!synced) {
            spreadOverfull();
        }
        requested = input.getIntOr("requested", -1);
        progress = input.getDoubleOr("progress", 0);
        processingCredit.clear();
        for (ValueInput credit : input.childrenListOrEmpty("processing_credit")) {
            credit.read("find", SpeciesOutput.CODEC).ifPresent(find -> processingCredit.put(find, credit.getDoubleOr("credit", 0)));
        }
        rearingProgress = input.getDoubleOr("rearing", 0);
        rearingStatus = input.getIntOr("rearing_status", 0);
        queensRaised = input.getIntOr("queens_raised", 0);
        // Chambers saved before modes, switches and priorities existed load as Balanced, on and normal.
        mode = ForagingMode.byId(input.getIntOr("mode", 0));
        enabled = input.getBooleanOr("enabled", true);
        priority = Mth.clamp(input.getIntOr("priority", PRIORITY_NORMAL), PRIORITY_LOW, PRIORITY_HIGH);
        if (connector != null) {
            connector.load(input);
        }
        // Synced only: what the colony gave it.
        assigned = input.getIntOr("assigned", 0);
        if (input.getBooleanOr("contested", false)) {
            contestedAt = level != null ? level.getGameTime() : Long.MAX_VALUE / 2;
        } else {
            contestedAt = Long.MIN_VALUE / 2; // no longer contested: the badge goes at once
        }
        siteStatus = input.getIntOr("site_status", 0);
        colonyStatus = input.getIntOr("colony_status", 0);
        rate = input.getDoubleOr("rate", 0);
        capacityShown = input.getIntOr("capacity", capacityShown);
        terrarium = input.read("terrarium", BlockPos.CODEC).orElse(null);
        // "linked" comes with a sync only: loaded from the world, a chamber waits for its colony's next step.
        if (terrarium != null && input.getBooleanOr("linked", false)) {
            linkedAt = level != null ? level.getGameTime() : Long.MAX_VALUE / 2;
        } else {
            linkedAt = NEVER;
        }
        settled = input.getBooleanOr("settled", false);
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
        if (!writingSync) {
            // A compacting Storage slot can hold more than an item stack may save (99): each is saved as one item and its count.
            ValueOutput.TypedOutputList<StoredSlot> stored = output.list("stored", StoredSlot.CODEC);
            for (int slot = 0; slot < items.size(); slot++) {
                ItemStack stack = items.get(slot);
                if (!stack.isEmpty()) {
                    stored.add(new StoredSlot(slot, stack.copyWithCount(1), stack.getCount()));
                }
            }
        }
        ValueOutput.TypedOutputList<ItemStack> list = output.list("upgrades", ItemData.OPTIONAL_CODEC);
        for (int slot = 0; slot < upgrades.getContainerSize(); slot++) {
            list.add(upgrades.getItem(slot));
        }
        output.putInt("requested", requested);
        output.putDouble("progress", progress);
        if (!processingCredit.isEmpty()) {
            ValueOutput.ValueOutputList credits = output.childrenList("processing_credit");
            processingCredit.forEach((find, credit) -> {
                if (credit > 0) {
                    ValueOutput saved = credits.addChild();
                    saved.store("find", SpeciesOutput.CODEC, find);
                    saved.putDouble("credit", credit);
                }
            });
        }
        output.putDouble("rearing", rearingProgress);
        output.putInt("rearing_status", rearingStatus);
        output.putInt("queens_raised", queensRaised);
        if (kind.job().any()) {
            output.putInt("mode", mode.ordinal());
            output.putBoolean("enabled", enabled);
            output.putInt("priority", priority);
        }
        if (connector != null) {
            connector.save(output);
        }
        // The colony it belongs to: a neighbour's scan never takes it while that one exists and reaches it.
        if (terrarium != null) {
            output.store("terrarium", BlockPos.CODEC, terrarium);
        }
        output.putBoolean("settled", settled);
        GlassDye.save(output, glassDye);
        FrameWood.save(output, frameWood);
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
        glassDye = GlassDye.fromItem(components);
        frameWood = FrameWood.fromItem(components);
    }

    /** The loot table copies the glass colour onto the dropped item. */
    @Override
    public void collectImplicitComponents(ItemStack components) {
        GlassDye.toItem(components, glassDye);
        FrameWood.toItem(components, frameWood);
    }

    /** While the sync is written: the slots are left out (not encoded only to be thrown away). */
    private boolean writingSync;

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        // Not every slot: a Storage sends its heap and how many items it holds.
        CompoundTag tag;
        writingSync = true;
        try {
            tag = saveCustomOnly(registries);
        } finally {
            writingSync = false;
        }
        tag.putBoolean("synced", true);
        if (kind == StructureKind.STORAGE) {
            heapStale = true;
            List<HeapItem> sent = storageHeap().stream().map(stack -> new HeapItem(stack.copyWithCount(1), stack.getCount())).toList();
            ValueOutput.of(tag, registries).store("heap", HeapItem.CODEC.listOf(), sent);
            tag.putInt("stored_items", storedItems());
        }
        tag.putInt("assigned", assigned);
        tag.putBoolean("contested", isContested());
        tag.putInt("site_status", siteStatus);
        tag.putInt("colony_status", colonyStatus);
        tag.putDouble("rate", rate);
        tag.putInt("capacity", capacity());
        tag.putBoolean("linked", isLinked());
        if (terrarium != null) {
            ValueOutput.of(tag, registries).store("terrarium", BlockPos.CODEC, terrarium);
        }
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** On the client: whether the last sync said a colony works this structure (for its ants and glow). */
    public boolean clientLinked() {
        return terrarium != null && linkedAt != NEVER;
    }

    public boolean hasProblem() {
        return ColonyStatus.of(siteStatus).stream().anyMatch(ColonyStatus::problem) || !isLinked();
    }
}
