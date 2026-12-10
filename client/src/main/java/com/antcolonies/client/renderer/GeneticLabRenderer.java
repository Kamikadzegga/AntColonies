package com.antcolonies.client.renderer;

import com.antcolonies.AntColonies;
import com.antcolonies.client.ClientHooks;
import com.antcolonies.content.blockentity.GeneticLabBlockEntity;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.colony.species.AntLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import com.antcolonies.port.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Over a Genetic Laboratory turns a glowing double helix in the colors of the Queen being worked
 * on, faster while an operation runs.
 */
public class GeneticLabRenderer implements BlockEntityRenderer<GeneticLabBlockEntity> {
    private static final ResourceLocation TEXTURE = AntColonies.id("textures/entity/terrarium_inside.png");
    private static final RenderType GLOW = RenderTypes.eyes(TEXTURE);
    /** The helix's speed, degrees a tick, idle and while an operation runs; it eases between them over a second. */
    private static final float IDLE_SPEED = 1.5F;
    private static final float WORKING_SPEED = 6;
    private static final Spinner HELIX = new Spinner((WORKING_SPEED - IDLE_SPEED) / 20);

    public static class State extends BlockEntityRenderState {
        boolean working;
        float time;
        float spin;
        int colorA = 0xFF4FE3FF;
        int colorB = 0xFFE04FFF;
    }

    public GeneticLabRenderer(BlockEntityRendererProvider.Context context) {
    }

    private final State state = new State();

    @Override
    public void render(GeneticLabBlockEntity be, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        extractRenderState(be, state, partialTicks, BlockEntityRenderState.camera(), light);
        submit(state, poseStack, buffers);
    }

    public void extractRenderState(GeneticLabBlockEntity lab, State state, float partialTicks, Vec3 camera, int light) {
        BlockEntityRenderState.extractBase(lab, state, light);
        state.working = lab.operation() != GeneticLabBlockEntity.Operation.NONE;
        state.time = lab.getLevel() == null ? 0 : ClientHooks.animationTime(lab.getLevel().getGameTime(), partialTicks);
        state.spin = HELIX.angle(lab, state.time, state.working ? WORKING_SPEED : IDLE_SPEED, 0);
        QueenData queen = lab.queen();
        if (queen != null) {
            AntLook look = ClientSpecies.look(queen.species());
            state.colorA = 0xFF000000 | look.crystal().orElse(look.gaster() | 0x404040);
            state.colorB = 0xFF000000 | look.accent() | 0x303030;
        } else {
            state.colorA = 0xFF4FE3FF;
            state.colorB = 0xFFE04FFF;
        }
    }

    public void submit(State state, PoseStack poseStack, MultiBufferSource collector) {
        float spin = state.spin;
        poseStack.pushPose();
        poseStack.translate(0.5, 1.05, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        int a = state.colorA;
        int b = state.colorB;
        Geometry g = new Geometry(poseStack.last(), collector.getBuffer(GLOW), 64, LightCoordsUtil.FULL_BRIGHT);
        int steps = 14;
        for (int i = 0; i < steps; i++) {
            float y = i * 0.9F;
            float angle = i * 0.55F;
            float ax = Mth.cos(angle) * 2.6F;
            float az = Mth.sin(angle) * 2.6F;
            g.box(ax - 0.45F, y, az - 0.45F, ax + 0.45F, y + 0.7F, az + 0.45F, a, 49, 1, 55, 7);
            g.box(-ax - 0.45F, y, -az - 0.45F, -ax + 0.45F, y + 0.7F, -az + 0.45F, b, 49, 1, 55, 7);
            if (i % 2 == 0) {
                // A rung between the strands: beads from one to the other.
                for (int k = 1; k < 5; k++) {
                    float t = k / 5.0F;
                    float rx = Mth.lerp(t, ax, -ax);
                    float rz = Mth.lerp(t, az, -az);
                    g.box(rx - 0.2F, y + 0.2F, rz - 0.2F, rx + 0.2F, y + 0.5F, rz + 0.2F, k < 3 ? Geometry.shade(a, 0.7F) : Geometry.shade(b, 0.7F),
                            49, 1, 55, 7);
                }
            }
        }
        poseStack.popPose();
    }
}
