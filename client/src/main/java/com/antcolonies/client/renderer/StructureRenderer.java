package com.antcolonies.client.renderer;

import java.util.ArrayList;
import java.util.List;

import com.antcolonies.client.ClientHooks;
import com.antcolonies.client.nest.NestVisuals;
import com.antcolonies.client.terrarium.HuntVisuals;
import com.antcolonies.client.terrarium.SiteVisuals;
import com.antcolonies.content.block.ColonyEntityBlock;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.ColonySoil;
import com.antcolonies.content.block.ExpeditionSiteBlock;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.client.model.AntDrawer;
import com.antcolonies.client.model.AntPose;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** Draws a colony chamber: its soil or upright nest, the ants at work on it, and the Storage's heap of the items it holds. */
public class StructureRenderer implements BlockEntityRenderer<StructureBlockEntity, StructureRenderer.State> {
    private static final float LENGTH = 3.2F / 16;
    /** Height of every chamber's floor inside its glass, in pixels: the colony's one ground height (DataGen.FLOOR). */
    public static final float FLOOR = FlatGround.GROUND;
    /** The soil and tunnels of a chamber on the ground. */
    private static final RenderType SOLID = RenderTypes.entityCutout(FlatGround.TEXTURE);
    /** The game's own reach for block entity drawing, in blocks. */
    private static final int VIEW_DISTANCE = 64;
    private final AntDrawer drawer;
    private final AntPose pose = new AntPose();
    private final ItemModelResolver items;
    private final EntityRenderDispatcher entities;
    /** Pixels between a mob's side and the hunter facing it, and how far a lunge closes that. */
    private static final float HUNTER_REACH = 1.9F;
    private static final float LUNGE_REACH = 0.9F;
    /** A hunter this far into its lunge lands a bite: the mob flashes red. */
    private static final float BITE = 0.996F;
    /** Mobs are longer than they are wide: the hunters stand this much further out than its side. */
    private static final float BODY_ROOM = 1.25F;

    /**
     * The mob the hunters fight (HuntVisuals).
     *
     * @param mob       its drawing state, or null when the game cannot make that mob
     * @param type      its kind, left out of later bouts if drawing it fails
     * @param scale     how large it is drawn
     * @param halfWidth how far from the middle its hunters stand off, in pixels
     * @param into      ticks into its bout
     * @param facing    the side it faces, in radians round its spot
     */
    record Prey(@Nullable EntityRenderState mob, @Nullable EntityType<?> type, float scale, float halfWidth, float into, float facing) {}

    public static class State extends BlockEntityRenderState {
        StructureKind kind = StructureKind.STORAGE;
        int ants;
        int soldiers;
        AntLook look = AntLook.UNKNOWN;
        boolean farmers;
        float time;
        long seed;
        boolean near;
        int carry;
        /** Degrees the site's model is turned to its facing: its ants' spots turn with it. */
        float turn;
        /** The site's working ants (ClientHooks ticks them), and how far this frame is into the tick. */
        @Nullable SiteVisuals site;
        float partialTicks;
        /** A near Storage's heap items and their totals (made only for a Storage: a state is new every frame). */
        List<ItemStackRenderState> heap = List.of();
        List<Integer> heapCounts = List.of();
        /** In a stack: drawn as an upright nest, from {@link #nest}. */
        boolean upright;
        private NestRenderer.@Nullable State nest;
        final boolean[] facing = new boolean[4];
        int soil = FlatGround.soilColor(ColonySoil.EARTH);
        int top = FlatGround.topColor(ColonySoil.EARTH);
        /** Ants walking the tunnels behind the glass: the chamber belongs to a colony with ants. */
        boolean wallAnts;
        AntLook wallLook = AntLook.UNKNOWN;
        /** The mob its hunters stand round. */
        @Nullable Prey prey;
        /** On the ground: the block's soil, tunnels and trails and its shape, made once and kept until they change. */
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

    /** Each chamber's kept ground, for as long as its block entity is around. */
    private final KeptPerBlock<FlatGroundCache> grounds = new KeptPerBlock<>();

    /** A stacked Storage's shelves hold this many kinds of item. */
    private static final int SHELF_ITEMS = 6;

    /** A Storage's heap items as drawn, from one synced heap and for so many spots (an animated item model is made each frame). */
    private static final class Heap {
        List<ItemStack> source = List.of();
        int spots = -1;
        boolean animated;
        final List<ItemStackRenderState> items = new ArrayList<>();
    }

    /** Each Storage's heap items, kept until a sync brings a new heap; gone with the block entity, or with this renderer on a reload. */
    private final KeptPerBlock<Heap> heaps = new KeptPerBlock<>();

    /** The items a Storage's heap is drawn with: made again only when the synced heap or the number of spots changes. */
    private List<ItemStackRenderState> heapItems(StructureBlockEntity structure, int spots) {
        List<ItemStack> heap = structure.storageHeap();
        Heap kept = heaps.get(structure, Heap::new);
        if (kept.source != heap || kept.spots != spots || kept.animated) {
            kept.source = heap;
            kept.spots = spots;
            kept.animated = false;
            kept.items.clear();
            int seed = (int) structure.getBlockPos().asLong();
            for (int i = 0; i < Math.min(spots, heap.size()); i++) {
                ItemStackRenderState item = new ItemStackRenderState();
                items.updateForTopItem(item, heap.get(i), ItemDisplayContext.FIXED, structure.getLevel(), null, seed + i);
                kept.animated |= item.isAnimated();
                kept.items.add(item);
            }
        }
        return kept.items;
    }

    public StructureRenderer(BlockEntityRendererProvider.Context context) {
        this.drawer = new AntDrawer(context.entityModelSet());
        this.items = context.itemModelResolver();
        this.entities = context.entityRenderer();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(StructureBlockEntity structure, State state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(structure, state, partialTicks, camera, breakProgress);
        state.upright = ColonyPartBlock.upright(structure.getBlockState());
        if (state.upright) {
            extractNest(structure, state.nest(), partialTicks, camera);
            return;
        }
        state.kind = structure.kind();
        state.time = structure.getLevel() == null ? 0
                : ClientHooks.animationTime(structure.getLevel().getGameTime(), partialTicks);
        state.seed = structure.getBlockPos().asLong();
        state.turn = (structure.getBlockState().getValue(ColonyEntityBlock.FACING).toYRot() + 180) % 360;
        state.site = structure.clientVisuals instanceof SiteVisuals site ? site : null;
        state.partialTicks = partialTicks;
        double distance = AntConfig.client(AntConfig.VISUAL_DISTANCE);
        state.near = Vec3.atCenterOf(structure.getBlockPos()).distanceToSqr(camera) < distance * distance;
        state.ants = 0;
        state.soldiers = 0;
        state.prey = null;
        FlatGround.facing(state.facing, (camera.x - structure.getBlockPos().getX()) * 16, (camera.z - structure.getBlockPos().getZ()) * 16);
        var colony = structure.clientLinked() ? ClientHooks.colonyOf(structure) : null;
        AntSpecies colonySpecies = colony == null ? null : ClientSpecies.get(colony.species());
        ColonySoil soil = ColonySoil.of(colonySpecies);
        state.soil = FlatGround.soilColor(soil);
        state.top = FlatGround.topColor(soil);
        // The ground: the colony's soil by its species (the Formicarium's), its shape from the blocks around.
        state.ground = null;
        if (structure.getLevel() != null) {
            FlatGroundCache ground = grounds.get(structure, FlatGroundCache::new);
            ground.chamber(structure.getLevel(), structure.getBlockPos(), structure.getBlockState(), state.soil, state.top);
            state.ground = ground;
            state.trailsFar = ground.far(structure.getBlockPos(), playerCamera());
        }
        state.wallAnts = state.near && colony != null && colony.adults() > 0 && AntConfig.client(AntConfig.STRUCTURE_ANTS);
        state.wallLook = colonySpecies == null ? AntLook.UNKNOWN : colonySpecies.look();
        // The working ants are 3D models, so only up close and with 3D ants on: many busy chambers cost a lot of models.
        double detail = AntConfig.client(AntConfig.ANT_DETAIL_DISTANCE);
        boolean detailed = AntConfig.client(AntConfig.ANT_3D_MODELS)
                && Vec3.atCenterOf(structure.getBlockPos()).distanceToSqr(camera) < detail * detail;
        if (detailed && structure.kind().job().any() && structure.clientLinked() && structure.assigned() > 0
                && AntConfig.client(AntConfig.STRUCTURE_ANTS)) {
            int shown = SiteVisuals.shown(structure.assigned());
            // Hunters stand round a mob they hunt, lunging at it in turn; everyone else goes about its site's work (SiteVisuals).
            if (structure.kind() == StructureKind.HUNTING_GROUND) {
                state.soldiers = Math.max(2, shown / 2 * 2);
            } else {
                state.ants = state.site == null ? 0 : state.site.ants.size();
            }
            BlockPos terrarium = structure.terrarium() != null ? structure.terrarium() : null;
            AntSpecies species = null;
            if (structure.getLevel() != null) {
                for (BlockPos pos : terrarium == null ? List.<BlockPos>of() : List.of(terrarium)) {
                    if (structure.getLevel().getBlockEntity(pos) instanceof TerrariumBlockEntity be) {
                        species = ClientSpecies.get(be.colony().species());
                    }
                }
            }
            state.look = species == null ? AntLook.UNKNOWN : species.look();
            state.farmers = species != null && species.canFarm();
            if (state.soldiers > 0 && structure.getLevel() != null) {
                extractPrey(structure, state, species, partialTicks);
            }
            // Liquid Ants carry a droplet of their fluid.
            state.carry = state.kind == StructureKind.LIQUID_CHAMBER ? 0xFF000000 | state.look.crop().orElse(0x9AD8FF)
                    : state.kind == StructureKind.HARVESTING_SITE ? 0xFF5DAA3C
                    : state.look.crystal().map(c -> 0xFF000000 | c).orElse(0xFFD9B26A);
        }
        state.heap = List.of();
        state.heapCounts = List.of();
        if (structure.kind() == StructureKind.STORAGE && state.near) {
            state.heap = new ArrayList<>();
            state.heapCounts = new ArrayList<>();
            // The server sends the kinds it holds most of, biggest first, each with its total.
            List<ItemStack> heap = structure.storageHeap();
            List<ItemStackRenderState> kept = heapItems(structure, HEAP_SPOTS.length);
            for (int i = 0; i < kept.size(); i++) {
                state.heap.add(kept.get(i));
                state.heapCounts.add(heap.get(i).getCount());
            }
        }
    }

    /** The mob the hunters fight: one of the species' hunt targets, changed every bout, which rises, takes bites and falls. */
    private void extractPrey(StructureBlockEntity structure, State state, @Nullable AntSpecies species, float partialTicks) {
        // Its own time, so the mobs of sites side by side do not change together.
        float clock = state.time + Math.floorMod(state.seed, 1000L);
        long bout = (long) (clock / HuntVisuals.BOUT);
        float into = clock % HuntVisuals.BOUT;
        float facing = HuntVisuals.facing(state.time, state.soldiers);
        Entity mob = HuntVisuals.prey(structure.getLevel(), species, state.seed * 31 + bout);
        if (mob == null) {
            state.prey = new Prey(null, null, 0, 1, into, facing);
            return;
        }
        mob.setPos(Vec3.atCenterOf(structure.getBlockPos()));
        EntityRenderState drawn;
        try {
            drawn = entities.extractEntity(mob, partialTicks);
        } catch (RuntimeException e) {
            // Any mod's mob may be a hunt target: one whose renderer fails off-world is left out of later bouts.
            HuntVisuals.undrawable(mob.getType(), e);
            state.prey = new Prey(null, null, 0, 1, into, facing);
            return;
        }
        drawn.lightCoords = state.lightCoords;
        drawn.ageInTicks = state.time;
        drawn.shadowPieces.clear();
        drawn.nameTag = null;
        drawn.displayFireAnimation = false;
        if (drawn instanceof LivingEntityRenderState living) {
            living.bodyRot = 0;
            living.yRot = 0;
            living.xRot = 0;
            living.deathTime = Math.max(0, into - (HuntVisuals.BOUT - HuntVisuals.FALL));
            boolean bitten = false;
            for (int hunter = 0; hunter < state.soldiers; hunter++) {
                bitten |= HuntVisuals.lunge(state.time, into, hunter, state.soldiers) > BITE;
            }
            living.hasRedOverlay = bitten || living.deathTime > 0;
        }
        HuntVisuals.Extent extent = HuntVisuals.extent(entities, mob.getType(), drawn);
        // A model that fails to pose would throw again when the frame is flushed, where nothing catches it.
        if (!HuntVisuals.poses(entities, mob.getType(), drawn)) {
            state.prey = new Prey(null, null, 0, 1, into, facing);
            return;
        }
        float scale = HuntVisuals.scale(mob, extent);
        state.prey = new Prey(drawn, mob.getType(), scale, HuntVisuals.width(mob) * scale * 8 * BODY_ROOM, into, facing);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.upright) {
            NestRenderer.submit(state.nest(), poseStack, collector);
            return;
        }
        drawGround(state, poseStack, collector);
        if (!state.near) {
            return;
        }
        if (!state.heap.isEmpty()) {
            drawHeap(state, poseStack, collector);
        }
        if (state.ants + state.soldiers <= 0) {
            return;
        }
        float top = FLOOR;
        // The ants' spots are laid out on the site's model, which the block turns to its facing.
        poseStack.pushPose();
        poseStack.translate(0.5F, 0, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.turn));
        poseStack.translate(-0.5F, 0, -0.5F);
        for (int i = 0; i < state.ants + state.soldiers; i++) {
            boolean soldier = i >= state.ants;
            pose.reset();
            pose.time = state.time;
            pose.seed = i * 1.7F;
            float x;
            float z;
            float yaw;
            int carry = 0;
            if (soldier) {
                // Hunters stand round the mob in the middle of the site, each lunging at it in its turn.
                if (state.prey == null) {
                    continue;
                }
                float lunge = HuntVisuals.lunge(state.time, state.prey.into(), i - state.ants, state.soldiers);
                float side = HuntVisuals.side(i - state.ants, state.soldiers);
                float reach = state.prey.halfWidth() + HUNTER_REACH - lunge * LUNGE_REACH;
                x = HuntVisuals.SPOT + Mth.cos(side) * reach;
                z = HuntVisuals.SPOT + Mth.sin(side) * reach;
                // Facing the mob.
                yaw = Mth.HALF_PI - side;
                pose.rear = 0.4F + lunge * 0.5F;
                pose.mandibleOpen = 0.5F + lunge * 0.5F;
                pose.alert = 1;
            } else {
                // Workers go about their site's work, each in its own time: gather and pile, tend, the portal, fill and carry.
                if (state.site == null || i >= state.site.ants.size() || state.site.ants.get(i).away()) {
                    continue;
                }
                SiteVisuals.Ant ant = state.site.ants.get(i);
                float pt = state.partialTicks;
                x = Mth.lerp(pt, ant.prevX, ant.x);
                z = Mth.lerp(pt, ant.prevZ, ant.z);
                yaw = Mth.rotLerpRad(pt, ant.prevYaw, ant.yaw);
                pose.seed = ant.seed;
                // The legs ease into and out of the walk; a stopped ant goes about its work.
                pose.walkPhase = Mth.lerp(pt, ant.prevPhase, ant.phase);
                pose.walkAmount = Mth.lerp(pt, ant.prevWalk, ant.walk);
                if (!ant.moving) {
                    workPose(ant, pose, state.time);
                }
                carry = ant.loaded ? state.carry : 0;
            }
            poseStack.pushPose();
            poseStack.translate(x / 16, top / 16, z / 16);
            poseStack.mulPose(Axis.YP.rotation(yaw));
            Caste caste = soldier ? Caste.SOLDIER : Caste.WORKER;
            drawer.draw(collector, poseStack, caste, state.look, pose, LENGTH * AntDrawer.casteScale(caste), state.lightCoords,
                    OverlayTexture.NO_OVERLAY, carry, 0);
            poseStack.popPose();
        }
        Prey prey = state.prey;
        if (prey != null && prey.mob() != null) {
            // It grows out of the ground as its bout starts.
            float size = prey.scale() * Math.min(1, (prey.into() + 1) / HuntVisuals.RISE);
            poseStack.pushPose();
            poseStack.translate(HuntVisuals.SPOT / 16, top / 16, HuntVisuals.SPOT / 16);
            poseStack.mulPose(Axis.YP.rotation(Mth.HALF_PI - prey.facing()));
            poseStack.scale(size, size, size);
            // A stack of its own, so a renderer that fails halfway leaves ours in order.
            PoseStack own = new PoseStack();
            own.last().set(poseStack.last());
            try {
                entities.submit(prey.mob(), camera, 0, 0, 0, own, collector);
            } catch (RuntimeException e) {
                if (prey.type() != null) {
                    HuntVisuals.undrawable(prey.type(), e);
                }
            }
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** Poses an ant that has stopped at its work. */
    private static void workPose(SiteVisuals.Ant ant, AntPose pose, float time) {
        float beat = Mth.sin(time * 0.6F + ant.seed);
        float progress = ant.stay <= 0 ? 0 : 1 - ant.pause / (float) ant.stay;
        switch (ant.work) {
            case GATHER -> {
                pose.headPitch = 0.45F + beat * 0.12F;
                pose.mandibleOpen = 0.5F + beat * 0.5F;
            }
            case DROP -> {
                pose.headPitch = 0.5F * Mth.sin(progress * Mth.PI);
                pose.mandibleOpen = progress < 0.5F ? 0.2F : 0.9F;
            }
            case TEND -> {
                pose.headPitch = 0.2F + beat * 0.1F;
                pose.mandibleOpen = 0.5F + Mth.sin(time * 0.9F + ant.seed) * 0.5F;
                pose.groom = 0.6F;
            }
            case FILL -> {
                pose.headPitch = 0.55F;
                pose.gasterPulse = 0.5F + beat * 0.5F;
            }
            case REST -> pose.groom = 0.8F + beat * 0.2F;
            default -> { }
        }
    }

    private static void drawGround(State state, PoseStack poseStack, SubmitNodeCollector collector) {
        FlatGroundCache ground = state.ground;
        if (ground == null) {
            return;
        }
        long seed = ground.shape().seed;
        int light = state.lightCoords;
        // The soil, the tunnels behind the outer glasses facing the camera and the trails, as FlatGroundCache keeps them.
        collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
            Geometry g = Geometry.drawing(pose, buffer, FlatGround.TEX, light);
            ground.drawSoil(g, state.facing);
            ground.drawTunnels(g, state.facing);
            ground.drawTrails(g, state.trailsFar);
        });
        if (state.wallAnts) {
            collector.submitCustomGeometry(poseStack, TerrariumRenderer.SIDE, (pose, buffer) -> {
                Geometry g = Geometry.drawing(pose, buffer, FlatGround.TEX, light);
                for (int side = 0; side < 4; side++) {
                    FlatGround.walkers(g, side, ground.paths(side, state.facing), state.wallLook, state.time, seed, 0xFFD9B26A);
                }
            });
        }
    }

    private void extractNest(StructureBlockEntity structure, NestRenderer.State nest, float partialTicks, Vec3 camera) {
        var block = structure.getBlockState();
        NestRenderer.extract(nest, structure.getBlockPos(), structure.getLevel(),
                block.getValue(ColonyEntityBlock.FACING), camera, partialTicks,
                AntConfig.client(AntConfig.VISUAL_DISTANCE));
        nest.visuals = structure.clientVisuals instanceof NestVisuals visuals ? visuals : null;
        nest.layout = nest.visuals == null ? null : nest.visuals.layout;
        var colony = ClientHooks.colonyOf(structure);
        AntSpecies species = colony == null ? null : ClientSpecies.get(colony.species());
        AntSpecies former = colony == null ? null : ClientSpecies.get(colony.formerSpecies());
        nest.soil = ColonySoil.of(species);
        nest.look = species == null ? AntLook.UNKNOWN : species.look();
        nest.former = former == null ? nest.look : former.look();
        nest.queen = false;
        nest.stage = 1;
        nest.linked = structure.clientLinked();
        nest.lit = block.hasProperty(ExpeditionSiteBlock.ACTIVE)
                && block.getValue(ExpeditionSiteBlock.ACTIVE);
        nest.shown = nest.linked && structure.kind().job().any() && structure.assigned() > 0
                ? (int) Math.min(6, 1 + Math.floor(Math.log(structure.assigned()) / Math.log(2.5))) : 0;
        nest.items.clear();
        if (structure.kind() == StructureKind.STORAGE && nest.near && nest.front) {
            // The same synced heap as a flat Storage's: the kinds it holds most of.
            nest.items.addAll(heapItems(structure, SHELF_ITEMS));
        }
    }

    /** Where the heap's piles lie on the Storage's floor, in pixels: the biggest in the middle. */
    private static final float[][] HEAP_SPOTS = {{8, 8}, {5, 5}, {11, 5}, {5, 11}, {11, 11}};
    private static final int HEAP_LAYERS = 4;
    /** Each pile's layers turned their own way, and laid flat (made once; PoseStack.mulPose only reads them). */
    private static final Quaternionf[][] HEAP_TURNS = new Quaternionf[HEAP_SPOTS.length][HEAP_LAYERS];
    private static final Quaternionf LAID_FLAT = Axis.XP.rotationDegrees(90);

    static {
        for (int i = 0; i < HEAP_SPOTS.length; i++) {
            for (int layer = 0; layer < HEAP_LAYERS; layer++) {
                HEAP_TURNS[i][layer] = Axis.YP.rotationDegrees((i * 67 + layer * 41) % 360);
            }
        }
    }

    private static void drawHeap(State state, PoseStack poseStack, SubmitNodeCollector collector) {
        for (int i = 0; i < Math.min(HEAP_SPOTS.length, state.heap.size()); i++) {
            ItemStackRenderState item = state.heap.get(i);
            int layers = Math.min(HEAP_LAYERS, 1 + state.heapCounts.get(i) / 48);
            for (int layer = 0; layer < layers; layer++) {
                poseStack.pushPose();
                poseStack.translate(HEAP_SPOTS[i][0] / 16, (FLOOR + 1.1F + layer * 0.5F + (i == 0 ? 0.4F : 0)) / 16, HEAP_SPOTS[i][1] / 16);
                poseStack.mulPose(HEAP_TURNS[i][layer]);
                poseStack.mulPose(LAID_FLAT);
                // About 4 px across: a load the ants could carry in, not a block-sized item.
                poseStack.scale(0.24F, 0.24F, 0.24F);
                item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
                poseStack.popPose();
            }
        }
    }

    @Override
    public int getViewDistance() {
        return viewDistance();
    }

    /** Where the player's own camera is (a shadow pass draws from elsewhere, and should pick the same detail). */
    static Vec3 playerCamera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().position();
    }

    /** How far the colony blocks are drawn: the game's 64 blocks, or as far as the ants' own distances are set beyond that. */
    public static int viewDistance() {
        double ants = Math.max(AntConfig.client(AntConfig.VISUAL_DISTANCE), AntConfig.client(AntConfig.ANT_DETAIL_DISTANCE));
        return Math.max(VIEW_DISTANCE, Mth.ceil(ants));
    }
}
