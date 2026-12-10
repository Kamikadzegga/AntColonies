package com.antcolonies.colony.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.antcolonies.colony.simulation.CatchUpTurns;
import com.antcolonies.content.block.DecorBlock;
import com.antcolonies.content.block.StructureBlock;
import com.antcolonies.content.block.TerrariumBlock;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.core.config.AntConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jspecify.annotations.Nullable;

/**
 * Which chambers belong to a Terrarium: those touching it or another chamber of its colony, and not another colony's
 * (a chamber stays with the first colony that took it). Decorative blocks join the same way and pass the join on, under a
 * limit of their own. Placing or breaking one bumps its level's version, and the Terrariums it can concern scan again.
 */
public final class ColonyNetwork {
    /** Changes of each dimension, kept until its level unloads. */
    private static final Map<ResourceKey<Level>, Changes> CHANGES = new HashMap<>();
    /** The places of the latest changes a dimension remembers; a colony further behind scans again. */
    private static final int CHANGES_KEPT = 512;
    private static final Direction[] SIDES = Direction.values();

    private ColonyNetwork() {}

    /** A dimension's version (one more per change) and the places of its latest changes, by version. */
    private static final class Changes {
        long version;
        final long[] places = new long[CHANGES_KEPT];
    }

    /** The box a scan walked (its root and every block it looked at), or open: cut short, or beside unloaded ground. */
    public static final class Reach {
        private int minX;
        private int minY;
        private int minZ;
        private int maxX;
        private int maxY;
        private int maxZ;
        private boolean open;

        public Reach(BlockPos root) {
            minX = maxX = root.getX();
            minY = maxY = root.getY();
            minZ = maxZ = root.getZ();
        }

        void add(BlockPos pos) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        public boolean open() {
            return open;
        }

        /** Whether a change at this place can touch the walk: inside its box or one block out, or anywhere when open. */
        boolean near(long place) {
            int x = BlockPos.getX(place);
            int y = BlockPos.getY(place);
            int z = BlockPos.getZ(place);
            return open || x >= minX - 1 && x <= maxX + 1 && y >= minY - 1 && y <= maxY + 1 && z >= minZ - 1 && z <= maxZ + 1;
        }
    }

    public static long version(Level level) {
        Changes changes = CHANGES.get(level.dimension());
        return changes == null ? 0 : changes.version;
    }

    /** A colony block was placed or broken at {@code pos}, or a chamber there was freed: colonies within reach scan again. */
    public static void changed(Level level, BlockPos pos) {
        if (!level.isClientSide()) {
            Changes changes = CHANGES.computeIfAbsent(level.dimension(), key -> new Changes());
            changes.version++;
            changes.places[(int) Math.floorMod(changes.version, (long) CHANGES_KEPT)] = pos.asLong();
        }
    }

    /** Whether a change after version {@code seen} may concern a colony whose last walk was {@code reach}: when in doubt, it does. */
    public static boolean concerns(Level level, long seen, @Nullable Reach reach) {
        long now = version(level);
        if (reach == null || reach.open || seen < 0 || seen > now || now - seen > CHANGES_KEPT) {
            return true;
        }
        Changes changes = CHANGES.get(level.dimension());
        for (long v = seen + 1; v <= now; v++) {
            if (reach.near(changes.places[(int) Math.floorMod(v, (long) CHANGES_KEPT)])) {
                return true;
            }
        }
        return false;
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide()) {
            CHANGES.remove(level.dimension());
            CatchUpTurns.forget(level.dimension());
        }
    }

    private static boolean chamber(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof StructureBlock;
    }

    private static boolean decor(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof DecorBlock;
    }

    /** A block that joins a colony and passes the join on: a chamber or a decorative block. */
    private static boolean part(Level level, BlockPos pos) {
        return chamber(level, pos) || decor(level, pos);
    }

    private static boolean terrarium(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof TerrariumBlock;
    }

    /**
     * Looks at the chambers and decorative blocks joined to the Terrarium at {@code root}, and takes the free chambers it
     * wins. A chamber stays in the colony it belongs to; a free one goes to the nearer Terrarium. Unloaded chunks don't count.
     */
    public static ColonyLayout scan(Level level, BlockPos root) {
        return scan(level, root, new Reach(root));
    }

    /** As above, and notes in {@code reach} how far the walk went. */
    public static ColonyLayout scan(Level level, BlockPos root, Reach reach) {
        int limit = AntConfig.get(AntConfig.MAX_CHAMBERS);
        int decorLimit = AntConfig.get(AntConfig.MAX_DECOR_BLOCKS);
        // At most this many chambers and decorative blocks are looked at, so a huge field of them can't stall the server.
        int budget = Math.max(64, limit * 4);
        int decorBudget = Math.max(64, decorLimit * 4);
        Map<BlockPos, Integer> distance = new HashMap<>();
        List<BlockPos> order = new ArrayList<>();
        List<BlockPos> others = new ArrayList<>();
        // Blocks of the build beside an unloaded chunk: a Terrarium may stand there unseen.
        List<BlockPos> frontier = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        int chambersSeen = 0;
        int decorSeen = 0;
        root = root.immutable();
        for (Direction side : SIDES) {
            BlockPos next = root.relative(side);
            if (part(level, next)) {
                distance.put(next, 1);
                queue.add(next);
            } else if (!level.isLoaded(next)) {
                reach.open = true;
            }
        }
        while (!queue.isEmpty() && chambersSeen < budget) {
            BlockPos pos = queue.poll();
            if (decor(level, pos)) {
                if (decorSeen >= decorBudget) {
                    reach.open = true;
                    continue;
                }
                decorSeen++;
            } else {
                chambersSeen++;
            }
            order.add(pos);
            reach.add(pos);
            int steps = distance.get(pos);
            for (Direction side : SIDES) {
                BlockPos next = pos.relative(side);
                if (next.equals(root) || distance.containsKey(next)) {
                    continue;
                }
                if (part(level, next)) {
                    distance.put(next, steps + 1);
                    queue.add(next);
                } else if (terrarium(level, next) && !others.contains(next)) {
                    others.add(next);
                } else if (!level.isLoaded(next) && !frontier.contains(pos)) {
                    frontier.add(pos);
                }
            }
        }
        // Cut short by the budget, or beside unloaded ground: what lies past it is unknown.
        if (!queue.isEmpty() || !frontier.isEmpty()) {
            reach.open = true;
        }
        // Chambers this colony has, chambers another still has, and free ones from a save that kept no colony.
        Set<BlockPos> ours = new HashSet<>();
        Set<BlockPos> theirs = new HashSet<>();
        Set<BlockPos> unsettled = new HashSet<>();
        int reachable = budget + decorBudget + 1;
        for (BlockPos pos : order) {
            if (level.getBlockEntity(pos) instanceof StructureBlockEntity chamber) {
                if (root.equals(chamber.home())) {
                    ours.add(pos);
                } else if (heldElsewhere(level, chamber, reachable)) {
                    theirs.add(pos);
                    // Held by a Formicarium off the walk (or unloaded): a change there can free it, so any change counts.
                    if (!reach.near(chamber.home().asLong())) {
                        reach.open = true;
                    }
                } else if (!chamber.settled()) {
                    unsettled.add(pos);
                }
            }
        }
        // Other colonies touch this build: each free chamber goes to the nearer Terrarium.
        Map<BlockPos, Integer> otherDistance = others.isEmpty() ? Map.of() : stepsFrom(beside(others, distance), distance, 1);
        // An unsettled chamber no nearer to this Terrarium than one in an unloaded chunk could be waits until that chunk loads.
        Map<BlockPos, Integer> frontierDistance = unsettled.isEmpty() || frontier.isEmpty() ? Map.of() : stepsFrom(frontier, distance, 0);
        List<BlockPos> contested = new ArrayList<>();
        List<BlockPos> owned = new ArrayList<>();
        for (BlockPos pos : order) {
            if (theirs.contains(pos)) {
                continue;
            }
            int near = distance.get(pos);
            int far = otherDistance.getOrDefault(pos, Integer.MAX_VALUE);
            if (ours.contains(pos)) {
                owned.add(pos);
            } else if (near < far) {
                if (!unsettled.contains(pos) || near <= frontierDistance.getOrDefault(pos, Integer.MAX_VALUE)) {
                    owned.add(pos);
                }
            } else if (near == far && chamber(level, pos)) {
                contested.add(pos);
            }
        }
        Map<StructureKind, List<BlockPos>> structures = new EnumMap<>(StructureKind.class);
        List<BlockPos> decor = new ArrayList<>();
        int chambers = 0;
        for (BlockPos pos : withinDecorLimit(level, root, owned, decorLimit)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof StructureBlock block) {
                if (chambers++ < limit) {
                    structures.computeIfAbsent(block.structureKind(), k -> new ArrayList<>()).add(pos);
                }
            } else if (state.getBlock() instanceof DecorBlock) {
                decor.add(pos);
            }
        }
        Comparator<BlockPos> sort =
                Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ);
        structures.values().forEach(list -> list.sort(sort));
        decor.sort(sort);
        settle(level, root, structures, ours);
        return new ColonyLayout(structures, List.copyOf(contested), Math.max(0, chambers - limit), List.copyOf(decor));
    }

    /**
     * The chambers of the new layout now belong to this colony, at once, so no other scan takes them; those it had and no
     * longer reaches are free, and the other colonies look again soon.
     */
    private static void settle(Level level, BlockPos root, Map<StructureKind, List<BlockPos>> structures, Set<BlockPos> ours) {
        Set<BlockPos> kept = new HashSet<>();
        structures.values().forEach(kept::addAll);
        for (BlockPos pos : kept) {
            if (level.getBlockEntity(pos) instanceof StructureBlockEntity chamber) {
                chamber.joinColony(root);
            }
        }
        Set<BlockPos> had = new HashSet<>(ours);
        if (level.getBlockEntity(root) instanceof TerrariumBlockEntity terrarium) {
            had.addAll(terrarium.colony().layout().all());
        }
        for (BlockPos pos : had) {
            if (!kept.contains(pos) && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof StructureBlockEntity chamber
                    && root.equals(chamber.home())) {
                chamber.leaveColony(root);
                changed(level, pos);
            }
        }
    }

    /**
     * Whether another colony still has this chamber: its Formicarium exists (an unloaded one does) and, when loaded and
     * scanned, still reaches it. One whose saved Formicarium is farther than any scan reaches was moved or copied: free.
     */
    private static boolean heldElsewhere(Level level, StructureBlockEntity chamber, int reachable) {
        BlockPos home = chamber.home();
        if (home == null || home.distManhattan(chamber.getBlockPos()) > reachable) {
            return false;
        }
        if (!level.isLoaded(home)) {
            return true;
        }
        if (!(level.getBlockEntity(home) instanceof TerrariumBlockEntity terrarium)) {
            return false;
        }
        ColonyLayout layout = terrarium.colony().layout();
        // Not scanned since it loaded: it has had no chance to say.
        return layout == ColonyLayout.EMPTY || layout.holds(chamber.kind(), chamber.getBlockPos());
    }

    /** The blocks of the build that touch these Terrariums. */
    private static List<BlockPos> beside(List<BlockPos> terrariums, Map<BlockPos, Integer> build) {
        List<BlockPos> touching = new ArrayList<>();
        for (BlockPos terrarium : terrariums) {
            for (Direction side : SIDES) {
                BlockPos next = terrarium.relative(side);
                if (build.containsKey(next) && !touching.contains(next)) {
                    touching.add(next);
                }
            }
        }
        return touching;
    }

    /** Steps through the walked build from {@code starts} (each at step {@code first}) to every block of it. */
    private static Map<BlockPos, Integer> stepsFrom(List<BlockPos> starts, Map<BlockPos, Integer> build, int first) {
        Map<BlockPos, Integer> steps = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos start : starts) {
            steps.put(start, first);
            queue.add(start);
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            int at = steps.get(pos);
            for (Direction side : SIDES) {
                BlockPos next = pos.relative(side);
                if (build.containsKey(next) && !steps.containsKey(next)) {
                    steps.put(next, at + 1);
                    queue.add(next);
                }
            }
        }
        return steps;
    }

    /**
     * The owned blocks walked again from the root: decorative blocks past their limit stay out and nothing joins through them.
     * Done after the split between colonies, so that split never depends on either colony's limit.
     */
    private static List<BlockPos> withinDecorLimit(Level level, BlockPos root, List<BlockPos> owned, int decorLimit) {
        Set<BlockPos> open = new HashSet<>(owned);
        List<BlockPos> joined = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (Direction side : SIDES) {
            BlockPos next = root.relative(side);
            if (open.remove(next)) {
                queue.add(next);
            }
        }
        int decorSeen = 0;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (decor(level, pos) && decorSeen++ >= decorLimit) {
                continue;
            }
            joined.add(pos);
            for (Direction side : SIDES) {
                BlockPos next = pos.relative(side);
                if (open.remove(next)) {
                    queue.add(next);
                }
            }
        }
        return joined;
    }
}
