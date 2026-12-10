package com.antcolonies.colony.resource;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.model.ColonyAccess;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.core.registry.ModDataMaps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** A colony's stores as one: finds go to Storage first, then into the small stores of its job sites. */
public final class ColonyStorage {
    /** Items a colony never eats from its stores. */
    public static final TagKey<Item> KEPT_IN_STORAGE = TagKey.create(Registries.ITEM, AntColonies.id("kept_in_storage"));

    /** The colony food in one of these items; 0 for what a colony doesn't eat from its stores. */
    public static double foodValue(ItemStack stack) {
        ModDataMaps.AntFood value = stack.isEmpty() || stack.is(KEPT_IN_STORAGE) ? null : ModDataMaps.food(stack);
        return value == null ? 0 : value.food();
    }

    /** The stores in the order finds go into them: Storage, then {@code from} (the site that found it, or null), then the other sites. */
    public static List<StructureBlockEntity> piles(ServerLevel level, Colony colony, @Nullable StructureBlockEntity from) {
        List<StructureBlockEntity> piles = new ArrayList<>(storages(level, colony));
        if (from != null && from.kind().stores() && !piles.contains(from)) {
            piles.add(from);
        }
        for (StructureKind kind : StructureKind.SITE_STORES) {
            for (BlockPos pos : colony.layout().of(kind)) {
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof StructureBlockEntity site && site.kind() == kind && site != from) {
                    piles.add(site);
                }
            }
        }
        return piles;
    }

    public static List<StructureBlockEntity> storages(ServerLevel level, Colony colony) {
        List<StructureBlockEntity> storages = new ArrayList<>();
        for (BlockPos pos : colony.layout().of(StructureKind.STORAGE)) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof StructureBlockEntity storage && storage.kind() == StructureKind.STORAGE) {
                storages.add(storage);
            }
        }
        return storages;
    }

    public static void moveToStorage(ServerLevel level, Colony colony, StructureBlockEntity site) {
        List<StructureBlockEntity> storages = storages(level, colony);
        if (storages.isEmpty()) {
            return;
        }
        boolean moved = false;
        for (int slot = 0; slot < site.getContainerSize(); slot++) {
            ItemStack stack = site.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack left = insertInto(storages, stack);
            if (left.getCount() != stack.getCount()) {
                site.setItemQuietly(slot, left);
                moved = true;
            }
        }
        if (moved) {
            site.setChanged();
            site.contentsChanged();
        }
    }

    public static List<StructureBlockEntity> piles(ServerLevel level, Colony colony) {
        return piles(level, colony, null);
    }

    /** Counts what the colony's Storage chambers hold, by item (most first), and how many of their open slots are taken. */
    public static void summarize(ServerLevel level, Colony colony) {
        List<Colony.StoredItem> items = new ArrayList<>();
        int used = 0;
        int slots = 0;
        for (StructureBlockEntity storage : storages(level, colony)) {
            slots += storage.unlockedSlots();
            for (int slot = 0; slot < storage.unlockedSlots(); slot++) {
                ItemStack stack = storage.getItem(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                used++;
                boolean merged = false;
                for (int i = 0; i < items.size(); i++) {
                    Colony.StoredItem item = items.get(i);
                    if (ItemStack.isSameItemSameComponents(item.item(), stack)) {
                        items.set(i, new Colony.StoredItem(item.item(), item.count() + stack.getCount()));
                        merged = true;
                        break;
                    }
                }
                if (!merged) {
                    items.add(new Colony.StoredItem(stack.copyWithCount(1), stack.getCount()));
                }
            }
        }
        items.sort((a, b) -> Long.compare(b.count(), a.count()));
        ColonyAccess.setStored(colony, items, used, slots);
    }

    /** Whether all of the stacks would fit (checked before a find, so nothing is ever lost). */
    public static boolean canFit(ServerLevel level, Colony colony, List<ItemStack> stacks, @Nullable StructureBlockEntity from) {
        return canFitInto(piles(level, colony, from), stacks);
    }

    /** Whether a stack fits whole into the colony's Storage chambers alone (Colony Connectors deliver only there). */
    public static boolean canFitStorage(ServerLevel level, Colony colony, ItemStack stack) {
        return canFitInto(storages(level, colony), List.of(stack));
    }

    public static ItemStack insertIntoStorage(ServerLevel level, Colony colony, ItemStack stack) {
        return insertInto(storages(level, colony), stack);
    }

    private static boolean canFitInto(List<StructureBlockEntity> piles, List<ItemStack> stacks) {
        if (stacks.isEmpty()) {
            return true;
        }
        if (piles.isEmpty()) {
            return false;
        }
        // Counted without copying (this runs for every find): what is left after topping up partial stacks, against the
        // empty slots. insert() fills partial stacks first too, so this is exact.
        List<ItemStack> wanted = new ArrayList<>();
        List<Integer> left = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            int index = -1;
            for (int i = 0; i < wanted.size(); i++) {
                if (ItemStack.isSameItemSameComponents(wanted.get(i), stack)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                wanted.add(stack);
                left.add(stack.getCount());
            } else {
                left.set(index, left.get(index) + stack.getCount());
            }
        }
        int emptySlots = 0;
        for (StructureBlockEntity pile : piles) {
            for (int slot = 0; slot < pile.unlockedSlots(); slot++) {
                ItemStack existing = pile.getItem(slot);
                if (existing.isEmpty()) {
                    emptySlots++;
                    continue;
                }
                for (int i = 0; i < wanted.size(); i++) {
                    if (left.get(i) > 0 && ItemStack.isSameItemSameComponents(existing, wanted.get(i))) {
                        left.set(i, left.get(i) - Math.min(left.get(i), Math.max(0, pile.slotLimit(existing) - existing.getCount())));
                        break;
                    }
                }
            }
        }
        // An empty slot takes as much as the least compacting store allows (counting on the most could overfill).
        int compacting = Integer.MAX_VALUE;
        for (StructureBlockEntity pile : piles) {
            compacting = Math.min(compacting, pile.slotLimit(new ItemStack(Items.STONE)) / 64);
        }
        int needed = 0;
        for (int i = 0; i < wanted.size(); i++) {
            int max = StructureBlockEntity.compacted(wanted.get(i), compacting);
            needed += (left.get(i) + max - 1) / max;
        }
        return needed <= emptySlots;
    }

    /**
     * Puts what the colony's ants brought in into the stores; returns what didn't fit. Partial stacks first, then empty
     * slots, as canFit counts, so a stack canFit allowed always goes in whole.
     */
    public static ItemStack insert(ServerLevel level, Colony colony, ItemStack stack, @Nullable StructureBlockEntity from) {
        ItemStack left = insertInto(piles(level, colony, from), stack);
        // Everything the ants bring in comes through here: counted for the Production page's last half hour.
        colony.production().record(level.getGameTime(), stack.getItem(), stack.getCount() - left.getCount());
        return left;
    }

    /** A simulation step's stores, found once: see {@link Stores}. */
    public static Stores stores(ServerLevel level, Colony colony, List<StructureBlockEntity> storages, List<StructureBlockEntity> sites) {
        return new Stores(level, colony, storages, sites);
    }

    private static ItemStack insertInto(List<StructureBlockEntity> piles, ItemStack stack) {
        ItemStack left = stack.copy();
        for (boolean empties : new boolean[] {false, true}) {
            for (StructureBlockEntity pile : piles) {
                int before = left.getCount();
                for (int slot = 0; slot < pile.unlockedSlots() && !left.isEmpty(); slot++) {
                    ItemStack existing = pile.getItem(slot);
                    if (!empties && !existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, left)) {
                        int moved = Math.min(pile.slotLimit(existing) - existing.getCount(), left.getCount());
                        if (moved > 0) {
                            existing.grow(moved);
                            left.shrink(moved);
                        }
                    } else if (empties && existing.isEmpty()) {
                        pile.setItemQuietly(slot, left.split(Math.min(pile.slotLimit(left), left.getCount())));
                    }
                }
                if (left.getCount() != before) {
                    pile.setChanged();
                    pile.contentsChanged();
                }
                if (left.isEmpty()) {
                    return left;
                }
            }
        }
        return left;
    }

    // --- One step's stores ---

    /**
     * The colony's stores for one simulation step: Storage chambers first, then the job sites' own stores, as
     * {@link #piles} orders them. Their empty slots and the room left in part-filled stacks are found once and kept up
     * to date, so a find costs no walk over every slot. Fits and fills exactly as {@link #canFit} and {@link #insert} do,
     * as long as nothing else changes the stores meanwhile (only the step does).
     */
    public static final class Stores {
        private final ServerLevel level;
        private final Colony colony;
        private final List<Pile> piles = new ArrayList<>();
        private final int storageCount;
        /** Each kind of item asked about so far, by item: one entry per set of components. */
        private final Map<Item, List<Kind>> kinds = new HashMap<>();
        /** What one empty slot takes, in stacks: the least compacting store's. */
        private final int compacting;
        private int emptySlots;
        /** Whether a part-filled stack somewhere still has room, while {@code roomKnown}: found again after anything was put away. */
        private boolean partRoom;
        private boolean roomKnown;

        private Stores(ServerLevel level, Colony colony, List<StructureBlockEntity> storages, List<StructureBlockEntity> sites) {
            this.level = level;
            this.colony = colony;
            for (StructureBlockEntity storage : storages) {
                piles.add(new Pile(storage));
            }
            storageCount = piles.size();
            for (StructureBlockEntity site : sites) {
                if (site.kind().stores()) {
                    piles.add(new Pile(site));
                }
            }
            int least = Integer.MAX_VALUE;
            for (Pile pile : piles) {
                for (int slot = 0; slot < pile.entity.unlockedSlots(); slot++) {
                    if (pile.entity.getItem(slot).isEmpty()) {
                        pile.empty.set(slot);
                        emptySlots++;
                    }
                }
                least = Math.min(least, pile.entity.slotLimit(new ItemStack(Items.STONE)) / 64);
            }
            compacting = least;
        }

        /** Whether all of the stacks would fit together. */
        public boolean canFit(List<ItemStack> stacks) {
            if (stacks.isEmpty()) {
                return true;
            }
            if (piles.isEmpty()) {
                return false;
            }
            List<Kind> wanted = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();
            for (ItemStack stack : stacks) {
                if (stack.isEmpty()) {
                    continue;
                }
                Kind kind = kind(stack);
                int index = wanted.indexOf(kind);
                if (index < 0) {
                    wanted.add(kind);
                    counts.add(stack.getCount());
                } else {
                    counts.set(index, counts.get(index) + stack.getCount());
                }
            }
            int needed = 0;
            for (int i = 0; i < wanted.size(); i++) {
                long left = Math.max(0, counts.get(i) - wanted.get(i).room);
                int max = StructureBlockEntity.compacted(wanted.get(i).sample, compacting);
                needed += (int) ((left + max - 1) / max);
            }
            return needed <= emptySlots;
        }

        public boolean canFit(ItemStack stack) {
            return canFit(List.of(stack));
        }

        /** Whether anything at all could still go in: an empty slot, or a part-filled stack below its limit. */
        public boolean anyRoom() {
            if (emptySlots > 0) {
                return true;
            }
            if (!roomKnown) {
                partRoom = findPartRoom();
                roomKnown = true;
            }
            return partRoom;
        }

        /** The kinds already asked about (their room counts slots a site emptied too), then every part-filled stack. */
        private boolean findPartRoom() {
            for (List<Kind> list : kinds.values()) {
                for (Kind kind : list) {
                    if (kind.room > 0) {
                        return true;
                    }
                }
            }
            for (Pile pile : piles) {
                for (int slot = 0; slot < pile.entity.unlockedSlots(); slot++) {
                    ItemStack existing = pile.entity.getItem(slot);
                    if (!existing.isEmpty() && existing.getCount() < pile.entity.slotLimit(existing)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** Puts a find into the stores, counted for the Production page; returns what didn't fit. */
        public ItemStack insert(ItemStack stack, @Nullable StructureBlockEntity from) {
            ItemStack left = put(stack, order(from));
            colony.production().record(level.getGameTime(), stack.getItem(), stack.getCount() - left.getCount());
            return left;
        }

        /** Moves what a site holds into the Storage chambers, as {@link ColonyStorage#moveToStorage} does. */
        public void moveToStorage(StructureBlockEntity site) {
            if (storageCount == 0) {
                return;
            }
            int[] storages = new int[storageCount];
            for (int i = 0; i < storageCount; i++) {
                storages[i] = i;
            }
            int own = indexOf(site);
            boolean moved = false;
            for (int slot = 0; slot < site.getContainerSize(); slot++) {
                ItemStack stack = site.getItem(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                int before = Math.max(0, site.slotLimit(stack) - stack.getCount());
                ItemStack left = put(stack, storages);
                if (left.getCount() != stack.getCount()) {
                    site.setItemQuietly(slot, left);
                    moved = true;
                    roomKnown = false;
                    if (own >= 0) {
                        emptied(own, slot, stack, before, left);
                    }
                }
            }
            if (moved) {
                site.setChanged();
                site.contentsChanged();
            }
        }

        /** Keeps the site's own slot right after part or all of it moved out. */
        private void emptied(int pile, int slot, ItemStack was, int roomBefore, ItemStack left) {
            Kind kind = known(was);
            if (kind != null && kind.partial[pile].get(slot)) {
                kind.room -= roomBefore;
                kind.partial[pile].clear(slot);
            }
            if (left.isEmpty()) {
                if (slot < piles.get(pile).entity.unlockedSlots()) {
                    piles.get(pile).empty.set(slot);
                    emptySlots++;
                }
            } else if (kind != null) {
                int room = piles.get(pile).entity.slotLimit(left) - left.getCount();
                if (room > 0) {
                    kind.partial[pile].set(slot);
                    kind.room += room;
                }
            }
        }

        /** Partial stacks first, then empty slots, in the order given: the same slots {@link ColonyStorage#insertInto} fills. */
        private ItemStack put(ItemStack stack, int[] order) {
            ItemStack left = stack.copy();
            if (left.isEmpty()) {
                return left;
            }
            roomKnown = false;
            Kind kind = kind(left);
            for (int index : order) {
                Pile pile = piles.get(index);
                BitSet partial = kind.partial[index];
                int before = left.getCount();
                for (int slot = partial.nextSetBit(0); slot >= 0 && !left.isEmpty(); slot = partial.nextSetBit(slot + 1)) {
                    ItemStack existing = pile.entity.getItem(slot);
                    int limit = pile.entity.slotLimit(existing);
                    int moved = Math.min(limit - existing.getCount(), left.getCount());
                    if (moved > 0) {
                        existing.grow(moved);
                        left.shrink(moved);
                        kind.room -= moved;
                    }
                    if (existing.getCount() >= limit) {
                        partial.clear(slot);
                    }
                }
                if (changed(pile, before, left)) {
                    return left;
                }
            }
            for (int index : order) {
                Pile pile = piles.get(index);
                int before = left.getCount();
                for (int slot = pile.empty.nextSetBit(0); slot >= 0 && !left.isEmpty(); slot = pile.empty.nextSetBit(slot + 1)) {
                    ItemStack placed = left.split(Math.min(pile.entity.slotLimit(left), left.getCount()));
                    pile.entity.setItemQuietly(slot, placed);
                    pile.empty.clear(slot);
                    emptySlots--;
                    int room = pile.entity.slotLimit(placed) - placed.getCount();
                    if (room > 0) {
                        kind.partial[index].set(slot);
                        kind.room += room;
                    }
                }
                if (changed(pile, before, left)) {
                    return left;
                }
            }
            return left;
        }

        /** Marks a store that took something; true once nothing is left to put away. */
        private static boolean changed(Pile pile, int before, ItemStack left) {
            if (left.getCount() != before) {
                pile.entity.setChanged();
                pile.entity.contentsChanged();
            }
            return left.isEmpty();
        }

        /** Storage first, then the site that found it, then the other sites. */
        private int[] order(@Nullable StructureBlockEntity from) {
            int own = from == null ? -1 : indexOf(from);
            int[] order = new int[piles.size()];
            int n = 0;
            for (int i = 0; i < storageCount; i++) {
                order[n++] = i;
            }
            if (own >= storageCount) {
                order[n++] = own;
            }
            for (int i = storageCount; i < piles.size(); i++) {
                if (i != own) {
                    order[n++] = i;
                }
            }
            return order;
        }

        private int indexOf(StructureBlockEntity entity) {
            for (int i = 0; i < piles.size(); i++) {
                if (piles.get(i).entity == entity) {
                    return i;
                }
            }
            return -1;
        }

        private @Nullable Kind known(ItemStack stack) {
            List<Kind> list = kinds.get(stack.getItem());
            if (list != null) {
                for (Kind kind : list) {
                    if (ItemStack.isSameItemSameComponents(kind.sample, stack)) {
                        return kind;
                    }
                }
            }
            return null;
        }

        /** The entry of a stack's kind; the first time, one walk over the stores finds its part-filled stacks. */
        private Kind kind(ItemStack stack) {
            Kind known = known(stack);
            if (known != null) {
                return known;
            }
            Kind kind = new Kind(stack.copyWithCount(1), piles.size());
            for (int i = 0; i < piles.size(); i++) {
                StructureBlockEntity entity = piles.get(i).entity;
                for (int slot = 0; slot < entity.unlockedSlots(); slot++) {
                    ItemStack existing = entity.getItem(slot);
                    if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
                        int room = entity.slotLimit(existing) - existing.getCount();
                        if (room > 0) {
                            kind.partial[i].set(slot);
                            kind.room += room;
                        }
                    }
                }
            }
            kinds.computeIfAbsent(stack.getItem(), item -> new ArrayList<>()).add(kind);
            return kind;
        }

        private static final class Pile {
            final StructureBlockEntity entity;
            final BitSet empty = new BitSet();

            Pile(StructureBlockEntity entity) {
                this.entity = entity;
            }
        }

        /** One kind of item: its part-filled stacks in each store, and the room left in them all. */
        private static final class Kind {
            final ItemStack sample;
            final BitSet[] partial;
            long room;

            Kind(ItemStack sample, int piles) {
                this.sample = sample;
                this.partial = new BitSet[piles];
                for (int i = 0; i < piles; i++) {
                    partial[i] = new BitSet();
                }
            }
        }
    }

    private ColonyStorage() {}
}
