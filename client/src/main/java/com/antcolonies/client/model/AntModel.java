package com.antcolonies.client.model;

import com.antcolonies.AntColonies;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.antcolonies.colony.species.Caste;
import com.antcolonies.colony.species.Costume;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** The ant model: one grey mesh per caste, tinted per species. It stands on y = 0 (up is -y) and faces -z. */
public final class AntModel {
    public static final ModelLayerLocation WORKER = new ModelLayerLocation(AntColonies.id("ant"), "worker");
    public static final ModelLayerLocation SOLDIER = new ModelLayerLocation(AntColonies.id("ant"), "soldier");
    public static final ModelLayerLocation QUEEN = new ModelLayerLocation(AntColonies.id("ant"), "queen");
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 64;

    /** The sizes of one caste's parts (units), shared by the model and the texture generator's layout. */
    public record Shape(float thoraxW, float thoraxH, float thoraxL, float headW, float headH, float headL, float gasterW, float gasterH,
                        float gasterL, float mandibleL, float femur, float tibia, float legSpread, float bodyHeight, float gasterTilt,
                        float legThickness) {
        public static Shape of(Caste caste) {
            return switch (caste) {
                case WORKER -> new Shape(3.4F, 3.8F, 7.5F, 5.2F, 4.8F, 5.4F, 6, 5.6F, 8.5F, 2.6F, 6, 7, 2.2F, 5, -0.12F, 1.0F);
                case SOLDIER -> new Shape(4.2F, 4.2F, 8, 8, 6.4F, 7.2F, 6.4F, 5.8F, 8, 5, 6.5F, 7.5F, 2.4F, 5.5F, -0.1F, 1.3F);
                case QUEEN -> new Shape(5.2F, 5.2F, 10, 6, 5.4F, 6, 8, 7.4F, 13, 3, 7, 8, 3, 6, -0.18F, 1.2F);
            };
        }
    }

    public final ModelPart root;
    public final ModelPart body;
    public final ModelPart head;
    public final ModelPart gaster;
    public final ModelPart pattern;
    public final ModelPart crystalsBody;
    public final ModelPart crystalsGaster;
    /** Liquid Ants: the swollen, see-through crop that takes the gaster's place, and the gaster's plates stretched over it. */
    public final ModelPart crop;
    public final ModelPart cropSkin;
    public final ModelPart cropPlates;
    /** Each costume's parts: those on the thorax and (in a child that follows the head) on the head, and those on the gaster. */
    private final Map<Costume, ModelPart> costumes = new EnumMap<>(Costume.class);
    private final Map<Costume, ModelPart> costumeHeads = new EnumMap<>(Costume.class);
    private final Map<Costume, ModelPart> costumeGasters = new EnumMap<>(Costume.class);
    /** The same for what a companion wears (CostumeParts.WEAR). */
    private final Map<String, ModelPart> wears = new HashMap<>();
    private final Map<String, ModelPart> wearHeads = new HashMap<>();
    private final Map<String, ModelPart> wearGasters = new HashMap<>();
    private final Set<String> gasterWears = new HashSet<>();
    /** The propeller of the cap that has one. */
    private final ModelPart propeller;
    public final ModelPart[] femurs = new ModelPart[6];
    public final ModelPart[] tibias = new ModelPart[6];
    public final ModelPart[] antennae = new ModelPart[2];
    public final ModelPart[] mandibles = new ModelPart[2];
    private final PartPose[] femurRest = new PartPose[6];
    private final PartPose[] tibiaRest = new PartPose[6];
    private final PartPose bodyRest;
    private final PartPose gasterRest;
    private final PartPose cropRest;
    private final PartPose headRest;
    private final PartPose[] antennaRest = new PartPose[2];
    private final PartPose[] mandibleRest = new PartPose[2];
    public final Caste caste;

    public AntModel(ModelPart root, Caste caste) {
        this.root = root;
        this.caste = caste;
        body = root.getChild("body");
        head = body.getChild("head");
        gaster = root.getChild("gaster");
        pattern = root.getChild("pattern");
        crystalsBody = root.getChild("crystals_body");
        crystalsGaster = root.getChild("crystals_gaster");
        crop = root.getChild("crop");
        cropSkin = root.getChild("crop_skin");
        cropPlates = root.getChild("crop_plates");
        for (int i = 0; i < 6; i++) {
            femurs[i] = body.getChild("femur" + i);
            tibias[i] = femurs[i].getChild("tibia");
            femurRest[i] = femurs[i].storePose();
            tibiaRest[i] = tibias[i].storePose();
        }
        for (int i = 0; i < 2; i++) {
            antennae[i] = head.getChild("antenna" + i);
            mandibles[i] = head.getChild("mandible" + i);
            antennaRest[i] = antennae[i].storePose();
            mandibleRest[i] = mandibles[i].storePose();
        }
        for (Costume costume : Costume.values()) {
            ModelPart parts = root.getChild("costume_" + costume.getSerializedName());
            costumes.put(costume, parts);
            costumeHeads.put(costume, parts.getChild("head"));
            costumeGasters.put(costume, root.getChild("costume_" + costume.getSerializedName() + "_gaster"));
        }
        for (String name : CostumeParts.WEAR) {
            ModelPart parts = root.getChild(name);
            wears.put(name, parts);
            wearHeads.put(name, parts.getChild("head"));
            ModelPart onGaster = root.getChild(name + "_gaster");
            wearGasters.put(name, onGaster);
            if (onGaster.getAllParts().size() > 1) {
                gasterWears.add(name);
            }
        }
        propeller = wearPart(CostumeParts.PROPELLER_CAP, CostumeParts.PROPELLER);
        bodyRest = body.storePose();
        gasterRest = gaster.storePose();
        cropRest = crop.storePose();
        headRest = head.storePose();
    }

    /** One box of a wear on the head, by the name CostumeParts gives it. */
    private ModelPart wearPart(String wear, String name) {
        List<CostumeParts.Part> parts = CostumeParts.parts(wear, dims(Shape.of(caste)));
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).name().equals(name)) {
                return wearHeads.get(wear).getChild("part" + i);
            }
        }
        throw new IllegalStateException("No part " + name + " in " + wear);
    }

    private static CostumeParts.Dims dims(Shape s) {
        return new CostumeParts.Dims(s.thoraxW(), s.thoraxH(), s.thoraxL(), s.headW(), s.headH(), s.headL(), s.gasterW(), s.gasterH(), s.gasterL());
    }

    public static LayerDefinition create(Caste caste) {
        Shape s = Shape.of(caste);
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        float halfL = s.thoraxL() / 2;
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-s.thoraxW() / 2, -s.thoraxH() / 2, -halfL, s.thoraxW(), s.thoraxH(), s.thoraxL())
                        // The petiole, the narrow waist between thorax and gaster.
                        .texOffs(76, 0).addBox(-1, -1.5F, halfL, 2, 2.5F, 2.5F),
                PartPose.offset(0, -s.bodyHeight(), 0));
        // A hump on the thorax (the propodeum), smaller than the thorax itself.
        body.addOrReplaceChild("hump", CubeListBuilder.create().texOffs(76, 6)
                .addBox(-s.thoraxW() / 2 + 0.5F, -s.thoraxH() / 2 - 1, halfL - 3.5F, s.thoraxW() - 1, 1.2F, 3), PartPose.ZERO);
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(40, 0)
                        .addBox(-s.headW() / 2, -s.headH() / 2 - 0.5F, -s.headL(), s.headW(), s.headH(), s.headL()),
                PartPose.offsetAndRotation(0, -0.8F, -halfL + 0.3F, 0.18F, 0, 0));
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            head.addOrReplaceChild("mandible" + i, CubeListBuilder.create().texOffs(96, 0)
                            .addBox(-0.75F, -0.6F, -s.mandibleL(), 1.5F, 1.2F, s.mandibleL()),
                    PartPose.offsetAndRotation(side * s.headW() * 0.28F, s.headH() / 2 - 1.2F, -s.headL() + 0.4F, 0.1F, side * 0.38F, 0));
            PartDefinition scape = head.addOrReplaceChild("antenna" + i, CubeListBuilder.create().texOffs(112, 0)
                            .addBox(-0.5F, -0.5F, -5, 1, 1, 5),
                    PartPose.offsetAndRotation(side * s.headW() * 0.3F, -s.headH() / 2 + 0.3F, -s.headL() + 1.2F, -0.55F, -side * 0.5F, 0));
            scape.addOrReplaceChild("funiculus", CubeListBuilder.create().texOffs(112, 7).addBox(-0.45F, -0.45F, -5.5F, 0.9F, 0.9F, 5.5F)
                            // The club at the tip.
                            .texOffs(96, 8).addBox(-0.65F, -0.65F, -6.6F, 1.3F, 1.3F, 1.6F),
                    PartPose.offsetAndRotation(0, 0, -4.8F, 1.15F, 0, 0));
        }
        float[] legZ = {-halfL * 0.62F, 0, halfL * 0.62F};
        float[] legYaw = {0.62F, 0.05F, -0.62F};
        for (int i = 0; i < 6; i++) {
            int pair = i / 2;
            float side = i % 2 == 0 ? -1 : 1;
            float t = s.legThickness();
            CubeListBuilder femur = CubeListBuilder.create().texOffs(72, 20);
            CubeListBuilder tibia = CubeListBuilder.create().texOffs(72, 24);
            if (side > 0) {
                femur.addBox(0, -t / 2, -t / 2, s.femur(), t, t);
                tibia.addBox(0, -t * 0.4F, -t * 0.4F, s.tibia(), t * 0.8F, t * 0.8F);
            } else {
                // Mirrored, so the foot end of the texture is the foot on this side too (a costume paints hooves and boots there).
                femur.mirror().addBox(-s.femur(), -t / 2, -t / 2, s.femur(), t, t);
                tibia.mirror().addBox(-s.tibia(), -t * 0.4F, -t * 0.4F, s.tibia(), t * 0.8F, t * 0.8F);
            }
            // Femurs rise from the body (z rotation), tibias come down to the ground; front legs reach forward, hind legs back.
            PartDefinition leg = body.addOrReplaceChild("femur" + i, femur, PartPose.offsetAndRotation(side * s.legSpread() * 0.85F,
                    s.thoraxH() / 2 - 1, legZ[pair], 0, side * legYaw[pair], -side * 0.55F));
            leg.addOrReplaceChild("tibia", tibia, PartPose.offsetAndRotation(side * s.femur(), 0, 0, 0, 0, side * 1.75F));
        }
        // The gaster hangs from the petiole; drawn on its own in the gaster color.
        PartPose gasterPose = PartPose.offsetAndRotation(0, -s.bodyHeight() - 0.6F, halfL + 2.2F, s.gasterTilt(), 0, 0);
        root.addOrReplaceChild("gaster", gasterBoxes(s, CubeDeformation.NONE), gasterPose);
        // The pattern lies a little proud of every gaster box, so the rounding boxes do not hide it (TexGen.patterns).
        root.addOrReplaceChild("pattern", gasterBoxes(s, new CubeDeformation(0.12F)), gasterPose);
        // Crystal growths of mineral species, on the thorax and along the gaster.
        PartDefinition crystalsBody = root.addOrReplaceChild("crystals_body", CubeListBuilder.create(), PartPose.offset(0, -s.bodyHeight(), 0));
        crystalsBody.addOrReplaceChild("c0", CubeListBuilder.create().texOffs(0, 48).addBox(-1, -3.5F, -1, 2, 3.5F, 2),
                PartPose.offsetAndRotation(0, -s.thoraxH() / 2 + 0.3F, -1, 0.2F, 0.7F, 0.15F));
        crystalsBody.addOrReplaceChild("c1", CubeListBuilder.create().texOffs(0, 48).addBox(-0.8F, -2.6F, -0.8F, 1.6F, 2.6F, 1.6F),
                PartPose.offsetAndRotation(0.6F, -s.thoraxH() / 2 + 0.3F, 2, -0.3F, 0.2F, 0.35F));
        PartDefinition crystalsGaster = root.addOrReplaceChild("crystals_gaster", CubeListBuilder.create(), gasterPose);
        crystalsGaster.addOrReplaceChild("c0", CubeListBuilder.create().texOffs(0, 48).addBox(-1.2F, -4.2F, -1.2F, 2.4F, 4.2F, 2.4F),
                PartPose.offsetAndRotation(0, -s.gasterH() / 2 + 0.4F, s.gasterL() * 0.35F, -0.25F, 0.8F, 0));
        crystalsGaster.addOrReplaceChild("c1", CubeListBuilder.create().texOffs(0, 48).addBox(-0.9F, -3.2F, -0.9F, 1.8F, 3.2F, 1.8F),
                PartPose.offsetAndRotation(-1.4F, -s.gasterH() / 2 + 0.6F, s.gasterL() * 0.62F, -0.5F, 0.3F, -0.4F));
        crystalsGaster.addOrReplaceChild("c2", CubeListBuilder.create().texOffs(0, 48).addBox(-0.8F, -2.8F, -0.8F, 1.6F, 2.8F, 1.6F),
                PartPose.offsetAndRotation(1.5F, -s.gasterH() / 2 + 0.7F, s.gasterL() * 0.7F, -0.6F, -0.4F, 0.45F));
        // Costumes: every costume's parts are in the mesh, each set under roots of its own that follow the body and the gaster.
        CostumeParts.Dims dims = dims(s);
        for (String name : CostumeParts.NAMES) {
            addParts(root, "costume_" + name, name, dims, s, gasterPose);
        }
        for (String name : CostumeParts.WEAR) {
            addParts(root, name, name, dims, s, gasterPose);
        }
        // A Liquid Ant's crop, one size and always full: the rounded liquid, its thin skin a little bigger, the plates on top.
        float cw = cropWidth(caste);
        float ch = cropHeight(caste);
        float cl = cropLength(caste);
        PartPose cropPose = PartPose.offsetAndRotation(0, -s.bodyHeight() - 0.6F - (ch - s.gasterH()) * 0.3F, halfL + 2.2F, s.gasterTilt(), 0, 0);
        root.addOrReplaceChild("crop", cropBoxes(cw, ch, cl, CubeDeformation.NONE), cropPose);
        root.addOrReplaceChild("crop_skin", cropBoxes(cw, ch, cl, new CubeDeformation(CROP_SKIN)), cropPose);
        CubeListBuilder plates = CubeListBuilder.create();
        float c = CROP_CHAMFER;
        for (int i = 0; i < CROP_PLATES; i++) {
            float z = c + (cl - 2 * c) * (0.05F + 0.25F * i);
            // Narrower towards both ends, like the crop under them.
            float w = (cw - 2 * c) * (i == 0 || i == CROP_PLATES - 1 ? 0.62F : 1.0F);
            plates.texOffs(0, 20).addBox(-w / 2, -ch / 2 - CROP_SKIN - 0.55F, z, w, 0.7F, (cl - 2 * c) * 0.14F);
        }
        root.addOrReplaceChild("crop_plates", plates, cropPose);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    /** The gaster's boxes: the main box, the narrower tip and front, and two crossed boxes that round it off. */
    private static CubeListBuilder gasterBoxes(Shape s, CubeDeformation grow) {
        return CubeListBuilder.create().texOffs(0, 20)
                .addBox(-s.gasterW() / 2, -s.gasterH() / 2, 0, s.gasterW(), s.gasterH(), s.gasterL(), grow)
                .texOffs(52, 20).addBox(-s.gasterW() / 2 + 1.2F, -s.gasterH() / 2 + 1.2F, s.gasterL(), s.gasterW() - 2.4F, s.gasterH() - 2.4F, 1.5F, grow)
                .texOffs(52, 28).addBox(-s.gasterW() / 2 + 1.2F, -s.gasterH() / 2 + 1.2F, -1.2F, s.gasterW() - 2.4F, s.gasterH() - 2.4F, 1.2F, grow)
                // Crossed so the gaster is an octagon seen from the front.
                .texOffs(64, 36).addBox(-s.gasterW() / 2 + 0.8F, -s.gasterH() / 2 - 0.4F, 1, s.gasterW() - 1.6F, s.gasterH() + 0.8F, s.gasterL() - 2, grow)
                .texOffs(64, 36).addBox(-s.gasterW() / 2 - 0.4F, -s.gasterH() / 2 + 0.8F, 1, s.gasterW() + 0.8F, s.gasterH() - 1.6F, s.gasterL() - 2, grow);
    }

    /** One costume's or wear's boxes, under roots of its own that follow the body and the gaster. */
    private static void addParts(PartDefinition root, String rootName, String name, CostumeParts.Dims dims, Shape s, PartPose gasterPose) {
        PartDefinition onBody = root.addOrReplaceChild(rootName, CubeListBuilder.create(), PartPose.offset(0, -s.bodyHeight(), 0));
        PartDefinition onHead = onBody.addOrReplaceChild("head", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, -0.8F, -s.thoraxL() / 2 + 0.3F, 0.18F, 0, 0));
        PartDefinition onGaster = root.addOrReplaceChild(rootName + "_gaster", CubeListBuilder.create(), gasterPose);
        int index = 0;
        for (CostumeParts.Part part : CostumeParts.parts(name, dims)) {
            PartDefinition parent = switch (part.anchor()) {
                case HEAD -> onHead;
                case BODY -> onBody;
                case GASTER -> onGaster;
            };
            parent.addOrReplaceChild("part" + index++, CubeListBuilder.create().texOffs(part.u(), part.v())
                            .addBox(part.x(), part.y(), part.z(), part.w(), part.h(), part.d(), new CubeDeformation(part.grow())),
                    PartPose.offsetAndRotation(part.pivotX(), part.pivotY(), part.pivotZ(), part.pitch(), part.yaw(), part.roll()));
        }
    }

    public static final int CROP_PLATES = 4;

    /** How much of each edge of the crop's bounding box is cut away to round it, in units. */
    public static final float CROP_CHAMFER = 1.5F;
    /** How far the crop's skin stands off the liquid inside it. */
    public static final float CROP_SKIN = 0.45F;

    private static CubeListBuilder cropBoxes(float w, float h, float l, CubeDeformation grow) {
        float c = CROP_CHAMFER;
        return CubeListBuilder.create()
                .texOffs(0, 0).addBox(-w / 2, -h / 2 + c, c, w, h - 2 * c, l - 2 * c, grow)
                .texOffs(64, 0).addBox(-w / 2 + c, -h / 2, c, w - 2 * c, h, l - 2 * c, grow)
                .texOffs(0, 32).addBox(-w / 2 + c, -h / 2 + c, 0, w - 2 * c, h - 2 * c, l, grow)
                .texOffs(64, 32).addBox(-w / 2 + c / 2, -h / 2 + c / 2, c / 2, w - c, h - c, l - c, grow);
    }

    /** A Liquid Ant's crop size in units (a Queen's swells less); the texture generator uses the same numbers. */
    public static float cropWidth(Caste caste) {
        return Shape.of(caste).gasterW() * (caste == Caste.QUEEN ? 1.2F : 1.5F);
    }

    public static float cropHeight(Caste caste) {
        return Shape.of(caste).gasterH() * (caste == Caste.QUEEN ? 1.2F : 1.5F);
    }

    public static float cropLength(Caste caste) {
        return Shape.of(caste).gasterL() * (caste == Caste.QUEEN ? 1.1F : 1.25F);
    }

    /** How far the femurs sink when the ant flies, and how far the legs trail back (radians). */
    private static final float FLY_HANG = 0.8F;
    private static final float FLY_TRAIL = 0.2F;

    /** How fast a cap's propeller turns (radians a tick), and how far and how fast a halo rises and sinks (units, radians a tick). */
    private static final float PROPELLER_SPIN = 0.45F;
    private static final float HALO_BOB = 0.3F;
    private static final float HALO_BOB_SPEED = 0.09F;

    /** The pose the parts are in: the same one again changes nothing. */
    private AntPose posed;

    public void pose(AntPose pose) {
        if (pose == posed) {
            return;
        }
        posed = pose;
        body.loadPose(bodyRest);
        gaster.loadPose(gasterRest);
        head.loadPose(headRest);
        float walk = pose.walkAmount;
        float phase = pose.walkPhase;
        // Tripod gait: front and hind legs of one side move with the middle leg of the other.
        for (int i = 0; i < 6; i++) {
            femurs[i].loadPose(femurRest[i]);
            tibias[i].loadPose(tibiaRest[i]);
            int pair = i / 2;
            float side = i % 2 == 0 ? -1 : 1;
            boolean groupA = (pair % 2 == 0) == (side < 0);
            float p = phase + (groupA ? 0 : Mth.PI);
            float swing = Mth.sin(p) * 0.45F * walk;
            float lift = Math.max(0, Mth.cos(p)) * 0.35F * walk;
            femurs[i].yRot += swing * side;
            femurs[i].zRot += -side * lift;
            tibias[i].zRot += side * lift * 0.6F;
        }
        // Grooming: the front legs come up to the antennae.
        if (pose.groom > 0) {
            for (int i = 0; i < 2; i++) {
                float side = i % 2 == 0 ? -1 : 1;
                femurs[i].yRot += side * 0.7F * pose.groom;
                femurs[i].zRot += -side * 0.9F * pose.groom;
                tibias[i].zRot += -side * 0.8F * pose.groom;
            }
        }
        // In the air the legs hang down and trail a little.
        if (pose.fly > 0) {
            for (int i = 0; i < 6; i++) {
                float side = i % 2 == 0 ? -1 : 1;
                femurs[i].zRot += side * FLY_HANG * pose.fly;
                femurs[i].yRot -= side * FLY_TRAIL * pose.fly;
                tibias[i].zRot -= side * FLY_HANG * 0.4F * pose.fly;
            }
        }
        float bob = Mth.sin(phase * 2) * 0.25F * walk;
        body.y += bob + pose.bounce;
        gaster.y += bob + pose.bounce;
        // The body rears up when alarmed (soldiers), the head nods while eating or tending.
        body.xRot -= pose.rear * 0.35F;
        gaster.xRot += pose.rear * 0.25F + Mth.sin(pose.time * 0.07F) * 0.02F;
        head.xRot += pose.headPitch + pose.droop * 0.24F;
        head.yRot += pose.headYaw;
        if (pose.gasterPulse > 0) {
            float pulse = Mth.sin(pose.time * 0.25F) * 0.04F * pose.gasterPulse;
            gaster.xScale = 1 + pulse;
            gaster.yScale = 1 + pulse;
        } else {
            gaster.xScale = 1;
            gaster.yScale = 1;
        }
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            antennae[i].loadPose(antennaRest[i]);
            mandibles[i].loadPose(mandibleRest[i]);
            mandibles[i].visible = !pose.noMandibles;
            float wave = Mth.sin(pose.time * (0.21F + i * 0.04F) + i * 1.7F + pose.seed);
            antennae[i].xRot += wave * 0.18F * (1 + pose.alert) * (1 - pose.droop * 0.7F) + pose.droop * 0.85F;
            antennae[i].yRot += -side * Mth.cos(pose.time * 0.17F + i + pose.seed) * 0.15F;
            mandibles[i].yRot += side * pose.mandibleOpen * -0.35F + side * Mth.sin(pose.time * 0.3F) * 0.03F;
        }
        pattern.loadPose(gaster.storePose());
        pattern.xScale = gaster.xScale;
        pattern.yScale = gaster.yScale;
        pattern.zScale = gaster.zScale;
        crystalsBody.loadPose(body.storePose());
        crystalsBody.xRot = body.xRot;
        crystalsGaster.loadPose(gaster.storePose());
        if (pose.costume != null) {
            costumes.get(pose.costume).loadPose(body.storePose());
            costumeHeads.get(pose.costume).loadPose(head.storePose());
            ModelPart onGaster = costumeGasters.get(pose.costume);
            onGaster.loadPose(gaster.storePose());
            onGaster.xScale = gaster.xScale;
            onGaster.yScale = gaster.yScale;
        }
        for (String name : pose.wear) {
            wears.get(name).loadPose(body.storePose());
            wearHeads.get(name).loadPose(head.storePose());
            ModelPart onGaster = wearGasters.get(name);
            onGaster.loadPose(gaster.storePose());
            onGaster.xScale = gaster.xScale;
            onGaster.yScale = gaster.yScale;
            if (name.equals(CostumeParts.PROPELLER_CAP)) {
                propeller.yRot = pose.time * PROPELLER_SPIN;
            } else if (name.equals(CostumeParts.HALO) || name.equals(CostumeParts.HALO_GLOW)) {
                wearHeads.get(name).y += Mth.sin(pose.time * HALO_BOB_SPEED + pose.seed) * HALO_BOB;
            }
        }
        // The crop keeps its rest pose and size whatever the ant does: it only bobs and tilts with the body.
        crop.loadPose(cropRest);
        crop.y += gaster.y - gasterRest.y();
        crop.xRot += gaster.xRot - gasterRest.xRot();
        cropSkin.loadPose(crop.storePose());
        cropPlates.loadPose(crop.storePose());
    }

    /** A costume's parts on the thorax and the head. */
    public ModelPart costume(Costume costume) {
        return costumes.get(costume);
    }

    /** A costume's parts on the gaster. */
    public ModelPart costumeGaster(Costume costume) {
        return costumeGasters.get(costume);
    }

    /** A wear's parts on the thorax and the head. */
    public ModelPart wear(String name) {
        return wears.get(name);
    }

    /** Whether a wear has parts on the gaster at all. */
    public boolean wearsOnGaster(String name) {
        return gasterWears.contains(name);
    }

    public ModelPart wearGaster(String name) {
        return wearGasters.get(name);
    }

    /** The ant's back end (units, ant space): where a cart is hitched. */
    public static float rear(Caste caste, boolean replete) {
        Shape s = Shape.of(caste);
        return s.thoraxL() / 2 + 2.2F + (replete ? cropLength(caste) : s.gasterL() + 1.5F);
    }

    /** Where the carried thing sits: between the mandibles (units, ant space). */
    public float[] mouth() {
        Shape s = Shape.of(caste);
        return new float[] {0, -s.bodyHeight() + 0.8F, -s.thoraxL() / 2 - s.headL() - 1.4F};
    }

    /** How tall the ant stands, in units: the highest of its head, thorax hump and gaster. */
    public static float height(Caste caste) {
        Shape s = Shape.of(caste);
        float head = s.bodyHeight() + 0.8F + s.headH() / 2 + 0.5F;
        float thorax = s.bodyHeight() + s.thoraxH() / 2 + 1;
        float gaster = s.bodyHeight() + 0.6F + s.gasterH() / 2 + 0.4F;
        return Math.max(head, Math.max(thorax, gaster));
    }

    /** How long the ant is, in units (for scaling it to a size). */
    public static float length(Caste caste) {
        Shape s = Shape.of(caste);
        return s.headL() + s.thoraxL() + 2.5F + s.gasterL() + 1.5F;
    }
}
