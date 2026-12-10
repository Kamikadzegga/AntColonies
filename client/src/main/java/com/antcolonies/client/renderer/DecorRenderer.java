package com.antcolonies.client.renderer;

import java.util.List;

import com.antcolonies.client.ClientHooks;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.client.nest.NestVisuals;
import com.antcolonies.client.terrarium.SiteVisuals;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.content.block.ColonyEntityBlock;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.ColonySoil;
import com.antcolonies.content.blockentity.DecorBlockEntity;
import com.antcolonies.core.config.AntConfig;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws a colony decoration as a chamber is drawn (its state is {@link StructureRenderer}'s): upright, its nest; flat,
 * the colony's soil and the ants walking about its case.
 */
public class DecorRenderer implements BlockEntityRenderer<DecorBlockEntity, StructureRenderer.State> {
    private final StructureRenderer chamber;
    /** Each block's kept ground, for as long as its block entity is around. */
    private final KeptPerBlock<FlatGroundCache> grounds = new KeptPerBlock<>();

    public DecorRenderer(BlockEntityRendererProvider.Context context) {
        this.chamber = new StructureRenderer(context);
    }

    @Override
    public StructureRenderer.State createRenderState() {
        return new StructureRenderer.State();
    }

    @Override
    public void extractRenderState(DecorBlockEntity decor, StructureRenderer.State state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(decor, state, partialTicks, camera, breakProgress);
        Level level = decor.getLevel();
        BlockPos pos = decor.getBlockPos();
        BlockState block = decor.getBlockState();
        Colony colony = ClientHooks.colonyOf(decor);
        AntSpecies species = colony == null ? null : ClientSpecies.get(colony.species());
        AntLook look = species == null ? AntLook.UNKNOWN : species.look();
        ColonySoil soil = ColonySoil.of(species);
        state.upright = ColonyPartBlock.upright(block);
        if (state.upright) {
            NestRenderer.State nest = state.nest();
            NestRenderer.extract(nest, pos, level, block.getValue(ColonyEntityBlock.FACING), camera, partialTicks,
                    AntConfig.client(AntConfig.VISUAL_DISTANCE));
            nest.visuals = decor.clientVisuals instanceof NestVisuals visuals ? visuals : null;
            nest.layout = nest.visuals == null ? null : nest.visuals.layout;
            AntSpecies former = colony == null ? null : ClientSpecies.get(colony.formerSpecies());
            nest.soil = soil;
            nest.look = look;
            nest.former = former == null ? look : former.look();
            nest.queen = false;
            nest.stage = 1;
            nest.linked = decor.clientLinked();
            nest.lit = false;
            nest.shown = 0;
            nest.items.clear();
            return;
        }
        state.time = level == null ? 0 : ClientHooks.animationTime(level.getGameTime(), partialTicks);
        state.seed = pos.asLong();
        state.turn = (block.getValue(ColonyEntityBlock.FACING).toYRot() + 180) % 360;
        state.site = decor.clientVisuals instanceof SiteVisuals site ? site : null;
        state.partialTicks = partialTicks;
        double distance = AntConfig.client(AntConfig.VISUAL_DISTANCE);
        state.near = Vec3.atCenterOf(pos).distanceToSqr(camera) < distance * distance;
        state.soldiers = 0;
        state.prey = null;
        state.heap = List.of();
        state.heapCounts = List.of();
        FlatGround.facing(state.facing, (camera.x - pos.getX()) * 16, (camera.z - pos.getZ()) * 16);
        state.soil = FlatGround.soilColor(soil);
        state.top = FlatGround.topColor(soil);
        // The colony's soil by its species, shaped by the blocks around (as a chamber's).
        state.ground = null;
        if (level != null) {
            FlatGroundCache ground = grounds.get(decor, FlatGroundCache::new);
            ground.chamber(level, pos, block, state.soil, state.top);
            state.ground = ground;
            state.trailsFar = ground.far(pos, StructureRenderer.playerCamera());
        }
        state.wallAnts = state.near && colony != null && colony.adults() > 0 && AntConfig.client(AntConfig.STRUCTURE_ANTS);
        state.wallLook = look;
        // The ants walking about the case are 3D models, so only up close (ClientHooks.decorTick keeps them).
        double detail = AntConfig.client(AntConfig.ANT_DETAIL_DISTANCE);
        boolean detailed = AntConfig.client(AntConfig.ANT_3D_MODELS) && Vec3.atCenterOf(pos).distanceToSqr(camera) < detail * detail;
        state.ants = detailed && state.site != null ? state.site.ants.size() : 0;
        state.look = look;
        state.farmers = false;
        state.carry = ClientHooks.decorCarry(decor.kind());
    }

    @Override
    public void submit(StructureRenderer.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        chamber.submit(state, poseStack, collector, camera);
    }

    @Override
    public int getViewDistance() {
        return StructureRenderer.viewDistance();
    }
}
