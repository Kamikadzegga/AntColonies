package com.antcolonies.client.terrarium;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.antcolonies.colony.model.DecorKind;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.client.renderer.Geometry;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * The working ants drawn on a job site in a flat colony: client-only actors that go about that site's work, each in its
 * own time and to spots it picks at random, so no two sites look alike. Positions are in the site model's own pixels,
 * before the block is turned to its facing.
 */
public final class SiteVisuals {
    /** Pixels an ant walks in a tick: one pace for every ant on every site. */
    private static final float SPEED = 0.11F;
    /** An ant walking near another leans away from it by up to this much a tick, px: it goes round, it is not pushed. */
    private static final float LEAN = 0.05F;
    /** How near another ant has to be for that, px (a worker is about 3 long): closer than this they may brush. */
    private static final float NEAR = 2.6F;
    /** A spot is taken when another ant stands on it or heads for it within this, px. */
    private static final float TAKEN = 2.6F;
    private static final float EDGE_MIN = 2.2F;
    private static final float EDGE_MAX = 13.8F;
    /** How far a spot to stop at stays off a prop, px: the ant's middle, so its legs and body stay clear of it. */
    private static final float SPOT_CLEARANCE = 0.9F;
    /** How far a walking ant keeps off a prop, px: enough to squeeze between a rack post and the glass. */
    private static final float PATH_CLEARANCE = 0.45F;
    /** The walking grid an ant finds its way round the props on: cells of a quarter pixel over the floor. */
    private static final float CELL = 0.25F;
    /** How near a point of its way an ant has to come before it heads for the next, px. */
    private static final float WAYPOINT = 0.6F;
    private static final int CELLS = (int) ((EDGE_MAX - EDGE_MIN) / CELL);
    /** How much of its walk an ant takes up or puts down a tick: about four ticks from standing to walking. */
    private static final float WALK_EASE = 0.25F;

    public enum Work {
        NONE,
        /** Picking something up off the ground: head down, jaws working. */
        GATHER,
        /** Putting the load down. */
        DROP,
        /** Tending a mushroom: jaws snipping, antennae busy. */
        TEND,
        /** Drinking at the bowl: head down, gaster swelling. */
        FILL,
        /** Through the portal: not on the site at all. */
        AWAY,
        /** A moment's rest: grooming. */
        REST
    }

    public static final class Ant {
        public float x;
        public float z;
        public float prevX;
        public float prevZ;
        public float yaw;
        public float prevYaw;
        public float phase;
        public float prevPhase;
        public float seed;
        public boolean moving;
        public boolean loaded;
        public Work work = Work.NONE;
        /** Ticks left of its stop, and how long the whole stop is. */
        public int pause;
        public int stay;
        float targetX;
        float targetZ;
        /** On its way to where the work is (the litter, the edge, the portal, the bowl), or back with what it got. */
        boolean outbound = true;
        /** How far into its walk, 0 standing to 1 walking, eased so the legs do not snap; and the tick before. */
        public float walk;
        public float prevWalk;
        /** Its way to the target round the props: points x, z in turn; the one it heads for now. */
        float[] route = new float[0];
        int leg;
        float aimX;
        float aimZ;

        public boolean away() {
            return work == Work.AWAY;
        }
    }

    public final List<Ant> ants = new ArrayList<>();
    private final RandomSource random;
    private StructureKind kind = StructureKind.FORAGING_SITE;
    /** Set for a colony decoration's ants: its props and spots, in place of the site's. */
    private @Nullable DecorKind decor;
    private long age;

    /** Ants drawn at work on a site: one for a handful, six for hundreds. */
    public static int shown(int workers) {
        return workers <= 0 ? 0 : (int) Math.min(6, 1 + Math.floor(Math.log(workers) / Math.log(2.5)));
    }

    public SiteVisuals(long seed) {
        this.random = RandomSource.create(seed ^ 0x51A7E5L);
    }

    // --- The props on the floor ---

    /** Something on a site's floor an ant walks round: a box (x0, z0 to x1, z1) or a 1 px stick between the two points. */
    private record Prop(float x0, float z0, float x1, float z1, boolean stick) {
        static Prop box(float x0, float z0, float x1, float z1) {
            return new Prop(x0, z0, x1, z1, false);
        }

        static Prop stick(float x0, float z0, float x1, float z1) {
            return new Prop(x0, z0, x1, z1, true);
        }

        /** The point of the prop nearest to (x, z); for a stick, of its middle line. */
        float[] nearest(float x, float z) {
            if (!stick) {
                return new float[] {Mth.clamp(x, x0, x1), Mth.clamp(z, z0, z1)};
            }
            float dx = x1 - x0;
            float dz = z1 - z0;
            float t = Mth.clamp(((x - x0) * dx + (z - z0) * dz) / (dx * dx + dz * dz), 0, 1);
            return new float[] {x0 + dx * t, z0 + dz * t};
        }

        /** How far (x, z) is from the prop's surface, px; 0 inside it. The same sums as {@link #nearest}, without its array. */
        float distance(float x, float z) {
            float nearX;
            float nearZ;
            if (!stick) {
                nearX = Mth.clamp(x, x0, x1);
                nearZ = Mth.clamp(z, z0, z1);
            } else {
                float dx = x1 - x0;
                float dz = z1 - z0;
                float t = Mth.clamp(((x - x0) * dx + (z - z0) * dz) / (dx * dx + dz * dz), 0, 1);
                nearX = x0 + dx * t;
                nearZ = z0 + dz * t;
            }
            float d = Mth.sqrt(Mth.square(x - nearX) + Mth.square(z - nearZ));
            return stick ? Math.max(0, d - 0.5F) : d;
        }
    }

    // The floor-level boxes of DataGen's site models (keep in step); a tall mushroom by its stem, a low one by its cap,
    // a turned stick or bone by its middle line.
    // A portal's sill is its mouth, where the ants go through, so it is left out.
    private static final Prop[] FORAGING_PROPS = {Prop.box(3, 3, 6, 6), Prop.box(10, 10, 13, 13), Prop.stick(8.35F, 3.23F, 10.65F, 8.77F),
            Prop.stick(3.09F, 12.91F, 5.91F, 10.09F)};
    private static final Prop[] HARVESTING_PROPS = {Prop.box(3.5F, 3.5F, 4.5F, 4.5F), Prop.box(11.5F, 10.5F, 12.5F, 11.5F),
            Prop.box(10.4F, 3.4F, 12.4F, 5.4F)};
    private static final Prop[] HUNTING_PROPS = {Prop.box(2, 2, 5, 5), Prop.box(11, 10, 14, 13), Prop.stick(10.09F, 2.09F, 12.91F, 4.91F),
            Prop.box(3, 10.7F, 7, 12.3F)};
    private static final Prop[] LIQUID_PROPS = {Prop.box(3, 7, 4, 9), Prop.box(12, 7, 13, 9), Prop.box(4.5F, 5.5F, 11.5F, 10.5F)};
    private static final Prop[] PORTAL_PROPS = {Prop.box(4, 3, 5, 5), Prop.box(11, 3, 12, 5), Prop.box(2, 10, 5, 13), Prop.box(11, 11, 13, 13)};

    private Prop[] props() {
        if (decor != null) {
            return decorProps(decor);
        }
        return switch (kind) {
            case HARVESTING_SITE -> HARVESTING_PROPS;
            case HUNTING_GROUND -> HUNTING_PROPS;
            case LIQUID_CHAMBER -> LIQUID_PROPS;
            case NETHER_FORAGING_SITE, END_FORAGING_SITE -> PORTAL_PROPS;
            default -> FORAGING_PROPS;
        };
    }

    /** Whether (x, z) is nearer than {@code clearance} to any prop. */
    private boolean blocked(float x, float z, float clearance) {
        return blocked(props(), x, z, clearance);
    }

    private static boolean blocked(Prop[] props, float x, float z, float clearance) {
        for (Prop prop : props) {
            if (prop.distance(x, z) < clearance) {
                return true;
            }
        }
        return false;
    }

    /**
     * The spot, or the nearest one clear of the props on the ant's own stretch of floor (where props part the floor, an
     * ant keeps to its own side).
     */
    private float[] clear(float[] spot, int region) {
        // On the floor ants walk: a jittered spot by the glass could lie past where they can go.
        spot = new float[] {Mth.clamp(spot[0], EDGE_MIN, EDGE_MAX), Mth.clamp(spot[1], EDGE_MIN, EDGE_MAX)};
        if (open(spot[0], spot[1], region)) {
            return spot;
        }
        for (float r = 0.25F; r <= 12; r += 0.25F) {
            for (int k = 0; k < 16; k++) {
                float angle = k * Mth.TWO_PI / 16;
                float x = Mth.clamp(spot[0] + Mth.cos(angle) * r, EDGE_MIN, EDGE_MAX);
                float z = Mth.clamp(spot[1] + Mth.sin(angle) * r, EDGE_MIN, EDGE_MAX);
                if (open(x, z, region)) {
                    return new float[] {x, z};
                }
            }
        }
        return spot;
    }

    private boolean open(float x, float z, int region) {
        return !blocked(x, z, SPOT_CLEARANCE) && region()[cell(x) * CELLS + cell(z)] == region;
    }

    // --- Finding the way ---

    /** Per cell of the walking grid, its stretch of open floor: -1 a prop's, -2 a nook too small to stand in. */
    private int[] regions;
    /** The fewest cells a stretch of floor needs to be walked on: four square pixels. */
    private static final int SMALLEST_FLOOR = 64;

    private static int cell(float at) {
        return Mth.clamp((int) ((at - EDGE_MIN) / CELL), 0, CELLS - 1);
    }

    private static float middle(int cell) {
        return EDGE_MIN + (cell + 0.5F) * CELL;
    }

    /** Each set of props' walking grid, made once and never changed: it depends on the props alone (client thread; one per kind). */
    private static final Map<Prop[], int[]> GRIDS = new IdentityHashMap<>();
    /** Scratch for {@link #route} (client thread only). */
    private static final int[] PREVIOUS = new int[CELLS * CELLS];
    private static final int[] QUEUE = new int[CELLS * CELLS];

    private int[] region() {
        if (regions == null) {
            regions = GRIDS.computeIfAbsent(props(), SiteVisuals::grid);
        }
        return regions;
    }

    private static int[] grid(Prop[] props) {
        int[] regions = new int[CELLS * CELLS];
        Arrays.fill(regions, -1);
        int count = 0;
        List<Integer> flooded = new ArrayList<>();
        for (int start = 0; start < regions.length; start++) {
            if (regions[start] != -1 || blocked(props, middle(start / CELLS), middle(start % CELLS), PATH_CLEARANCE)) {
                continue;
            }
            // Flood the open floor round this cell.
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(start);
            regions[start] = count;
            flooded.clear();
            while (!queue.isEmpty()) {
                int at = queue.poll();
                flooded.add(at);
                for (int next : neighbours(at)) {
                    if (regions[next] == -1 && !blocked(props, middle(next / CELLS), middle(next % CELLS), PATH_CLEARANCE)) {
                        regions[next] = count;
                        queue.add(next);
                    }
                }
            }
            if (flooded.size() < SMALLEST_FLOOR) {
                // Too small: marked apart (-2) so the search does not flood it again, and never walked to.
                for (int at : flooded) {
                    regions[at] = -2;
                }
            } else {
                count++;
            }
        }
        return regions;
    }

    private static int[] neighbours(int at) {
        int x = at / CELLS;
        int z = at % CELLS;
        int[] out = new int[4];
        int n = 0;
        if (x > 0) {
            out[n++] = at - CELLS;
        }
        if (x < CELLS - 1) {
            out[n++] = at + CELLS;
        }
        if (z > 0) {
            out[n++] = at - 1;
        }
        if (z < CELLS - 1) {
            out[n++] = at + 1;
        }
        return Arrays.copyOf(out, n);
    }

    /** The open cell nearest to (x, z) in a region of floor, or in any when {@code region} is -1. */
    private int nearestOpen(float x, float z, int region) {
        int[] regions = region();
        int best = -1;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < regions.length; i++) {
            if (regions[i] < 0 || region >= 0 && regions[i] != region) {
                continue;
            }
            float d = Mth.square(middle(i / CELLS) - x) + Mth.square(middle(i % CELLS) - z);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }

    /** The stretch of floor a point is on (that of the open cell nearest to it). */
    private int regionAt(float x, float z) {
        int cell = nearestOpen(x, z, -1);
        return cell < 0 ? -1 : regions[cell];
    }

    /** Works out an ant's way to its target over the walking grid, and the first point of it to head for. */
    private void route(Ant ant) {
        int region = regionAt(ant.x, ant.z);
        int from = nearestOpen(ant.x, ant.z, region);
        int to = nearestOpen(ant.targetX, ant.targetZ, region);
        int cells = 0;
        int[] previous = PREVIOUS;
        if (from >= 0 && to >= 0 && from != to) {
            // Breadth first over the region's cells, in the same order of neighbours as neighbours().
            Arrays.fill(previous, -2);
            previous[from] = -1;
            int head = 0;
            int tail = 0;
            QUEUE[tail++] = from;
            while (head < tail && previous[to] == -2) {
                int at = QUEUE[head++];
                int x = at / CELLS;
                int z = at % CELLS;
                tail = visit(at, x > 0 ? at - CELLS : -1, region, tail);
                tail = visit(at, x < CELLS - 1 ? at + CELLS : -1, region, tail);
                tail = visit(at, z > 0 ? at - 1 : -1, region, tail);
                tail = visit(at, z < CELLS - 1 ? at + 1 : -1, region, tail);
            }
            for (int at = to; at >= 0 && previous[at] != -2; at = previous[at]) {
                cells++;
            }
        }
        // The cells from start to target, then the target itself.
        ant.route = new float[cells * 2 + 2];
        int i = cells - 1;
        for (int at = to; i >= 0; at = previous[at], i--) {
            ant.route[i * 2] = middle(at / CELLS);
            ant.route[i * 2 + 1] = middle(at % CELLS);
        }
        ant.route[cells * 2] = ant.targetX;
        ant.route[cells * 2 + 1] = ant.targetZ;
        ant.leg = 0;
        aimOn(ant);
    }

    /** One step of {@link #route}'s search: queues {@code next} (-1: none) if it is on the region's floor and not yet reached. */
    private int visit(int at, int next, int region, int tail) {
        if (next >= 0 && PREVIOUS[next] == -2 && regions[next] == region) {
            PREVIOUS[next] = at;
            QUEUE[tail++] = next;
        }
        return tail;
    }

    /** Heads for the furthest point of its way it can walk to straight from where it is. */
    private void aimOn(Ant ant) {
        int last = ant.route.length / 2 - 1;
        int pick = Math.min(ant.leg, last);
        for (int i = last; i > ant.leg; i--) {
            if (straight(ant.x, ant.z, ant.route[i * 2], ant.route[i * 2 + 1])) {
                pick = i;
                break;
            }
        }
        ant.leg = pick;
        ant.aimX = ant.route[pick * 2];
        ant.aimZ = ant.route[pick * 2 + 1];
    }

    /** Whether the straight line between two points keeps clear of the props. */
    private boolean straight(float x0, float z0, float x1, float z1) {
        float length = Mth.sqrt(Mth.square(x1 - x0) + Mth.square(z1 - z0));
        int steps = (int) Math.ceil(length / 0.25F);
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            if (blocked(Mth.lerp(t, x0, x1), Mth.lerp(t, z0, z1), PATH_CLEARANCE - 0.05F)) {
                return false;
            }
        }
        return true;
    }

    /** Puts an ant that ended up in a prop (pushed by another) back on its edge. */
    private void unstick(Ant ant) {
        for (Prop prop : props()) {
            float d = prop.distance(ant.x, ant.z);
            if (d >= PATH_CLEARANCE - 0.15F) {
                continue;
            }
            float[] near = prop.nearest(ant.x, ant.z);
            float dx = ant.x - near[0];
            float dz = ant.z - near[1];
            float length = Mth.sqrt(dx * dx + dz * dz);
            if (length > 1e-4F) {
                float out = PATH_CLEARANCE - 0.15F - d;
                ant.x = Mth.clamp(ant.x + dx / length * out, EDGE_MIN, EDGE_MAX);
                ant.z = Mth.clamp(ant.z + dz / length * out, EDGE_MIN, EDGE_MAX);
            }
        }
    }

    // --- The spots of each kind of site ---

    /** Foraging Site: beside the dirt, the stick and the bones; the finds go to the pile in the corner. */
    private static final float[][] FORAGING_LITTER = {{6.9F, 6.9F}, {7.0F, 4.4F}, {4.4F, 7.0F}, {11.0F, 5.6F}, {8.0F, 6.0F}, {7.2F, 11.6F}, {4.6F, 9.0F}};
    private static final float[][] FORAGING_PILE = {{9.2F, 9.2F}, {11.8F, 9.2F}, {9.2F, 11.8F}};
    /** Harvesting Site: beside the three mushrooms. */
    private static final float[][] MUSHROOMS = {{5.3F, 6.6F}, {6.4F, 4.2F}, {9.2F, 11.4F}, {11.9F, 8.2F}, {9.8F, 5.8F}, {12.8F, 6.0F}};
    /** Nether and End Foraging Sites: beside the two heaps. */
    private static final float[][] HEAPS = {{5.8F, 9.4F}, {6.2F, 11.4F}, {3.4F, 9.0F}, {11.4F, 10.2F}, {10.2F, 12.2F}};

    /** Where the work of this kind of site is: a spot picked afresh each time. */
    private float[] workSpot() {
        if (decor != null) {
            float[][] spots = decorSpots(decor, true);
            return jitter(spots[random.nextInt(spots.length)]);
        }
        return switch (kind) {
            // A leaf bit from the site's west or south edge.
            case HARVESTING_SITE -> random.nextBoolean() ? new float[] {2.8F, 6 + random.nextFloat() * 7} : new float[] {3 + random.nextFloat() * 6, 13.2F};
            // Into the portal, anywhere across its mouth.
            case NETHER_FORAGING_SITE, END_FORAGING_SITE -> new float[] {5.8F + random.nextFloat() * 4.4F, 4.4F};
            // The bowl's two long sides, under the rack.
            case LIQUID_CHAMBER -> new float[] {5.2F + random.nextFloat() * 5.6F, random.nextBoolean() ? 11.3F : 4.7F};
            // The litter, or now and then a patch of bare ground.
            default -> random.nextInt(3) == 0 ? new float[] {3 + random.nextFloat() * 5.5F, 3 + random.nextFloat() * 10}
                    : jitter(FORAGING_LITTER[random.nextInt(FORAGING_LITTER.length)]);
        };
    }

    /** Where what the ant got is taken. */
    private float[] deliverySpot() {
        if (decor != null) {
            float[][] spots = decorSpots(decor, false);
            return jitter(spots[random.nextInt(spots.length)]);
        }
        return switch (kind) {
            case HARVESTING_SITE -> jitter(MUSHROOMS[random.nextInt(MUSHROOMS.length)]);
            case NETHER_FORAGING_SITE, END_FORAGING_SITE -> jitter(HEAPS[random.nextInt(HEAPS.length)]);
            // Out to the site's edge, the way to the Storage.
            case LIQUID_CHAMBER -> random.nextBoolean() ? new float[] {random.nextBoolean() ? 2.8F : 13.2F, 3 + random.nextFloat() * 10}
                    : new float[] {3 + random.nextFloat() * 10, random.nextBoolean() ? 2.8F : 13.2F};
            default -> jitter(FORAGING_PILE[random.nextInt(FORAGING_PILE.length)]);
        };
    }

    private float[] jitter(float[] spot) {
        return new float[] {spot[0] + (random.nextFloat() - 0.5F) * 0.8F, spot[1] + (random.nextFloat() - 0.5F) * 0.8F};
    }

    private Work workThere() {
        if (decor != null) {
            return decor == DecorKind.CRYSTAL_GROTTO ? Work.TEND : Work.GATHER;
        }
        return switch (kind) {
            case NETHER_FORAGING_SITE, END_FORAGING_SITE -> Work.AWAY;
            case LIQUID_CHAMBER -> Work.FILL;
            default -> Work.GATHER;
        };
    }

    /** Ticks an ant spends where the work is: a quick pick-up of a leaf, a long search, a longer trip through the portal. */
    private int workTicks() {
        return switch (kind) {
            case HARVESTING_SITE -> 10 + random.nextInt(12);
            case NETHER_FORAGING_SITE, END_FORAGING_SITE -> 50 + random.nextInt(80);
            default -> 28 + random.nextInt(44);
        };
    }

    // --- The colony decorations (DataGen colonyDecor draws their props; keep in step) ---

    private static final Prop[] GALLERY_PROPS = {Prop.box(4, 4, 12.5F, 6.5F), Prop.box(10, 6.5F, 12.5F, 11.5F), Prop.box(3.5F, 8, 8.5F, 13)};
    private static final Prop[] GARDEN_PROPS = {Prop.box(3, 8.5F, 7.5F, 13), Prop.box(9, 3, 13, 6.5F), Prop.box(4, 4, 6, 6),
            Prop.box(10, 10, 11, 11)};
    private static final Prop[] LARDER_PROPS = {Prop.box(4.5F, 4, 10.5F, 11.5F), Prop.box(11, 11, 13.5F, 13.5F), Prop.box(11.5F, 2.5F, 13.5F, 4.5F),
            Prop.box(2.5F, 12, 4.5F, 13.5F)};
    private static final Prop[] GROTTO_PROPS = {Prop.box(4, 4, 9, 9), Prop.box(9.5F, 9.5F, 12.5F, 12.5F), Prop.box(11, 4.5F, 12, 5.5F),
            Prop.box(4, 11, 5, 12)};

    /** Where the ants go out to: the tunnel mouths, the moss, the big heap, the crystals. */
    private static final float[][][] DECOR_WORK = {
            {{3.1F, 5.5F}, {11.5F, 12.4F}, {9.3F, 10.5F}, {8, 3.1F}},
            {{8.4F, 10.8F}, {5.2F, 7.6F}, {8.1F, 4.8F}, {11, 7.4F}},
            {{7.5F, 3.1F}, {11.4F, 8}, {7.5F, 12.4F}, {3.6F, 8}},
            {{9.9F, 6.5F}, {6.5F, 9.9F}, {8.6F, 11}, {11, 8.6F}, {10.1F, 5}}};
    /** Where they take it: the open floor, the mushrooms, the small heaps, a quiet spot to groom. */
    private static final float[][][] DECOR_HOME = {
            {{3, 7.2F}, {13.2F, 8}, {9.5F, 12.8F}, {7, 7.3F}},
            {{6.9F, 5}, {5, 6.9F}, {9.1F, 10.5F}, {10.5F, 11.9F}},
            {{10.1F, 12.4F}, {10.6F, 3.5F}, {5.4F, 12.8F}, {12.6F, 8}},
            {{3.2F, 9}, {13, 7}, {7.5F, 12.8F}, {8, 3}}};

    private static Prop[] decorProps(DecorKind decor) {
        return switch (decor) {
            case TUNNEL_GALLERY -> GALLERY_PROPS;
            case FUNGUS_GARDEN -> GARDEN_PROPS;
            case SEED_LARDER -> LARDER_PROPS;
            case CRYSTAL_GROTTO -> GROTTO_PROPS;
        };
    }

    private static float[][] decorSpots(DecorKind decor, boolean work) {
        return (work ? DECOR_WORK : DECOR_HOME)[decor.ordinal()];
    }

    /** What an ant does where it takes its load: puts it down, tends a mushroom, or grooms among the crystals. */
    private static Work decorHomeWork(DecorKind decor) {
        return switch (decor) {
            case FUNGUS_GARDEN -> Work.TEND;
            case CRYSTAL_GROTTO -> Work.REST;
            default -> Work.DROP;
        };
    }

    // --- Following the site ---

    public void tick(StructureKind site, int count) {
        if (site != kind || decor != null) {
            kind = site;
            decor = null;
            regions = null;
            ants.clear();
        }
        run(count);
    }

    /** A colony decoration's ants (see the decorations' section below). */
    public void tick(DecorKind decoration, int count) {
        if (decoration != decor) {
            decor = decoration;
            regions = null;
            ants.clear();
        }
        run(count);
    }

    private void run(int count) {
        age++;
        while (ants.size() > count) {
            ants.remove(ants.size() - 1);
        }
        while (ants.size() < count) {
            ants.add(spawn());
        }
        for (Ant ant : ants) {
            step(ant);
            ant.prevWalk = ant.walk;
            ant.walk = Mth.approach(ant.walk, ant.moving ? 1 : 0, WALK_EASE);
        }
        leanAway();
    }

    private Ant spawn() {
        Ant ant = new Ant();
        ant.seed = random.nextFloat() * 10;
        float[] start = deliverySpot();
        start = clear(start, regionAt(start[0], start[1]));
        ant.x = ant.prevX = start[0];
        ant.z = ant.prevZ = start[1];
        ant.yaw = ant.prevYaw = random.nextFloat() * Mth.TWO_PI;
        // They set off one after another, not all at once.
        ant.work = Work.REST;
        ant.pause = ant.stay = 1 + random.nextInt(90);
        return ant;
    }

    private void step(Ant ant) {
        ant.prevX = ant.x;
        ant.prevZ = ant.z;
        ant.prevYaw = ant.yaw;
        ant.prevPhase = ant.phase;
        if (ant.pause > 0) {
            ant.pause--;
            ant.moving = false;
            // A load is put down partway through the stop.
            if (ant.loaded && ant.pause * 2 < ant.stay) {
                ant.loaded = false;
            }
            if (ant.pause == 0) {
                leave(ant);
            }
            return;
        }
        float dx = ant.targetX - ant.x;
        float dz = ant.targetZ - ant.z;
        if (dx * dx + dz * dz < SPEED * SPEED * 2.25F) {
            arrive(ant);
            return;
        }
        // Along its way round the props: on to the next point of it when the one it heads for is reached.
        // Pushed off its line by another ant, it works out its way again.
        if (ant.route.length == 0 || age % 8 == 0 && !straight(ant.x, ant.z, ant.aimX, ant.aimZ)) {
            route(ant);
        }
        if (Mth.square(ant.aimX - ant.x) + Mth.square(ant.aimZ - ant.z) < WAYPOINT * WAYPOINT && ant.leg < ant.route.length / 2 - 1) {
            ant.leg++;
            aimOn(ant);
        }
        float ax = ant.aimX - ant.x;
        float az = ant.aimZ - ant.z;
        // It turns toward where it heads; close to it, straight at it, so it does not circle round the spot.
        float aim = (float) Math.atan2(-ax, -az);
        ant.yaw = ax * ax + az * az < WAYPOINT * WAYPOINT ? aim : Geometry.rotLerpRad(0.3F, ant.yaw, aim);
        ant.x = Mth.clamp(ant.x - Mth.sin(ant.yaw) * SPEED, EDGE_MIN, EDGE_MAX);
        ant.z = Mth.clamp(ant.z - Mth.cos(ant.yaw) * SPEED, EDGE_MIN, EDGE_MAX);
        unstick(ant);
        ant.moving = true;
        ant.phase += SPEED * 6.5F;
    }

    private void arrive(Ant ant) {
        if (ant.outbound) {
            ant.work = workThere();
            ant.pause = ant.stay = workTicks();
        } else if (decor != null) {
            ant.work = decorHomeWork(decor);
            ant.pause = ant.stay = ant.work == Work.DROP ? 12 + random.nextInt(10) : 40 + random.nextInt(50);
        } else {
            ant.work = kind == StructureKind.HARVESTING_SITE ? Work.TEND : Work.DROP;
            ant.pause = ant.stay = kind == StructureKind.HARVESTING_SITE ? 40 + random.nextInt(50) : 12 + random.nextInt(10);
        }
    }

    /** Its stop is over: on with the other half of the trip, or, home with nothing to carry, a rest first now and then. */
    private void leave(Ant ant) {
        if (!ant.outbound && ant.work != Work.REST && random.nextInt(4) == 0) {
            ant.work = Work.REST;
            ant.pause = ant.stay = 30 + random.nextInt(70);
            return;
        }
        boolean wasResting = ant.work == Work.REST && ant.outbound;
        ant.outbound = wasResting || !ant.outbound;
        ant.loaded = !ant.outbound;
        ant.work = Work.NONE;
        // Clear of the props, on the ant's own stretch of floor.
        int region = regionAt(ant.x, ant.z);
        float[] spot = clear(ant.outbound ? workSpot() : deliverySpot(), region);
        for (int attempt = 0; attempt < 8 && taken(spot, ant); attempt++) {
            spot = clear(ant.outbound ? workSpot() : deliverySpot(), region);
        }
        ant.targetX = spot[0];
        ant.targetZ = spot[1];
        route(ant);
    }

    /** Whether another ant stands on a spot or is on its way to it (ants through the portal take up no room). */
    private boolean taken(float[] spot, Ant asking) {
        if (kind.expedition() && asking.outbound) {
            return false;
        }
        for (Ant other : ants) {
            if (other == asking || other.away()) {
                continue;
            }
            boolean standing = other.pause > 0 && Mth.square(other.x - spot[0]) + Mth.square(other.z - spot[1]) < TAKEN * TAKEN;
            boolean coming = other.pause == 0 && Mth.square(other.targetX - spot[0]) + Mth.square(other.targetZ - spot[1]) < TAKEN * TAKEN;
            if (standing || coming) {
                return true;
            }
        }
        return false;
    }

    /**
     * A walking ant leans away from any ant close by, to the side, and keeps walking: they go round each other, brushing
     * at most. An ant that has stopped stays where it is.
     */
    private void leanAway() {
        for (Ant ant : ants) {
            if (!ant.moving) {
                continue;
            }
            float rightX = Mth.cos(ant.yaw);
            float rightZ = -Mth.sin(ant.yaw);
            for (Ant other : ants) {
                if (other == ant || other.away()) {
                    continue;
                }
                float dx = other.x - ant.x;
                float dz = other.z - ant.z;
                float distance = Mth.sqrt(dx * dx + dz * dz);
                if (distance >= NEAR) {
                    continue;
                }
                // To the right when the other is on its left or dead ahead, to the left otherwise.
                float side = dx * rightX + dz * rightZ > 0.05F ? -1 : 1;
                float lean = LEAN * (1 - distance / NEAR) * side;
                ant.x = Mth.clamp(ant.x + rightX * lean, EDGE_MIN, EDGE_MAX);
                ant.z = Mth.clamp(ant.z + rightZ * lean, EDGE_MIN, EDGE_MAX);
            }
        }
    }
}
