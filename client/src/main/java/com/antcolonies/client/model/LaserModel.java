package com.antcolonies.client.model;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.species.Caste;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/**
 * A Guard Ant's laser: a gun on a saddle, its barrel over the ant's back. The saddle's middle on the gaster's top is the
 * origin, up is -y and the gun points to -z. Ant units.
 */
public final class LaserModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(AntColonies.id("ant_laser"), "main");
    /** How far down the gaster the saddle sits, as a share of its length. */
    private static final float SEAT = 0.65F;
    /** How far the saddle reaches under its seat and over it: Ant Plates end between the two. */
    private static final float SADDLE_UNDER = 0.6F;
    private static final float SADDLE_OVER = 1.4F;
    /** The height of the neck the gun stands on, and where the gun's body ends behind the saddle's middle. */
    private static final float NECK = 1;
    private static final float BODY_REAR = 4;

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        float under = -SADDLE_OVER - NECK;
        mesh.getRoot().addOrReplaceChild("gun", CubeListBuilder.create()
                        // The saddle and the neck the gun stands on.
                        .texOffs(0, 0).addBox(-2.5F, -SADDLE_OVER, -2.5F, 5, SADDLE_OVER + SADDLE_UNDER, 5)
                        .texOffs(0, 7).addBox(-1, under, -1, 2, NECK, 2)
                        // The body, the cell on its top, the barrel, and the collar and the emitter at the barrel's end.
                        .texOffs(20, 0).addBox(-1.5F, under - 3, BODY_REAR - 6, 3, 3, 6)
                        .texOffs(8, 7).addBox(-0.5F, under - 4, BODY_REAR - 5, 1, 1, 4)
                        .texOffs(38, 0).addBox(-1, under - 2.5F, BODY_REAR - 10, 2, 2, 4)
                        .texOffs(52, 0).addBox(-1.5F, under - 3, BODY_REAR - 11, 3, 3, 1)
                        .texOffs(52, 4).addBox(-1, under - 2.5F, BODY_REAR - 12, 2, 2, 1),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 16);
    }

    /** Moves a pose stack from the ant's own space to the gun's seat: on its gaster, or on a Liquid Ant's crop. */
    public static void mount(PoseStack poseStack, AntModel model, boolean replete) {
        Caste caste = model.caste;
        AntModel.Shape s = AntModel.Shape.of(caste);
        if (replete) {
            model.crop.translateAndRotate(poseStack);
            poseStack.translate(0, (-AntModel.cropHeight(caste) / 2 - AntModel.CROP_SKIN) / 16.0F, AntModel.cropLength(caste) * SEAT / 16.0F);
        } else {
            model.gaster.translateAndRotate(poseStack);
            poseStack.translate(0, -s.gasterH() / 2 / 16.0F, s.gasterL() * SEAT / 16.0F);
        }
    }

    private LaserModel() {}
}
