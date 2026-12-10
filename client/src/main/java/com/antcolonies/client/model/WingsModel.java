package com.antcolonies.client.model;

import com.antcolonies.AntColonies;
import com.antcolonies.client.companion.CompanionLook;
import com.antcolonies.colony.species.Caste;

import com.antcolonies.client.renderer.RenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A Guard Ant's wings, two a side on a post that a clamp holds to each flank. The thorax's middle is the origin, up is -y
 * and the ant faces -z. Ant units.
 */
public final class WingsModel extends Model {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(AntColonies.id("ant_wings"), "main");
    /** The wings' sizes: each is a thin sheet, hinged along its rear edge (tools/TexGen.java paints the same sizes). */
    private static final int FORE_SPAN = 14;
    private static final int FORE_CHORD = 5;
    private static final int HIND_SPAN = 9;
    private static final int HIND_CHORD = 4;
    private static final float SHEET = 0.2F;
    /** How far behind the thorax's middle the clamps sit, and how far a clamp's middle is from the thorax's side. */
    private static final float CLAMP_Z = 2.0F;
    private static final float CLAMP_OUT = 1.0F;
    /** How far a clamp's middle is under the thorax's back: on its side, clear of what the ant carries on top. */
    private static final float CLAMP_DOWN = 0.8F;
    /** How far over the clamp's middle its post stands: the wings turn at its top, over the legs. */
    private static final float POST = 2.3F;

    // --- Folded: swept back along the body and stood up on their rear edges, a V open to the sky ---

    /** How far a folded wing points away from the body's line, fore and hind (radians). */
    private static final float[] FOLD_OUT = {0.32F, 0.5F};
    /** More of the same beside a Liquid Ant's wide crop. */
    private static final float FOLD_OUT_WIDE = 0.16F;
    /** How steeply a folded wing stands. */
    private static final float[] FOLD_STAND = {1.0F, 0.85F};

    // --- Spread: out to the sides and beating ---

    /** How far back a spread wing points. */
    private static final float[] SPREAD_BACK = {0.1F, 0.5F};
    /** The middle of a beat over level, and how far a beat goes to each side of it. */
    private static final float[] BEAT_MIDDLE = {0.26F, 0.14F};
    private static final float[] BEAT_REACH = {0.62F, 0.5F};
    /** How far the hind wings beat behind the fore wings (radians of the beat). */
    private static final float HIND_LAG = 0.9F;
    /** How far a wing's front edge tips up and down through a beat. */
    private static final float FEATHER = 0.22F;

    /**
     * The wings on one ant this frame.
     *
     * @param half half its thorax's width
     * @param back the y of its thorax's back
     * @param wide whether it carries a Liquid Ant's crop
     */
    public record Pose(CompanionLook.Wings wings, float half, float back, boolean wide) {}

    private final ModelPart root;
    private final ModelPart[] clamps = new ModelPart[2];
    private final ModelPart[][] wings = new ModelPart[2][2];

    public WingsModel(ModelPart root) {
        super(texture -> RenderTypes.entityCutout(texture));
        this.root = root;
        for (int i = 0; i < 2; i++) {
            clamps[i] = root.getChild("clamp" + i);
            wings[i][0] = clamps[i].getChild("fore");
            wings[i][1] = clamps[i].getChild("hind");
        }
    }

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            CubeListBuilder clamp = CubeListBuilder.create().texOffs(38, 0);
            CubeListBuilder fore = CubeListBuilder.create().texOffs(0, 0);
            CubeListBuilder hind = CubeListBuilder.create().texOffs(0, 8);
            if (side > 0) {
                clamp.addBox(-1, -0.5F, -1, 2, 1, 2).texOffs(46, 0).addBox(0, -POST, -0.5F, 1, 2, 1);
                fore.addBox(0, -SHEET / 2, -FORE_CHORD, FORE_SPAN, SHEET, FORE_CHORD);
                hind.addBox(0, -SHEET / 2, -HIND_CHORD, HIND_SPAN, SHEET, HIND_CHORD);
            } else {
                // Mirrored, so both wings have their roots at the clamp in one drawing.
                clamp.mirror().addBox(-1, -0.5F, -1, 2, 1, 2).texOffs(46, 0).addBox(-1, -POST, -0.5F, 1, 2, 1);
                fore.mirror().addBox(-FORE_SPAN, -SHEET / 2, -FORE_CHORD, FORE_SPAN, SHEET, FORE_CHORD);
                hind.mirror().addBox(-HIND_SPAN, -SHEET / 2, -HIND_CHORD, HIND_SPAN, SHEET, HIND_CHORD);
            }
            PartDefinition part = mesh.getRoot().addOrReplaceChild("clamp" + i, clamp, PartPose.ZERO);
            // The fore wing leaves the post's top, the hind wing a little lower at its rear.
            part.addOrReplaceChild("fore", fore, PartPose.offset(side * 0.5F, -POST + 0.3F, 0));
            part.addOrReplaceChild("hind", hind, PartPose.offset(side * 0.6F, -POST + 0.8F, 0.6F));
        }
        return LayerDefinition.create(mesh, 64, 16);
    }

    /** The wings as an ant of this caste wears them. */
    public static Pose pose(Caste caste, boolean replete, CompanionLook.Wings wings) {
        AntModel.Shape s = AntModel.Shape.of(caste);
        return new Pose(wings, s.thoraxW() / 2, -s.thoraxH() / 2, replete);
    }

    public void setupAnim(Pose pose) {
        resetPose();
        float spread = pose.wings().spread();
        float beat = pose.wings().beat();
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            clamps[i].setPos(side * (pose.half() + CLAMP_OUT), pose.back() + CLAMP_DOWN, CLAMP_Z);
            for (int pair = 0; pair < 2; pair++) {
                float at = beat - pair * HIND_LAG;
                float foldOut = FOLD_OUT[pair] + (pose.wide() ? FOLD_OUT_WIDE : 0);
                float back = Mth.lerp(spread, Mth.HALF_PI - foldOut, SPREAD_BACK[pair]);
                float stand = Mth.lerp(spread, FOLD_STAND[pair], FEATHER * Mth.cos(at));
                float lift = spread * (BEAT_MIDDLE[pair] + BEAT_REACH[pair] * Mth.sin(at));
                ModelPart wing = wings[i][pair];
                wing.xRot = -stand;
                wing.yRot = -side * back;
                wing.zRot = -side * lift;
            }
        }
    }

    private void resetPose() {
        root.getAllParts().forEach(ModelPart::resetPose);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float red, float green, float blue,
                               float alpha) {
        root.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
    }
}
