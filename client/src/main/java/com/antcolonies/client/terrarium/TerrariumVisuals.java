package com.antcolonies.client.terrarium;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.antcolonies.client.renderer.FlatGround;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.client.renderer.Geometry;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * The ants drawn in one Formicarium on the ground: client-only actors that follow the synced colony. Each is on a glass
 * side (face 0 to 3: north, east, south, west) or on the surface ({@link #SURFACE}).
 */
public final class TerrariumVisuals {
    public static final int SURFACE = 4;

    public enum Task {
        CARRY, FARM, CLEAN, NURSE, PATROL, IDLE
    }

    public enum Action {
        NONE, GROOM, FEED, TEND
    }

    public static final class Actor {
        public int face;
        public Caste caste = Caste.WORKER;
        public boolean former;
        public Task task = Task.IDLE;
        public int carry;
        // On a glass side: the edge walked, from which node, and how far along.
        int from;
        TunnelLayout.Edge edge;
        float t;
        float speed;
        public float u;
        public float v;
        public float prevU;
        public float prevV;
        // On the surface.
        public float x;
        public float z;
        public float prevX;
        public float prevZ;
        float targetX;
        float targetZ;
        public float yaw;
        public float prevYaw;
        public float pitch;
        public float prevPitch;
        public boolean facingPositive = true;
        public int pause;
        public Action action = Action.NONE;
        public float phase;
        public float prevPhase;
        public float seed;
        public boolean moving;
        // On the surface: the corner a patrol walks to next.
        int corner;
        /** How far into its walk, 0 standing to 1 walking, eased so the legs do not snap; and the tick before. */
        public float walk;
        public float prevWalk;
        /** The side it goes to next (-1 none): it walks out by an entrance first. */
        int nextFace = -1;
        /** No longer needed: it walks out by an entrance and is gone. */
        boolean retiring;
        /** On the surface, on its way to an entrance mound to go down (or away). */
        boolean leaving;
        boolean gone;
    }

    /** One walking pace for every ant on the surface, px a tick. */
    private static final float SURFACE_SPEED = 0.11F;
    /** How near another ant has to be for a walking ant to lean away from it, px: closer than this they may brush. */
    private static final float SURFACE_GAP = 2.2F;
    /** The most it leans aside in a tick, px: it goes round the other, it is not pushed. */
    private static final float SURFACE_YIELD = 0.05F;
    private static final float SURFACE_MIN = 2.2F;
    private static final float SURFACE_MAX = 13.8F;
    /** How much of its walk an ant takes up or puts down a tick: about four ticks from standing to walking. */
    private static final float WALK_EASE = 0.25F;

    /** A brood or store item lying in a chamber: u, v on the front or a side face. */
    public record Item(int face, float u, float v, float size, int kind) {}

    public static final int EGG = 0;
    public static final int LARVA = 1;
    public static final int CRUMB = 2;

    private final long seed;
    private final RandomSource random;
    public final TunnelLayout[] faces = new TunnelLayout[4];
    public final List<Actor> actors = new ArrayList<>();
    public final List<Item> items = new ArrayList<>();
    public int frontFace;
    /** What stands on the surface: the entrance mounds (x, z) and a farming species' mushrooms (x, z, height). */
    public final List<float[]> mounds = new ArrayList<>();
    public final List<float[]> mushrooms = new ArrayList<>();
    /** Changes whenever the mounds or mushrooms do, and differs between any two visuals (the renderer keeps the surface by it). */
    public int surfaceVersion = ++surfaceVersions;
    private static int surfaceVersions;
    private boolean garden;
    public int stage = -1;
    public int carryColor = 0xFFD9B26A;
    public float queenPhase;
    public boolean queenLaying;
    /** The Queen on her chamber's floor: her offset from the chamber's middle (u, px), how far she has walked, her facing. */
    public float queenOffset;
    public float prevQueenOffset;
    public float queenWalked;
    public float prevQueenWalked;
    public boolean queenRight = true;
    public boolean queenMoving;
    private float queenTarget;
    private float queenRange;
    private int queenRest = 60;
    public int eggFlash;
    public float evolutionGlow;
    private int itemsHash;
    private int compositionHash;
    private long age;
    private final int[][] distances = new int[4 * TunnelLayout.ChamberType.values().length][];

    /** The Formicarium's position, so its surface decor looks the same every session. */
    public long seed() {
        return seed;
    }

    public TerrariumVisuals(long seed, int frontFace) {
        this.seed = seed;
        this.random = RandomSource.create(seed);
        this.frontFace = frontFace;
    }

    // --- Following the colony ---

    public void tick(TerrariumBlockEntity terrarium, boolean animate) {
        age++;
        Colony colony = terrarium.colony();
        if (colony.stage() != stage) {
            stage = colony.stage();
            for (int face = 0; face < 4; face++) {
                faces[face] = TunnelLayout.create(seed, face, face == frontFace, stage);
            }
            Arrays.fill(distances, null);
            mounds.clear();
            surfaceVersion = ++surfaceVersions;
            // The tunnels were dug anew: each ant in them goes on from the nearest crossing of its side's new layout.
            for (Actor actor : actors) {
                if (actor.face >= 0 && actor.face < SURFACE) {
                    resume(actor);
                }
            }
            int chamber = faces[frontFace].find(TunnelLayout.ChamberType.QUEEN);
            // Her chamber's floor is about 0.7 of its width; she is 3.7 px long.
            queenRange = chamber < 0 ? 0 : Math.max(0, faces[frontFace].nodes.get(chamber).radiusU() * 0.7F - 1.85F);
            queenOffset = prevQueenOffset = Mth.clamp(queenOffset, -queenRange, queenRange);
            queenTarget = queenOffset;
            compositionHash = 0;
            itemsHash = 0;
        }
        if (age % 20 == 1) {
            updateComposition(colony);
            updateItems(colony);
        }
        queenLaying = colony.activity().laying() && colony.queen() != null;
        queenPhase += queenLaying ? 1.0F : 0.4F;
        if (animate) {
            walkQueen();
        }
        if (queenLaying && age % 60 == 0) {
            eggFlash = 20;
        }
        if (eggFlash > 0) {
            eggFlash--;
        }
        if (evolutionGlow > 0) {
            evolutionGlow = Math.max(0, evolutionGlow - 0.01F);
        }
        if (!animate) {
            // Unseen ants never walk out, so those no longer needed go at once rather than piling up.
            actors.removeIf(actor -> actor.retiring);
            return;
        }
        float hunger = colony.activity().starving() ? 0.45F : 1;
        for (Actor actor : actors) {
            if (actor.face == SURFACE) {
                tickSurface(actor, hunger);
            } else {
                tickFace(actor, hunger);
            }
            actor.prevWalk = actor.walk;
            actor.walk = Mth.approach(actor.walk, actor.moving ? 1 : 0, WALK_EASE);
        }
        actors.removeIf(actor -> actor.gone);
        giveWay();
        meet();
    }

    /** Lays out the surface: the entrance mounds, and from stage 2 the fungus garden of a species that farms. */
    private void layoutSurface(boolean farmers) {
        garden = farmers;
        surfaceVersion = ++surfaceVersions;
        mounds.clear();
        mushrooms.clear();
        RandomSource placement = RandomSource.create(seed);
        for (int i = 0; i < 2 + Math.min(2, stage); i++) {
            mounds.add(new float[] {4 + placement.nextFloat() * 8, 4 + placement.nextFloat() * 8});
        }
        if (farmers && stage >= 2) {
            for (int i = 0; i < 2 + stage; i++) {
                mushrooms.add(new float[] {3 + placement.nextFloat() * 10, 3 + placement.nextFloat() * 10, 0.8F + placement.nextFloat() * 0.8F});
            }
        }
    }

    private void updateComposition(Colony colony) {
        long adults = colony.adults();
        int max = AntConfig.client(AntConfig.MAX_VISUAL_ANTS);
        int count = adults <= 0 ? 0 : (int) Math.min(max, Math.round(3 + 7 * Math.log10(1 + adults)));
        count = (int) Math.min(count, adults);
        // Hunter species: a third of the ants drawn with the big-jawed look; colonies have no soldiers otherwise.
        AntSpecies kind = ClientSpecies.get(colony.species());
        int soldiers = kind != null && kind.canHunt() ? count / 3 : 0;
        boolean farming = kind != null && kind.canFarm();
        if (mounds.isEmpty() || farming != garden) {
            layoutSurface(farming);
        }
        Colony.Activity activity = colony.activity();
        float conversion = (float) colony.conversion();
        int hash = count * 31 + soldiers;
        hash = hash * 31 + Math.round(activity.scavenging() * 10) + Math.round(activity.farming() * 10) * 7
                + Math.round(activity.maintenance() * 10) * 13;
        hash = hash * 31 + Math.round(conversion * 10) + colony.species().hashCode();
        if (hash == compositionHash) {
            return;
        }
        compositionHash = hash;
        AntSpecies species = ClientSpecies.get(colony.species());
        AntLook look = species == null ? AntLook.UNKNOWN : species.look();
        carryColor = look.crystal().map(c -> 0xFF000000 | c).orElse(0xFFD9B26A);
        boolean farmers = species != null && species.canFarm();
        // Keep the ants already walking where possible: new ones come in by an entrance, those too many go out by one.
        List<Actor> staying = new ArrayList<>();
        for (Actor actor : actors) {
            if (!actor.retiring) {
                staying.add(actor);
            }
        }
        while (staying.size() > count) {
            Actor actor = staying.remove(staying.size() - 1);
            actor.retiring = true;
            actor.nextFace = -1;
        }
        while (staying.size() < count) {
            Actor actor = spawn();
            actors.add(actor);
            staying.add(actor);
        }
        float working = activity.scavenging() + activity.processing();
        for (int i = 0; i < staying.size(); i++) {
            Actor actor = staying.get(i);
            boolean soldier = i < soldiers;
            actor.caste = soldier ? Caste.SOLDIER : Caste.WORKER;
            actor.former = colony.formerSpecies() != null && (i * 0.618F + 0.3F) % 1 >= conversion;
            float roll = (i * 0.381966F + 0.17F) % 1;
            Task task;
            if (soldier) {
                task = Task.PATROL;
            } else if (roll < Math.max(0.15F, working * 1.5F)) {
                task = Task.CARRY;
            } else if (farmers && roll < 0.15F + activity.farming() * 2) {
                task = Task.FARM;
            } else if (roll < 0.62F) {
                task = Task.NURSE;
            } else if (roll < 0.8F) {
                task = Task.CLEAN;
            } else {
                task = Task.IDLE;
            }
            if (actor.task != task) {
                actor.task = task;
                actor.carry = 0;
            }
            boolean surface = task == Task.PATROL || task == Task.FARM || task == Task.CARRY && i % 3 == 0 || task == Task.IDLE && i % 2 == 0;
            int face = surface ? SURFACE : task == Task.NURSE ? frontFace : (i % 4);
            if (actor.face < 0) {
                enter(actor, face);
            } else if (actor.face != face) {
                // It finishes its way: out by the nearest entrance, then on to its new side.
                actor.nextFace = face;
            } else {
                actor.nextFace = -1;
                actor.leaving = false;
            }
        }
    }

    private Actor spawn() {
        Actor actor = new Actor();
        actor.seed = random.nextFloat() * 10;
        actor.speed = 0.09F + random.nextFloat() * 0.06F;
        actor.face = -1;
        return actor;
    }

    /** An ant comes onto a side or the surface: up out of an entrance beside a mound, or in at the side's entrance. */
    private void enter(Actor actor, int face) {
        actor.face = face;
        actor.nextFace = -1;
        actor.leaving = false;
        if (face == SURFACE) {
            float[] mound = mounds.isEmpty() ? new float[] {8, 8} : mounds.get(random.nextInt(mounds.size()));
            actor.x = Mth.clamp(mound[0] + (random.nextFloat() - 0.5F) * 1.6F, SURFACE_MIN, SURFACE_MAX);
            actor.z = Mth.clamp(mound[1] + (random.nextFloat() - 0.5F) * 1.6F, SURFACE_MIN, SURFACE_MAX);
            actor.prevX = actor.x;
            actor.prevZ = actor.z;
            actor.carry = 0;
            actor.corner = random.nextInt(4);
            pickSurfaceTarget(actor);
            return;
        }
        TunnelLayout layout = faces[face];
        int entrance = layout.find(TunnelLayout.ChamberType.ENTRANCE);
        startAt(actor, layout, entrance >= 0 ? entrance : layout.edges.get(random.nextInt(layout.edges.size())).a());
    }

    /** After the tunnels change: on from the crossing nearest to where it was. */
    private void resume(Actor actor) {
        TunnelLayout layout = faces[actor.face];
        int nearest = 0;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < layout.nodes.size(); i++) {
            TunnelLayout.Node node = layout.nodes.get(i);
            float d = Mth.square(node.u() - actor.u) + Mth.square(node.v() - actor.v);
            if (d < best) {
                best = d;
                nearest = i;
            }
        }
        startAt(actor, layout, nearest);
    }

    /** Stands an ant at a node of a side, setting off along one of its tunnels. */
    private void startAt(Actor actor, TunnelLayout layout, int node) {
        List<TunnelLayout.Edge> exits = layout.edgesAt(node);
        actor.edge = exits.isEmpty() ? layout.edges.get(random.nextInt(layout.edges.size())) : exits.get(random.nextInt(exits.size()));
        actor.from = exits.isEmpty() ? actor.edge.a() : node;
        actor.t = 0;
        float[] point = layout.point(actor.edge, actor.from, 0, new float[2]);
        actor.u = actor.prevU = point[0];
        actor.v = actor.prevV = point[1];
    }

    private void updateItems(Colony colony) {
        int eggs = colony.eggs() <= 0 ? 0 : (int) Math.min(18, Math.round(2 + 4 * Math.log10(1 + colony.eggs())));
        int larvae = colony.larvae() <= 0 ? 0 : (int) Math.min(14, Math.round(1 + 3.5 * Math.log10(1 + colony.larvae())));
        double capacity = Math.max(1, colony.stats().foodCapacity());
        int crumbs = colony.food() <= 0 ? 0 : (int) Math.min(16, Math.ceil(16 * Math.sqrt(colony.food() / capacity)));
        int hash = eggs * 961 + larvae * 31 + crumbs;
        if (hash == itemsHash) {
            return;
        }
        itemsHash = hash;
        items.clear();
        RandomSource placement = RandomSource.create(seed ^ 0x5DEECE66DL);
        scatter(placement, TunnelLayout.ChamberType.BROOD, eggs, EGG, 0.55F);
        scatter(placement, TunnelLayout.ChamberType.BROOD, larvae, LARVA, 0.75F);
        scatter(placement, TunnelLayout.ChamberType.FOOD, crumbs, CRUMB, 0.6F);
    }

    private void scatter(RandomSource placement, TunnelLayout.ChamberType type, int count, int kind, float size) {
        List<int[]> chambers = new ArrayList<>();
        for (int face = 0; face < 4; face++) {
            TunnelLayout layout = faces[face];
            for (int i = 0; i < layout.nodes.size(); i++) {
                if (layout.nodes.get(i).type() == type) {
                    chambers.add(new int[] {face, i});
                }
            }
        }
        if (chambers.isEmpty()) {
            return;
        }
        for (int n = 0; n < count; n++) {
            int[] chamber = chambers.get(n % chambers.size());
            TunnelLayout.Node node = faces[chamber[0]].nodes.get(chamber[1]);
            float u = node.u() + (placement.nextFloat() - 0.5F) * node.radiusU() * 1.6F;
            // On the chamber's floor, piled a little.
            float v = FlatGround.chamberFloor(node.v(), node.radiusV()) + size * 0.5F
                    + placement.nextFloat() * node.radiusV() * 0.6F;
            items.add(new Item(chamber[0], u, v, size * (0.85F + placement.nextFloat() * 0.3F), kind));
        }
    }

    // --- Walking the tunnels ---

    private void tickFace(Actor actor, float hunger) {
        actor.prevU = actor.u;
        actor.prevV = actor.v;
        actor.prevPhase = actor.phase;
        actor.prevPitch = actor.pitch;
        if (actor.pause > 0) {
            actor.pause--;
            actor.moving = false;
            if (actor.pause == 0) {
                actor.action = Action.NONE;
            }
            return;
        }
        TunnelLayout layout = faces[actor.face];
        float length = Math.max(0.5F, layout.length(actor.edge));
        float step = actor.speed * hunger * (actor.carry != 0 ? 0.8F : 1);
        actor.t += step / length;
        if (actor.t >= 1) {
            int side = actor.face;
            arrive(actor, layout, actor.edge.other(actor.from));
            if (actor.gone || actor.face != side) {
                actor.moving = false;
                return;
            }
        }
        float[] point = layout.point(actor.edge, actor.from, Math.min(1, actor.t), new float[2]);
        float du = point[0] - actor.u;
        float dv = point[1] - actor.v;
        actor.u = point[0];
        actor.v = point[1];
        if (Math.abs(du) > 1e-4F || Math.abs(dv) > 1e-4F) {
            actor.facingPositive = du >= 0;
            actor.pitch = (float) Math.atan2(dv, Math.abs(du));
        }
        actor.moving = true;
        actor.phase += step * 6.5F;
    }

    private void arrive(Actor actor, TunnelLayout layout, int node) {
        TunnelLayout.ChamberType type = layout.nodes.get(node).type();
        boolean out = actor.retiring || actor.nextFace >= 0;
        if (out && (type == TunnelLayout.ChamberType.ENTRANCE || layout.find(TunnelLayout.ChamberType.ENTRANCE) < 0)) {
            // Out by the entrance: gone, or on to its new side.
            if (actor.retiring) {
                actor.gone = true;
            } else {
                enter(actor, actor.nextFace);
            }
            return;
        }
        // Jobs: pick up or drop what the task is about.
        switch (actor.task) {
            case CARRY, FARM -> {
                if (type == TunnelLayout.ChamberType.ENTRANCE) {
                    actor.carry = actor.task == Task.FARM ? 0xFF5DAA3C : carryColor;
                } else if (type == TunnelLayout.ChamberType.FOOD || type == TunnelLayout.ChamberType.QUEEN) {
                    actor.carry = 0;
                }
            }
            case NURSE -> {
                if (type == TunnelLayout.ChamberType.QUEEN) {
                    actor.carry = 0xFFF4F0E2;
                } else if (type == TunnelLayout.ChamberType.BROOD) {
                    actor.carry = 0;
                    pause(actor, 25 + random.nextInt(30), Action.TEND);
                }
            }
            case CLEAN -> {
                if (type == TunnelLayout.ChamberType.GALLERY || type == TunnelLayout.ChamberType.BROOD) {
                    actor.carry = 0xFF5A3D25;
                } else if (type == TunnelLayout.ChamberType.ENTRANCE || type == TunnelLayout.ChamberType.WASTE) {
                    actor.carry = 0;
                }
            }
            default -> {
            }
        }
        if (actor.pause == 0 && random.nextFloat() < 0.18F) {
            pause(actor, 15 + random.nextInt(40), random.nextBoolean() ? Action.GROOM : Action.NONE);
        }
        TunnelLayout.ChamberType goal = goal(actor);
        List<TunnelLayout.Edge> exits = layout.edgesAt(node);
        TunnelLayout.Edge next = actor.edge;
        if (!exits.isEmpty()) {
            if (goal != null && (out || random.nextFloat() < 0.8F)) {
                int[] distance = distances(actor.face, goal);
                int best = Integer.MAX_VALUE;
                for (TunnelLayout.Edge exit : exits) {
                    int d = distance[exit.other(node)];
                    if (d < best || d == best && random.nextBoolean()) {
                        best = d;
                        next = exit;
                    }
                }
            } else {
                next = exits.get(random.nextInt(exits.size()));
                if (next == actor.edge && exits.size() > 1) {
                    next = exits.get((exits.indexOf(next) + 1) % exits.size());
                }
            }
        }
        actor.edge = next;
        actor.from = node;
        actor.t = 0;
    }

    private static TunnelLayout.ChamberType goal(Actor actor) {
        if (actor.retiring || actor.nextFace >= 0) {
            return TunnelLayout.ChamberType.ENTRANCE;
        }
        return switch (actor.task) {
            case CARRY, FARM -> actor.carry != 0 ? TunnelLayout.ChamberType.FOOD : TunnelLayout.ChamberType.ENTRANCE;
            case NURSE -> actor.carry != 0 ? TunnelLayout.ChamberType.BROOD : TunnelLayout.ChamberType.QUEEN;
            case CLEAN -> actor.carry != 0 ? TunnelLayout.ChamberType.ENTRANCE : TunnelLayout.ChamberType.GALLERY;
            default -> null;
        };
    }

    /** Steps from each node of a face to the nearest chamber of a type (or anywhere, when there is none). */
    private int[] distances(int face, TunnelLayout.ChamberType type) {
        int key = face * TunnelLayout.ChamberType.values().length + type.ordinal();
        if (distances[key] != null) {
            return distances[key];
        }
        TunnelLayout layout = faces[face];
        int[] distance = new int[layout.nodes.size()];
        Arrays.fill(distance, Integer.MAX_VALUE / 2);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < layout.nodes.size(); i++) {
            if (layout.nodes.get(i).type() == type) {
                distance[i] = 0;
                queue.add(i);
            }
        }
        if (queue.isEmpty()) {
            Arrays.fill(distance, 0);
        }
        while (!queue.isEmpty()) {
            int node = queue.poll();
            for (TunnelLayout.Edge edge : layout.edgesAt(node)) {
                int other = edge.other(node);
                if (distance[other] > distance[node] + 1) {
                    distance[other] = distance[node] + 1;
                    queue.add(other);
                }
            }
        }
        distances[key] = distance;
        return distance;
    }

    private void pause(Actor actor, int ticks, Action action) {
        actor.pause = ticks;
        actor.action = action;
    }

    private void meet() {
        if (age % 5 != 0) {
            return;
        }
        for (int i = 0; i < actors.size(); i++) {
            Actor a = actors.get(i);
            if (a.face == SURFACE || a.pause > 0) {
                continue;
            }
            for (int j = i + 1; j < actors.size(); j++) {
                Actor b = actors.get(j);
                if (b.face != a.face || b.pause > 0) {
                    continue;
                }
                float du = a.u - b.u;
                float dv = a.v - b.v;
                if (du * du + dv * dv < 1.1F && random.nextFloat() < 0.35F) {
                    int ticks = 20 + random.nextInt(20);
                    pause(a, ticks, Action.FEED);
                    pause(b, ticks, Action.FEED);
                    // Face each other.
                    a.facingPositive = b.u > a.u;
                    b.facingPositive = a.u > b.u;
                    a.pitch = 0;
                    b.pitch = 0;
                }
            }
        }
    }

    // --- The surface ---

    private void tickSurface(Actor actor, float hunger) {
        actor.prevX = actor.x;
        actor.prevZ = actor.z;
        actor.prevYaw = actor.yaw;
        actor.prevPhase = actor.phase;
        if (actor.pause > 0) {
            actor.pause--;
            actor.moving = false;
            if (actor.pause == 0) {
                actor.action = Action.NONE;
            }
            return;
        }
        if ((actor.retiring || actor.nextFace >= 0) && !actor.leaving) {
            // Down the nearest entrance mound.
            actor.leaving = true;
            float[] mound = nearestMound(actor.x, actor.z);
            actor.targetX = mound[0];
            actor.targetZ = mound[1];
        }
        float dx = actor.targetX - actor.x;
        float dz = actor.targetZ - actor.z;
        float distance = Mth.sqrt(dx * dx + dz * dz);
        float speed = SURFACE_SPEED * hunger;
        if (distance < speed * 1.5F) {
            arrive(actor);
            return;
        }
        float targetYaw = (float) Math.atan2(-dx, -dz);
        actor.yaw = Geometry.rotLerpRad(0.25F, actor.yaw, targetYaw);
        actor.x += -Mth.sin(actor.yaw) * speed;
        actor.z += -Mth.cos(actor.yaw) * speed;
        actor.x = Mth.clamp(actor.x, SURFACE_MIN, SURFACE_MAX);
        actor.z = Mth.clamp(actor.z, SURFACE_MIN, SURFACE_MAX);
        actor.moving = true;
        actor.phase += speed * 6.5F;
    }

    /** An ant reached its spot on the surface: it does there what its task is, and gets the next spot to go to. */
    private void arrive(Actor actor) {
        if (actor.leaving) {
            if (actor.retiring) {
                actor.gone = true;
            } else {
                enter(actor, actor.nextFace);
            }
            return;
        }
        switch (actor.task) {
            case CARRY, FARM -> {
                if (actor.carry != 0) {
                    // Home with its load: put down at the entrance, or worked into a mushroom's bed.
                    actor.carry = 0;
                    pause(actor, actor.task == Task.FARM && !mushrooms.isEmpty() ? 50 : 16, actor.task == Task.FARM ? Action.TEND : Action.FEED);
                } else {
                    // At the edge: it picks up what it came for.
                    actor.carry = actor.task == Task.FARM ? 0xFF5DAA3C : carryColor;
                    pause(actor, 24, Action.TEND);
                }
            }
            case PATROL -> {
                actor.corner = (actor.corner + 1) % 4;
                pause(actor, 24 + random.nextInt(30), Action.NONE);
            }
            default -> pause(actor, 70 + random.nextInt(90), Action.GROOM);
        }
        pickSurfaceTarget(actor);
    }

    /**
     * Where a surface ant goes next. Foragers go out to the edge and come home to an entrance mound with their find;
     * farmers bring leaves to their mushrooms; soldiers walk the edge corner by corner; the rest rest beside a mound.
     */
    private void pickSurfaceTarget(Actor actor) {
        if (actor.task == Task.PATROL) {
            // Two lanes, by the ant, so two soldiers on the round do not walk in each other's steps.
            float inset = actor.seed % 2 < 1 ? 2.8F : 4.4F;
            actor.targetX = actor.corner == 1 || actor.corner == 2 ? 16 - inset : inset;
            actor.targetZ = actor.corner >= 2 ? 16 - inset : inset;
        } else if ((actor.task == Task.CARRY || actor.task == Task.FARM) && actor.carry == 0) {
            float along = 3 + random.nextFloat() * 10;
            boolean far = random.nextBoolean();
            if (random.nextBoolean()) {
                actor.targetX = far ? SURFACE_MAX - 0.2F : SURFACE_MIN + 0.2F;
                actor.targetZ = along;
            } else {
                actor.targetX = along;
                actor.targetZ = far ? SURFACE_MAX - 0.2F : SURFACE_MIN + 0.2F;
            }
        } else {
            List<float[]> spots = actor.task == Task.FARM && !mushrooms.isEmpty() ? mushrooms : mounds;
            // Beside a mound or a mushroom, on any side; one where no other ant stands or is headed, if it finds one.
            for (int attempt = 0; attempt < 6; attempt++) {
                float[] spot = spots.isEmpty() ? new float[] {8, 8} : spots.get(random.nextInt(spots.size()));
                float angle = random.nextFloat() * Mth.TWO_PI;
                actor.targetX = Mth.clamp(spot[0] + Mth.cos(angle) * 1.7F, SURFACE_MIN, SURFACE_MAX);
                actor.targetZ = Mth.clamp(spot[1] + Mth.sin(angle) * 1.7F, SURFACE_MIN, SURFACE_MAX);
                if (!taken(actor.targetX, actor.targetZ, actor)) {
                    break;
                }
            }
        }
    }

    /**
     * A walking ant on the surface leans away from any ant close by, to the side, and keeps walking: they go round each
     * other, brushing at most. An ant that has stopped stays where it is; nobody is pushed.
     */
    private void giveWay() {
        for (Actor actor : actors) {
            if (actor.face != SURFACE || !actor.moving) {
                continue;
            }
            float rightX = Mth.cos(actor.yaw);
            float rightZ = -Mth.sin(actor.yaw);
            for (Actor other : actors) {
                if (other == actor || other.face != SURFACE) {
                    continue;
                }
                float dx = other.x - actor.x;
                float dz = other.z - actor.z;
                float distance = Mth.sqrt(dx * dx + dz * dz);
                if (distance >= SURFACE_GAP) {
                    continue;
                }
                // To the right when the other is on its left or dead ahead, to the left otherwise.
                float side = dx * rightX + dz * rightZ > 0.05F ? -1 : 1;
                float lean = SURFACE_YIELD * (1 - distance / SURFACE_GAP) * side;
                actor.x = Mth.clamp(actor.x + rightX * lean, SURFACE_MIN, SURFACE_MAX);
                actor.z = Mth.clamp(actor.z + rightZ * lean, SURFACE_MIN, SURFACE_MAX);
            }
        }
    }

    private float[] nearestMound(float x, float z) {
        float[] nearest = {8, 8};
        float best = Float.MAX_VALUE;
        for (float[] mound : mounds) {
            float d = Mth.square(mound[0] - x) + Mth.square(mound[1] - z);
            if (d < best) {
                best = d;
                nearest = mound;
            }
        }
        return nearest;
    }

    /** Whether another surface ant stands on a spot or is on its way to it. */
    private boolean taken(float x, float z, Actor asking) {
        for (Actor other : actors) {
            if (other == asking || other.face != SURFACE) {
                continue;
            }
            float atX = other.pause > 0 ? other.x : other.targetX;
            float atZ = other.pause > 0 ? other.z : other.targetZ;
            if (Mth.square(atX - x) + Mth.square(atZ - z) < 1.8F * 1.8F) {
                return true;
            }
        }
        return false;
    }

    public void evolved() {
        evolutionGlow = 1;
    }

    private void walkQueen() {
        prevQueenOffset = queenOffset;
        prevQueenWalked = queenWalked;
        if (queenRest > 0) {
            queenRest--;
            queenMoving = false;
            if (queenRest == 0) {
                queenTarget = queenOffset;
                for (int attempt = 0; attempt < 6 && Math.abs(queenTarget - queenOffset) < Math.min(1, queenRange); attempt++) {
                    queenTarget = (random.nextFloat() * 2 - 1) * queenRange;
                }
            }
            return;
        }
        float step = queenLaying ? 0.018F : 0.025F;
        float left = queenTarget - queenOffset;
        if (Math.abs(left) <= step) {
            queenWalked += Math.abs(left);
            queenOffset = queenTarget;
            queenMoving = false;
            queenRest = (queenLaying ? 120 : 50) + random.nextInt(120);
            return;
        }
        queenRight = left > 0;
        queenOffset += Math.signum(left) * step;
        queenWalked += step;
        queenMoving = true;
    }
}
