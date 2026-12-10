package com.antcolonies.client.renderer;

import com.antcolonies.AntColonies;
import com.antcolonies.client.ClientHooks;
import com.antcolonies.content.block.ColonyEntityBlock;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.ColonySoil;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.client.nest.NestVisuals;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.client.model.AntDrawer;
import com.antcolonies.client.model.SideSprites;
import com.antcolonies.client.model.AntPose;
import com.antcolonies.client.terrarium.TerrariumVisuals;
import com.antcolonies.client.terrarium.TunnelLayout;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws the Formicarium on the ground: soil behind the glass with the colony's tunnels and chambers, its ants, and what
 * grows on top. In a stack, {@link NestRenderer} draws it instead.
 */
public class TerrariumRenderer implements BlockEntityRenderer<TerrariumBlockEntity, TerrariumRenderer.State> {
    private static final Identifier TEXTURE = AntColonies.id("textures/entity/terrarium_inside.png");
    private static final RenderType SOLID = RenderTypes.entityCutout(TEXTURE);
    private static final RenderType GLOW = RenderTypes.eyes(TEXTURE);
    private static final float TEX = 64;
    /** The soil block inside the glass, px. */
    private static final float MIN = 2;
    private static final float MAX = 14;
    private static final float TOP = TunnelLayout.SURFACE;
    private static final float WORKER_LENGTH = 1.3F / 16;
    /** Most surface ants per Terrarium drawn as 3D models; the rest are flat. */
    private static final int MAX_MODEL_ANTS = 12;
    /** The side-view sprite sheet: 24x12 cells, four frames across, per caste body, gaster and crystal rows. */
    private static final Identifier SIDE_TEXTURE = AntColonies.id("textures/entity/ant_side.png");
    static final RenderType SIDE = RenderTypes.entityCutout(SIDE_TEXTURE);
    private static final int SIDE_CELL_W = 24;
    private static final int SIDE_CELL_H = 12;
    private static final int SIDE_TEX_W = 96;
    private static final int SIDE_TEX_H = SideSprites.TEX_H;
    /** Liquid Ants in the sprite sheet: per caste a row for the full crop (from this row) and one for the plates on it. */
    private static final int SIDE_CROP_ROW = 10;
    private static final int SIDE_PLATES_ROW = 13;
    /** A tunnel worker sprite's length, px. */
    static final float SPRITE_LENGTH = 2.1F;

    private final AntDrawer drawer;
    private final AntPose pose = new AntPose();

    public static class State extends BlockEntityRenderState {
        @Nullable TerrariumVisuals visuals;
        @Nullable Colony colony;
        float partialTicks;
        float time;
        boolean near;
        /** Close enough for the surface ants to be 3D models. */
        boolean detailed;
        @Nullable AntSpecies species;
        @Nullable AntSpecies former;
        /** Which glass sides (north, east, south, west) face the camera; the others are behind the soil. */
        final boolean[] facing = new boolean[4];
        /** In a stack: drawn as an upright nest, from {@link #nest}. */
        boolean upright;
        private NestRenderer.@Nullable State nest;
        /**
         * The block's soil, tunnels, trails and surface and its place in the build (the sides joined to chambers have no
         * glass and no wall), made once and kept until they change.
         */
        @Nullable FlatGroundCache ground;
        /** Far from the player: its trails are drawn with fewer bends. */
        boolean trailsFar;

        // A state is made new every frame: the upright nest's half is made only for a stacked block.
        NestRenderer.State nest() {
            if (nest == null) {
                nest = new NestRenderer.State();
            }
            return nest;
        }
    }

    /** Each Formicarium's kept ground, for as long as its block entity is around. */
    private final KeptPerBlock<FlatGroundCache> grounds = new KeptPerBlock<>();

    public TerrariumRenderer(BlockEntityRendererProvider.Context context) {
        this.drawer = new AntDrawer(context.entityModelSet());
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TerrariumBlockEntity terrarium, State state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(terrarium, state, partialTicks, camera, breakProgress);
        state.upright = ColonyPartBlock.upright(terrarium.getBlockState());
        if (state.upright) {
            NestRenderer.State nest = state.nest();
            NestRenderer.extract(nest, terrarium.getBlockPos(), terrarium.getLevel(), terrarium.getBlockState().getValue(ColonyEntityBlock.FACING),
                    camera, partialTicks, AntConfig.client(AntConfig.VISUAL_DISTANCE));
            nest.visuals = terrarium.clientVisuals instanceof NestVisuals visuals ? visuals : null;
            nest.layout = nest.visuals == null ? null : nest.visuals.layout;
            AntSpecies species = ClientSpecies.get(terrarium.colony().species());
            AntSpecies former = ClientSpecies.get(terrarium.colony().formerSpecies());
            nest.soil = ColonySoil.of(species);
            nest.look = species == null ? AntLook.UNKNOWN : species.look();
            nest.former = former == null ? nest.look : former.look();
            nest.queen = terrarium.colony().queen() != null;
            nest.stage = terrarium.colony().stage();
            nest.linked = true;
            nest.lit = false;
            nest.shown = 0;
            nest.items.clear();
            return;
        }
        state.visuals = terrarium.clientVisuals instanceof TerrariumVisuals visuals ? visuals : null;
        state.colony = terrarium.colony();
        state.partialTicks = partialTicks;
        state.time = terrarium.getLevel() == null ? 0
                : ClientHooks.animationTime(terrarium.getLevel().getGameTime(), partialTicks);
        double distance = AntConfig.client(AntConfig.VISUAL_DISTANCE);
        state.near = Vec3.atCenterOf(terrarium.getBlockPos()).distanceToSqr(camera) < distance * distance;
        double detail = AntConfig.client(AntConfig.ANT_DETAIL_DISTANCE);
        state.detailed = AntConfig.client(AntConfig.ANT_3D_MODELS)
                && Vec3.atCenterOf(terrarium.getBlockPos()).distanceToSqr(camera) < detail * detail;
        state.species = ClientSpecies.get(terrarium.colony().species());
        state.former = ClientSpecies.get(terrarium.colony().formerSpecies());
        // Only the sides facing the camera can be seen (two at most): the others are left out.
        double cx = (camera.x - terrarium.getBlockPos().getX()) * 16;
        double cz = (camera.z - terrarium.getBlockPos().getZ()) * 16;
        FlatGround.facing(state.facing, cx, cz);
        state.ground = null;
        TerrariumVisuals visuals = state.visuals;
        if (visuals != null && visuals.faces[0] != null && terrarium.getLevel() != null) {
            ColonySoil colonySoil = ColonySoil.of(state.species);
            int soil = FlatGround.soilColor(colonySoil);
            FlatGroundCache ground = grounds.get(terrarium, FlatGroundCache::new);
            ground.terrarium(terrarium.getLevel(), terrarium.getBlockPos(), terrarium.getBlockState(), soil, FlatGround.topColor(colonySoil), visuals.faces);
            // The surface: mounds, a garden's mushrooms, a crystal species' crystals and their glow (from stage 4).
            AntLook look = state.species == null ? AntLook.UNKNOWN : state.species.look();
            int crystal = visuals.stage >= 4 && look.crystal().isPresent() ? 0xFF000000 | look.crystal().get() : 0;
            boolean glow = crystal != 0 && look.glow();
            if (ground.surfaceChanged(visuals.surfaceVersion, crystal, glow, soil)) {
                drawSurface(new Geometry(ground.surface(), TEX), visuals, soil, crystal);
                if (glow) {
                    drawCrystals(new Geometry(ground.glow(), TEX), visuals, Geometry.shade(crystal, 0.6F));
                }
            }
            state.ground = ground;
            state.trailsFar = ground.far(terrarium.getBlockPos(), StructureRenderer.playerCamera());
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.upright) {
            NestRenderer.submit(state.nest(), poseStack, collector);
            return;
        }
        TerrariumVisuals visuals = state.visuals;
        FlatGroundCache ground = state.ground;
        if (visuals == null || visuals.faces[0] == null || state.colony == null || ground == null) {
            return;
        }
        int light = state.lightCoords;
        FlatGround.Shape shape = ground.shape();
        collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
            Geometry g = Geometry.drawing(pose, buffer, TEX, light);
            // The soil, and the colony's tunnels and chambers behind the outer glasses facing the camera (FlatGroundCache keeps them).
            ground.drawSoil(g, state.facing);
            ground.drawTunnels(g, state.facing);
            drawItems(g, visuals, state, shape);
            // The trails to the chambers and the main entrance where they meet, then what stands on the surface.
            ground.drawTrails(g, state.trailsFar);
            g.replay(ground.surface());
        });
        AntLook look = state.species == null ? AntLook.UNKNOWN : state.species.look();
        if (ground.glow().size() > 0) {
            collector.submitCustomGeometry(poseStack, GLOW, (pose, buffer) ->
                    Geometry.drawing(pose, buffer, TEX, LightCoordsUtil.FULL_BRIGHT).replay(ground.glow()));
        }
        if (!state.near) {
            return;
        }
        AntLook former = state.former == null ? look : state.former.look();
        // The ants in the tunnels and the Queen are flat side-view sprites, seen through the glass like a real ant farm.
        collector.submitCustomGeometry(poseStack, SIDE, (pose, buffer) -> {
            Geometry g = Geometry.drawing(pose, buffer, TEX, light);
            if (shape.outer(visuals.frontFace)) {
                drawQueenSprite(g, visuals, state, look);
            }
            int surface = 0;
            for (TerrariumVisuals.Actor actor : visuals.actors) {
                if (actor.face != TerrariumVisuals.SURFACE) {
                    if (state.facing[actor.face] && shape.outer(actor.face)) {
                        drawActorSprite(g, actor, state, actor.former ? former : look);
                    }
                } else if (!state.detailed || surface++ >= MAX_MODEL_ANTS) {
                    drawSurfaceSprite(g, actor, state, actor.former ? former : look);
                }
            }
            if (state.colony.adults() > 0) {
                // Ants on the Formicarium's ways out: on into the next block's wall, or round a corner.
                for (int face = 0; face < 4; face++) {
                    FlatGround.walkers(g, face, ground.paths(face, state.facing), look, state.time, shape.seed, visuals.carryColor);
                }
            }
        });
        // On the open surface, up close, the first few walk as models (each model costs far more than a flat ant).
        int models = 0;
        for (TerrariumVisuals.Actor actor : visuals.actors) {
            if (actor.face == TerrariumVisuals.SURFACE && state.detailed && models++ < MAX_MODEL_ANTS) {
                drawActor(poseStack, collector, actor, state, actor.former ? former : look);
            }
        }
    }

    // --- Tunnels ---

    private static final float[][] NORMALS = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}};

    /** Scratch for one quad at a time while drawing (render thread only; Geometry reads it at once and keeps nothing). */
    private static final float[][] CORNERS = new float[4][3];
    private static final float[][] LOCAL = new float[4][2];
    private static final float[][] UV = new float[4][2];
    private static final float[] SURFACE_NORMAL = new float[3];
    /** The carried load's texels in the sprite sheet. */
    private static final float[][] CARRY_UV = {{88 / 96F, 112F / SIDE_TEX_H}, {92 / 96F, 112F / SIDE_TEX_H}, {92 / 96F, 108F / SIDE_TEX_H},
            {88 / 96F, 108F / SIDE_TEX_H}};

    private static void setPair(float[] into, float a, float b) {
        into[0] = a;
        into[1] = b;
    }

    /** The sprite sheet's cell of a frame and row, into {@link #UV} in quad order. */
    private static float[][] spriteUv(int frame, int row) {
        float u0 = frame * SIDE_CELL_W / (float) SIDE_TEX_W;
        float u1 = (frame + 1) * SIDE_CELL_W / (float) SIDE_TEX_W;
        float v0 = row * SIDE_CELL_H / (float) SIDE_TEX_H;
        float v1 = (row + 1) * SIDE_CELL_H / (float) SIDE_TEX_H;
        setPair(UV[0], u0, v1);
        setPair(UV[1], u1, v1);
        setPair(UV[2], u1, v0);
        setPair(UV[3], u0, v0);
        return UV;
    }

    // --- Brood, food, surface ---

    private static void drawItems(Geometry g, TerrariumVisuals visuals, State state, FlatGround.Shape shape) {
        float[] at = CORNERS[0];
        for (TerrariumVisuals.Item item : visuals.items) {
            if (item.face() >= 0 && item.face() < 4 && (!state.facing[item.face()] || !shape.outer(item.face()))) {
                continue;
            }
            FlatGround.onFace(item.face(), item.u(), item.v(), 0.3F, at);
            float s = item.size() / 2;
            int color = switch (item.kind()) {
                case TerrariumVisuals.EGG -> 0xFFF6F2E6;
                case TerrariumVisuals.LARVA -> 0xFFEDE0C0;
                default -> visuals.carryColor;
            };
            if (item.kind() == TerrariumVisuals.LARVA) {
                // Larvae lie along the chamber floor.
                boolean alongX = item.face() % 2 == 0;
                g.box(at[0] - (alongX ? s * 1.4F : s * 0.6F), at[1] - s * 0.6F, at[2] - (alongX ? s * 0.6F : s * 1.4F),
                        at[0] + (alongX ? s * 1.4F : s * 0.6F), at[1] + s * 0.5F, at[2] + (alongX ? s * 0.6F : s * 1.4F), color, 49, 1, 55, 7);
            } else {
                g.box(at[0] - s * 0.8F, at[1] - s, at[2] - s * 0.8F, at[0] + s * 0.8F, at[1] + s, at[2] + s * 0.8F, color, 49, 1, 55, 7);
            }
        }
    }

    /** What stands on the surface, kept by FlatGroundCache: {@code crystal} is the crystals' color, or 0 for none. */
    private static void drawSurface(Geometry g, TerrariumVisuals visuals, int soil, int crystal) {
        // Entrance mounds, where TerrariumVisuals has them: its ants come and go by them.
        for (float[] mound : visuals.mounds) {
            float x = mound[0];
            float z = mound[1];
            g.box(x - 0.9F, TOP, z - 0.9F, x + 0.9F, TOP + 0.35F, z + 0.9F,
                    Geometry.shade(soil, 0.7F), 17, 1, 23, 7);
            g.box(x - 0.35F, TOP + 0.01F, z - 0.35F, x + 0.35F, TOP + 0.37F, z + 0.35F, 0xFF1E140C, 17, 1, 19, 3);
        }
        // The fungus garden of Farmer Ants.
        for (int i = 0; i < visuals.mushrooms.size(); i++) {
            float x = visuals.mushrooms.get(i)[0];
            float z = visuals.mushrooms.get(i)[1];
            float h = visuals.mushrooms.get(i)[2];
            g.box(x - 0.2F, TOP, z - 0.2F, x + 0.2F, TOP + h, z + 0.2F, 0xFFE8DDC8, 49, 1, 55, 7);
            g.box(x - 0.7F, TOP + h, z - 0.7F, x + 0.7F, TOP + h + 0.5F, z + 0.7F, i % 2 == 0 ? 0xFFB5462E : 0xFFC9A57A, 57, 1, 63, 7);
        }
        if (crystal != 0) {
            drawCrystals(g, visuals, crystal);
        }
    }

    private static void drawCrystals(Geometry g, TerrariumVisuals visuals, int color) {
        RandomSource random = RandomSource.create(visuals.seed() * 7L);
        for (int i = 0; i < 5; i++) {
            float x = 3 + random.nextFloat() * 10;
            float z = 3 + random.nextFloat() * 10;
            for (int k = 0; k < 3; k++) {
                float ox = (random.nextFloat() - 0.5F) * 1.2F;
                float oz = (random.nextFloat() - 0.5F) * 1.2F;
                float h = 1 + random.nextFloat() * 1.8F;
                float w = 0.25F + random.nextFloat() * 0.2F;
                g.box(x + ox - w, TOP, z + oz - w, x + ox + w, TOP + h, z + oz + w, color, 49, 9, 55, 15);
            }
        }
    }

    // --- Ants ---

    private static void drawQueenSprite(Geometry g, TerrariumVisuals visuals, State state, AntLook look) {
        if (state.colony.queen() == null) {
            return;
        }
        if (!state.facing[visuals.frontFace]) {
            return;
        }
        TunnelLayout layout = visuals.faces[visuals.frontFace];
        int chamber = layout.find(TunnelLayout.ChamberType.QUEEN);
        if (chamber < 0) {
            return;
        }
        TunnelLayout.Node node = layout.nodes.get(chamber);
        // She walks her chamber's floor (TerrariumVisuals).
        float shuffle = Mth.lerp(state.partialTicks, visuals.prevQueenOffset, visuals.queenOffset);
        boolean positive = visuals.queenRight;
        boolean walking = visuals.queenMoving;
        // Resting, her gaster swells a little (more while she lays) and she shifts a leg now and then.
        float walked = Mth.lerp(state.partialTicks, visuals.prevQueenWalked, visuals.queenWalked);
        float pulse = walking ? 1 : 1 + (visuals.queenLaying ? 0.06F : 0.02F) * Mth.sin(state.time * 0.25F);
        int frame = walking ? Math.floorMod((int) (walked * 2.4F), 4) : (int) (state.time / 40) % 6 == 0 ? 2 : 0;
        int light = visuals.evolutionGlow > 0.05F ? LightCoordsUtil.FULL_BRIGHT : g.light;
        drawSprite(g, visuals.frontFace, node.u() + shuffle, FlatGround.chamberFloor(node.v(), node.radiusV()) + 0.02F, positive, 0, Caste.QUEEN,
                look, SPRITE_LENGTH * 1.75F, frame, 0, light, pulse);
    }

    private static void drawActorSprite(Geometry g, TerrariumVisuals.Actor actor, State state, AntLook look) {
        float pt = state.partialTicks;
        float u = Mth.lerp(pt, actor.prevU, actor.u);
        float v = Mth.lerp(pt, actor.prevV, actor.v);
        float phase = Mth.lerp(pt, actor.prevPhase, actor.phase);
        int frame = actor.moving ? Math.floorMod((int) (phase * 0.9F), 4)
                : actor.action == TerrariumVisuals.Action.GROOM ? (int) (state.time / 4) % 2 : 0;
        float length = SPRITE_LENGTH * (actor.caste == Caste.SOLDIER ? 1.15F : 1);
        // The tunnel's centre line is a little above its floor.
        drawSprite(g, actor.face, u, FlatGround.tunnelFloor(v), actor.facingPositive, 0, actor.caste, look, length, frame,
                actor.carry, g.light, 1);
    }

    /** One side-view ant in a glass side's plane: feet at (u, v), walking along +u or -u, tilted up a slope by {@code pitch}. */
    static void drawSprite(Geometry g, int face, float u, float v, boolean positive, float pitch, Caste caste, AntLook look, float length,
                                   int frame, int carry, int light, float gasterScale) {
        float d = positive ? 1 : -1;
        float fu = d * Mth.cos(pitch);
        float fv = Mth.sin(pitch);
        float upU = -d * Mth.sin(pitch);
        float upV = Mth.cos(pitch);
        float len = length * look.size();
        float height = len * SIDE_CELL_H / SIDE_CELL_W;
        int row = caste.ordinal() * 3;
        int saved = g.light;
        g.light = light;
        if (look.crop().isPresent()) {
            // A Liquid Ant: its crop, always full and always the same size, with the gaster's plates over it.
            g.light = look.glow() ? LightCoordsUtil.FULL_BRIGHT : light;
            spriteLayer(g, face, u, v, fu, fv, upU, upV, len, height, frame, SIDE_CROP_ROW + caste.ordinal(), 0xFF000000 | look.crop().get(), 0.075F);
            g.light = light;
            spriteLayer(g, face, u, v, fu, fv, upU, upV, len, height, frame, SIDE_PLATES_ROW + caste.ordinal(), 0xFF000000 | Geometry.visibleOnDark(look.gaster()),
                    0.08F);
        } else {
            spriteLayer(g, face, u, v, fu, fv, upU, upV, len, height * gasterScale, frame, row + 1, 0xFF000000 | Geometry.visibleOnDark(look.gaster()), 0.08F);
        }
        spriteLayer(g, face, u, v, fu, fv, upU, upV, len, height, frame, row, 0xFF000000 | Geometry.visibleOnDark(look.body()), 0.09F);
        if (look.crystal().isPresent()) {
            g.light = look.glow() ? LightCoordsUtil.FULL_BRIGHT : light;
            spriteLayer(g, face, u, v, fu, fv, upU, upV, len, height, frame, row + 2, 0xFF000000 | look.crystal().get(), 0.1F);
            g.light = light;
        }
        if (look.costume().isPresent()) {
            spriteLayer(g, face, u, v, fu, fv, upU, upV, len, height, frame, SideSprites.costumeRow(look.costume().get(), caste), -1, 0.105F);
        }
        if (carry != 0) {
            // The load between the mandibles, at the front.
            float cu = u + fu * len * 0.5F + upU * height * 0.35F;
            float cv = v + fv * len * 0.5F + upV * height * 0.35F;
            float s = len * 0.14F;
            float[][] local = LOCAL;
            setPair(local[0], -s, -s);
            setPair(local[1], s, -s);
            setPair(local[2], s, s);
            setPair(local[3], -s, s);
            for (int i = 0; i < 4; i++) {
                FlatGround.onFace(face, cu + local[i][0], cv + local[i][1], 0.11F, CORNERS[i]);
            }
            g.quadUv(CORNERS, CARRY_UV, carry, NORMALS[face]);
        }
        g.light = saved;
    }

    private static void spriteLayer(Geometry g, int face, float u, float v, float fu, float fv, float upU, float upV, float len, float height,
                                    int frame, int row, int color, float out) {
        float half = len / 2;
        float[][] local = LOCAL;
        setPair(local[0], -half, 0);
        setPair(local[1], half, 0);
        setPair(local[2], half, height);
        setPair(local[3], -half, height);
        for (int i = 0; i < 4; i++) {
            FlatGround.onFace(face, u + fu * local[i][0] + upU * local[i][1], v + fv * local[i][0] + upV * local[i][1], out, CORNERS[i]);
        }
        g.quadUv(CORNERS, spriteUv(frame, row), color, NORMALS[face]);
    }

    /** A surface ant as a side-view sprite standing on the soil, drawn from both sides: the cheap stand-in for the 3D model. */
    private static void drawSurfaceSprite(Geometry g, TerrariumVisuals.Actor actor, State state, AntLook look) {
        float pt = state.partialTicks;
        float x = Mth.lerp(pt, actor.prevX, actor.x);
        float z = Mth.lerp(pt, actor.prevZ, actor.z);
        float yaw = Mth.rotLerpRad(pt, actor.prevYaw, actor.yaw);
        float phase = Mth.lerp(pt, actor.prevPhase, actor.phase);
        int frame = actor.moving ? Math.floorMod((int) (phase * 0.9F), 4)
                : actor.action == TerrariumVisuals.Action.GROOM ? (int) (state.time / 4) % 2 : 0;
        float len = SPRITE_LENGTH * (actor.caste == Caste.SOLDIER ? 1.15F : 1) * look.size();
        float height = len * SIDE_CELL_H / SIDE_CELL_W;
        // Forward (the way the 3D model faces: +z turned by yaw) and the horizontal normal of the sprite's plane.
        float fx = Mth.sin(yaw);
        float fz = Mth.cos(yaw);
        float nx = fz;
        float nz = -fx;
        int row = actor.caste.ordinal() * 3;
        int light = g.light;
        float[] n = SURFACE_NORMAL;
        for (int side = -1; side <= 1; side += 2) {
            n[0] = nx * side;
            n[1] = 0;
            n[2] = nz * side;
            if (look.crop().isPresent()) {
                g.light = look.glow() ? LightCoordsUtil.FULL_BRIGHT : light;
                surfaceLayer(g, x, z, fx, fz, n, len, height, frame, SIDE_CROP_ROW + actor.caste.ordinal(), 0xFF000000 | look.crop().get(), 0.005F);
                g.light = light;
                surfaceLayer(g, x, z, fx, fz, n, len, height, frame, SIDE_PLATES_ROW + actor.caste.ordinal(), 0xFF000000 | Geometry.visibleOnDark(look.gaster()),
                        0.01F);
            } else {
                surfaceLayer(g, x, z, fx, fz, n, len, height, frame, row + 1, 0xFF000000 | Geometry.visibleOnDark(look.gaster()), 0.01F);
            }
            surfaceLayer(g, x, z, fx, fz, n, len, height, frame, row, 0xFF000000 | Geometry.visibleOnDark(look.body()), 0.02F);
            if (look.crystal().isPresent()) {
                g.light = look.glow() ? LightCoordsUtil.FULL_BRIGHT : light;
                surfaceLayer(g, x, z, fx, fz, n, len, height, frame, row + 2, 0xFF000000 | look.crystal().get(), 0.03F);
                g.light = light;
            }
            if (look.costume().isPresent()) {
                surfaceLayer(g, x, z, fx, fz, n, len, height, frame, SideSprites.costumeRow(look.costume().get(), actor.caste), -1, 0.035F);
            }
        }
    }

    /** One layer of a standing surface sprite, nudged {@code out} along its normal so the layers stack in order. */
    private static void surfaceLayer(Geometry g, float x, float z, float fx, float fz, float[] n, float len, float height, int frame, int row,
                                     int color, float out) {
        float half = len / 2;
        float ox = x + n[0] * out;
        float oz = z + n[2] * out;
        float[][] corners = CORNERS;
        setPoint(corners[0], ox - fx * half, TOP, oz - fz * half);
        setPoint(corners[1], ox + fx * half, TOP, oz + fz * half);
        setPoint(corners[2], ox + fx * half, TOP + height, oz + fz * half);
        setPoint(corners[3], ox - fx * half, TOP + height, oz - fz * half);
        g.quadUv(corners, spriteUv(frame, row), color, n);
    }

    private static void setPoint(float[] into, float x, float y, float z) {
        into[0] = x;
        into[1] = y;
        into[2] = z;
    }

    private void drawActor(PoseStack poseStack, SubmitNodeCollector collector, TerrariumVisuals.Actor actor, State state, AntLook look) {
        float pt = state.partialTicks;
        pose.reset();
        pose.time = state.time;
        pose.seed = actor.seed;
        pose.walkPhase = Mth.lerp(pt, actor.prevPhase, actor.phase);
        pose.walkAmount = Mth.lerp(pt, actor.prevWalk, actor.walk);
        switch (actor.action) {
            case GROOM -> pose.groom = 0.8F + Mth.sin(state.time * 0.4F + actor.seed) * 0.2F;
            case FEED -> {
                pose.headPitch = 0.35F;
                pose.mandibleOpen = 0.4F;
            }
            case TEND -> pose.headPitch = 0.45F + Mth.sin(state.time * 0.3F) * 0.15F;
            default -> {
            }
        }
        if (actor.caste == Caste.SOLDIER) {
            pose.alert = 0.6F;
        }
        float length = WORKER_LENGTH * AntDrawer.casteScale(actor.caste);
        if (actor.face == TerrariumVisuals.SURFACE) {
            float x = Mth.lerp(pt, actor.prevX, actor.x);
            float z = Mth.lerp(pt, actor.prevZ, actor.z);
            float yaw = Mth.rotLerpRad(pt, actor.prevYaw, actor.yaw);
            poseStack.pushPose();
            poseStack.translate(x / 16, TOP / 16, z / 16);
            poseStack.mulPose(Axis.YP.rotation(yaw));
            drawer.draw(collector, poseStack, actor.caste, look, pose, length, state.lightCoords, OverlayTexture.NO_OVERLAY, actor.carry, 0);
            poseStack.popPose();
        }
    }

    @Override
    public int getViewDistance() {
        return StructureRenderer.viewDistance();
    }
}
