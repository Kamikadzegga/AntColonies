package com.antcolonies.client.renderer;

import java.util.ArrayList;
import java.util.List;

import com.antcolonies.client.terrarium.TunnelLayout;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A flat colony block's soil, tunnels and trails as kept quads, and its shape. Made again only when an input changes:
 * the block's own state, the states of the four blocks beside it, the soil's colours (the colony's climate) and, for the
 * Formicarium, its tunnel layouts. Light and the camera are not kept: they are read every frame.
 */
public final class FlatGroundCache {
    /** The shape the kept quads were made from, and the one extracted to compare with it. */
    private final FlatGround.Shape shape = new FlatGround.Shape();
    private final FlatGround.Shape extracted = new FlatGround.Shape();
    /** The block states the shape was extracted from: the four beside it (north, east, south, west), then its own. */
    private final @Nullable BlockState[] madeFrom = new BlockState[5];
    private final @Nullable BlockState[] around = new BlockState[4];
    private final BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
    private long extractedAt = Long.MIN_VALUE;
    private int soil;
    private int top;
    private final @Nullable TunnelLayout[] layouts = new TunnelLayout[4];
    private boolean made;
    /** Goes up each time the kept quads are made again (for tests). */
    private int builds;

    /** The soil's face behind each outer glass, and the tunnels cut into it. */
    private final Geometry.Recording[] sides = new Geometry.Recording[4];
    private final Geometry.Recording[] tunnels = new Geometry.Recording[4];
    /** The inner corners' walls and the soil's top. */
    private final Geometry.Recording rest = new Geometry.Recording();
    /** The trails to the joined blocks (and the Formicarium's entrance where they meet), and the same with fewer bends for far away. */
    private final Geometry.Recording trails = new Geometry.Recording();
    private final Geometry.Recording farTrails = new Geometry.Recording();
    private boolean farTrailsMade;
    /** Drawn from far away: past {@link #FAR_FROM} blocks, back to near only within {@link #NEAR_WITHIN} (no flicker at the line). */
    private boolean far;
    private static final double FAR_FROM = 32;
    private static final double NEAR_WITHIN = 28;
    private boolean formicarium;
    /**
     * The Formicarium's surface (mounds, a garden's mushrooms, crystals) and its crystals' glow, made again when the
     * mounds or mushrooms change (TerrariumVisuals.surfaceVersion), when the crystals come or change color, and with the soil.
     */
    private final Geometry.Recording surface = new Geometry.Recording();
    private final Geometry.Recording glow = new Geometry.Recording();
    private int surfaceVersion;
    private int surfaceCrystal;
    private boolean surfaceGlow;
    private int surfaceSoil;
    private boolean surfaceMade;
    /** Each side's paths for the ants walking its tunnels: a chamber's, or the Formicarium's ways out. */
    @SuppressWarnings("unchecked")
    private final List<float[][]>[] paths = new List[4];

    public FlatGroundCache() {
        for (int side = 0; side < 4; side++) {
            sides[side] = new Geometry.Recording();
            tunnels[side] = new Geometry.Recording();
            paths[side] = List.of();
        }
    }

    /** The block's place in its build, as the kept quads were made from it. */
    public FlatGround.Shape shape() {
        return shape;
    }

    public int builds() {
        return builds;
    }

    /**
     * Extracts the shape again only if the block's own state or a neighbour's changed (the shape depends on nothing else
     * but the position); returns whether it did.
     */
    private boolean extract(BlockGetter level, BlockPos pos, BlockState state) {
        boolean same = extractedAt == pos.asLong() && madeFrom[4] == state;
        for (int side = 0; side < 4; side++) {
            around[side] = level.getBlockState(beside.setWithOffset(pos, FlatGround.side(side)));
            same &= madeFrom[side] == around[side];
        }
        if (same) {
            return false;
        }
        FlatGround.extract(extracted, pos, state, around);
        System.arraycopy(around, 0, madeFrom, 0, 4);
        madeFrom[4] = state;
        extractedAt = pos.asLong();
        return true;
    }

    /** Whether the kept quads were made from this; if not, the new inputs are kept and the quads must be made again. */
    private boolean keep(boolean extractedAgain, int soilNow, int topNow, @Nullable TunnelLayout @Nullable [] layoutsNow) {
        boolean same = made && soil == soilNow && top == topNow;
        for (int side = 0; side < 4; side++) {
            TunnelLayout layout = layoutsNow == null ? null : layoutsNow[side];
            same &= layouts[side] == layout;
            layouts[side] = layout;
        }
        if (same && (!extractedAgain || shape.sameAs(extracted))) {
            return true;
        }
        made = true;
        builds++;
        shape.copyFrom(extracted);
        soil = soilNow;
        top = topNow;
        rest.clear();
        trails.clear();
        farTrails.clear();
        farTrailsMade = false;
        for (int side = 0; side < 4; side++) {
            sides[side].clear();
            tunnels[side].clear();
            paths[side] = List.of();
        }
        return false;
    }

    /** A chamber's ground: tunnels of its own on each outer side, and the trails. */
    public void chamber(BlockGetter level, BlockPos pos, BlockState state, int soilNow, int topNow) {
        if (keep(extract(level, pos, state), soilNow, topNow, null)) {
            return;
        }
        int dark = Geometry.shade(soil, 0.42F);
        for (int side = 0; side < 4; side++) {
            if (!shape.outer(side)) {
                continue;
            }
            FlatGround.soilSide(new Geometry(sides[side], FlatGround.TEX), shape, soil, side);
            List<float[]> hollows = new ArrayList<>();
            paths[side] = FlatGround.chamberPaths(shape, side, hollows);
            if (!paths[side].isEmpty() || !hollows.isEmpty()) {
                FlatGround.tunnels(new Geometry(tunnels[side], FlatGround.TEX), side, shape, paths[side], hollows, dark);
            }
        }
        FlatGround.soilRest(new Geometry(rest, FlatGround.TEX), shape, soil, top);
        formicarium = false;
        trails(trails, FlatGround.CURVE_STEPS);
    }

    /** The Formicarium's ground: on each outer side its colony's tunnels and chambers with its ways out, and the trails. */
    public void terrarium(BlockGetter level, BlockPos pos, BlockState state, int soilNow, int topNow, TunnelLayout[] faces) {
        if (keep(extract(level, pos, state), soilNow, topNow, faces)) {
            return;
        }
        int dark = Geometry.shade(soil, 0.42F);
        for (int face = 0; face < 4; face++) {
            if (!shape.outer(face) || faces[face] == null) {
                continue;
            }
            FlatGround.soilSide(new Geometry(sides[face], FlatGround.TEX), shape, soil, face);
            TunnelLayout layout = faces[face];
            paths[face] = FlatGround.exits(shape, face, layout);
            // The colony's own tunnels and chambers on this side, and its ways out, cut on the pixel grid together.
            List<float[][]> cut = new ArrayList<>(paths[face]);
            float[] p = new float[2];
            for (TunnelLayout.Edge edge : layout.edges) {
                float[][] points = new float[9][];
                for (int i = 0; i <= 8; i++) {
                    points[i] = layout.point(edge, edge.a(), i / 8F, p).clone();
                }
                cut.add(points);
            }
            List<float[]> hollows = new ArrayList<>();
            for (TunnelLayout.Node node : layout.nodes) {
                hollows.add(new float[] {node.u(), node.v(), node.radiusU(), node.radiusV(),
                        node.type() == TunnelLayout.ChamberType.CRYSTAL ? 1 : 0});
            }
            FlatGround.tunnels(new Geometry(tunnels[face], FlatGround.TEX), face, shape, cut, hollows, dark);
        }
        FlatGround.soilRest(new Geometry(rest, FlatGround.TEX), shape, soil, top);
        formicarium = true;
        trails(trails, FlatGround.CURVE_STEPS);
    }

    /** The trails into {@code into}, bent in so many pieces; the Formicarium's with its main entrance where they meet. */
    private void trails(Geometry.Recording into, int steps) {
        Geometry g = new Geometry(into, FlatGround.TEX);
        if (!formicarium) {
            FlatGround.trails(g, shape, FlatGround.trailColor(soil, top), steps);
            return;
        }
        if (shape.anyJoined()) {
            FlatGround.trails(g, shape, FlatGround.trailColor(soil, top), steps);
            float[] c = FlatGround.trailCentre(shape);
            float ground = FlatGround.GROUND;
            g.box(c[0] - 1.3F, ground, c[1] - 1.3F, c[0] + 1.3F, ground + 0.45F, c[1] + 1.3F, Geometry.shade(soil, 0.7F), 17, 1, 23, 7);
            g.box(c[0] - 0.55F, ground + 0.01F, c[1] - 0.55F, c[0] + 0.55F, ground + 0.47F, c[1] + 0.55F, 0xFF1E140C, 17, 1, 19, 3);
        }
    }

    /**
     * Whether the block is drawn as seen from far away, by the player's own camera (not a shadow pass's): from 32 blocks
     * on, and again near only within 28.
     */
    public boolean far(BlockPos pos, Vec3 camera) {
        double distance = Vec3.atCenterOf(pos).distanceToSqr(camera);
        far = far ? distance > NEAR_WITHIN * NEAR_WITHIN : distance > FAR_FROM * FAR_FROM;
        return far;
    }

    /** Whether the surface must be drawn again from these (then both its recordings are emptied for it). */
    public boolean surfaceChanged(int version, int crystal, boolean glows, int soilNow) {
        if (surfaceMade && surfaceVersion == version && surfaceCrystal == crystal && surfaceGlow == glows && surfaceSoil == soilNow) {
            return false;
        }
        surfaceMade = true;
        surfaceVersion = version;
        surfaceCrystal = crystal;
        surfaceGlow = glows;
        surfaceSoil = soilNow;
        surface.clear();
        glow.clear();
        return true;
    }

    public Geometry.Recording surface() {
        return surface;
    }

    public Geometry.Recording glow() {
        return glow;
    }

    /** The soil, in the order it was always drawn: the faces of the sides facing the camera, then the corners and the top. */
    void drawSoil(Geometry g, boolean[] facing) {
        for (int side : FlatGround.SOIL_SIDES) {
            if (facing[side]) {
                g.replay(sides[side]);
            }
        }
        g.replay(rest);
    }

    void drawTunnels(Geometry g, boolean[] facing) {
        for (int side = 0; side < 4; side++) {
            if (facing[side]) {
                g.replay(tunnels[side]);
            }
        }
    }

    /** The trails, with fewer bends from far away (made the first time they are needed). */
    void drawTrails(Geometry g, boolean seenFar) {
        if (!seenFar) {
            g.replay(trails);
            return;
        }
        if (!farTrailsMade) {
            farTrailsMade = true;
            trails(farTrails, FlatGround.FAR_TRAIL_STEPS);
        }
        g.replay(farTrails);
    }

    /** A side's walking paths while it faces the camera, else none. */
    List<float[][]> paths(int side, boolean[] facing) {
        return facing[side] ? paths[side] : List.of();
    }

    /** Every vertex kept, in drawing order with all sides shown (for tests: two caches made from the same inputs keep the same). */
    public List<Geometry.Recording> recordings() {
        List<Geometry.Recording> all = new ArrayList<>(List.of(sides));
        all.addAll(List.of(tunnels));
        all.add(rest);
        all.add(trails);
        all.add(farTrails);
        return all;
    }
}
