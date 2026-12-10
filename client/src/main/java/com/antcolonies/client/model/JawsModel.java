package com.antcolonies.client.model;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.species.Caste;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Diamond Jaws: a pair of pincers worn in place of the ant's own mandibles (AntPose.noMandibles). Each is drawn at its
 * mandible's joint: the joint is the origin, up is -y and the mandible points to -z. Ant units.
 */
public final class JawsModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(AntColonies.id("ant_jaws"), "main");
    /** How far a mandible at rest is turned in: the jaws are built square to the head, so this is turned back. */
    private static final float REST_TURN = 0.38F;
    /** How far the arm leans out from the head's line, and how far the hook at its end turns back in from the arm. */
    private static final float ARM_OUT = 0.28F;
    private static final float HOOK_IN = 0.9F;
    /** How far the cuff reaches over the mandible's middle and under it. */
    private static final float CUFF_OVER = 0.95F;
    private static final float CUFF_UNDER = 0.65F;
    private static final int ARM = 2;
    private static final int HOOK = 3;

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            CubeListBuilder cuff = CubeListBuilder.create().texOffs(0, 0);
            CubeListBuilder arm = CubeListBuilder.create().texOffs(8, 0);
            CubeListBuilder hook = CubeListBuilder.create().texOffs(16, 0);
            CubeListBuilder tooth = CubeListBuilder.create().texOffs(24, 0);
            if (side < 0) {
                // Mirrored, so the inner edge is the same edge of the drawing on both jaws.
                cuff.mirror();
                arm.mirror();
                hook.mirror();
                tooth.mirror();
            }
            // The cuff reaches back into the head, so no gap opens behind it as the jaws work; it stays under the eyes.
            cuff.addBox(-1, -CUFF_OVER, -1.6F, 2, CUFF_OVER + CUFF_UNDER, 2);
            arm.addBox(-0.5F, -0.5F, -ARM, 1, 1, ARM);
            hook.addBox(-0.5F, -0.5F, -HOOK, 1, 1, HOOK);
            tooth.addBox(side > 0 ? -1 : 0, -0.5F, -1, 1, 1, 1);
            PartDefinition jaw = mesh.getRoot().addOrReplaceChild("jaw" + i, cuff, PartPose.rotation(0, -side * REST_TURN, 0));
            PartDefinition outer = jaw.addOrReplaceChild("arm", arm, PartPose.offsetAndRotation(side * 0.3F, 0, -1.6F, 0, -side * ARM_OUT, 0));
            PartDefinition tip = outer.addOrReplaceChild("hook", hook, PartPose.offsetAndRotation(0, 0, -ARM, 0, side * HOOK_IN, 0));
            // A tooth on the hook's inner edge.
            tip.addOrReplaceChild("tooth", tooth, PartPose.offset(-side * 0.5F, 0, -0.6F));
        }
        return LayerDefinition.create(mesh, 32, 8);
    }

    /** How much bigger than a worker's a caste's jaws are. */
    public static float scale(Caste caste) {
        return caste == Caste.WORKER ? 1.0F : 1.35F;
    }

    /** Moves a pose stack from the ant's own space to one mandible's joint (0 or 1), in the size of its caste's jaws. */
    public static void mount(PoseStack poseStack, AntModel model, int mandible) {
        model.body.translateAndRotate(poseStack);
        model.head.translateAndRotate(poseStack);
        model.mandibles[mandible].translateAndRotate(poseStack);
        float scale = scale(model.caste);
        poseStack.scale(scale, scale, scale);
    }

    /** One of the two jaws of the baked model. */
    public static ModelPart jaw(ModelPart root, int mandible) {
        return root.getChild("jaw" + mandible);
    }

    private JawsModel() {}
}
