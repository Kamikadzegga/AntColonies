package com.antcolonies.client.model;

import com.antcolonies.AntColonies;
import com.antcolonies.core.registry.ModItems;

import java.util.function.Supplier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import org.jspecify.annotations.Nullable;

/** The worn chitin armor's extra parts (antennae, jaws, spines, wings), skinned from the armor texture's spare corners. */
public final class ChitinHelmetModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(AntColonies.id("chitin_helmet"), "main");
    public static final ModelLayerLocation SPINES = new ModelLayerLocation(AntColonies.id("chitin_chestplate_spines"), "main");
    public static final ModelLayerLocation WINGS = new ModelLayerLocation(AntColonies.id("chitin_chestplate_wings"), "main");

    private static @Nullable HumanoidModel<LivingEntity> helmet;
    private static @Nullable HumanoidModel<LivingEntity> spines;
    private static @Nullable HumanoidModel<LivingEntity> wings;

    private ChitinHelmetModel() {}

    public static LayerDefinition create() {
        MeshDefinition mesh = HumanoidModel.createMesh(LayerDefinitions.OUTER_ARMOR_DEFORMATION, 0.0F);
        PartDefinition head = mesh.getRoot().getChild("head");
        // The hat layer's corner of the texture holds the antennae.
        mesh.getRoot().addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        for (int side : new int[] {-1, 1}) {
            String name = side < 0 ? "right" : "left";
            // The scape: from the top of the helmet (y -9 with the armor's 1-pixel swell), near the front, up and outward.
            PartDefinition scape = head.addOrReplaceChild(name + "_antenna",
                    CubeListBuilder.create().texOffs(32, 0).addBox(-0.5F, -6.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(side * 2.0F, -9.0F, -3.5F, 0.35F, 0.0F, side * 0.35F));
            // The rest of the antenna, from the elbow forward, with the club at its tip (a 2-pixel box shrunk by 0.3).
            scape.addOrReplaceChild(name + "_antenna_tip",
                    CubeListBuilder.create().texOffs(36, 0).addBox(-0.5F, -0.5F, -6.0F, 1.0F, 1.0F, 6.0F)
                            .texOffs(50, 0).addBox(-1.0F, -1.0F, -7.2F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.3F)),
                    PartPose.offsetAndRotation(0.0F, -6.0F, 0.0F, -0.75F, side * -0.3F, 0.0F));
            // A jaw: from under the face, forward, a little down and in towards the other; a tooth on its inner side at the tip.
            head.addOrReplaceChild(name + "_jaw",
                    CubeListBuilder.create().texOffs(32, 8).addBox(-0.5F, -0.5F, -4.0F, 1.0F, 1.0F, 4.0F)
                            .texOffs(54, 8).addBox(side < 0 ? 0.5F : -1.5F, -0.5F, -4.0F, 1.0F, 1.0F, 1.0F),
                    PartPose.offsetAndRotation(side * 2.5F, -0.5F, -4.8F, 0.15F, side * 0.5F, 0.0F));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    public static LayerDefinition createSpines() {
        MeshDefinition mesh = HumanoidModel.createMesh(LayerDefinitions.OUTER_ARMOR_DEFORMATION, 0.0F);
        PartDefinition body = mesh.getRoot().getChild("body");
        for (int side : new int[] {-1, 1}) {
            body.addOrReplaceChild((side < 0 ? "right" : "left") + "_spine",
                    CubeListBuilder.create().texOffs(44, 8).addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 4.0F),
                    PartPose.offsetAndRotation(side * 2.0F, 3.0F, 2.6F, 0.55F, side * 0.4F, 0.0F));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    public static LayerDefinition createWings() {
        MeshDefinition mesh = HumanoidModel.createMesh(LayerDefinitions.OUTER_ARMOR_DEFORMATION, 0.0F);
        PartDefinition body = mesh.getRoot().getChild("body");
        for (int side : new int[] {-1, 1}) {
            // A flat wing 4 wide and 13 long, from the shoulders down past the waist, its tip a little out and back.
            body.addOrReplaceChild((side < 0 ? "right" : "left") + "_wing",
                    CubeListBuilder.create().texOffs(56, 16).addBox(side < 0 ? -4.0F : 0.0F, 0.0F, 0.0F, 4.0F, 13.0F, 0.0F),
                    PartPose.offsetAndRotation(side * 0.5F, 0.5F, 3.1F, 0.2F, 0.0F, -side * 0.2F));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    /** Bakes the models; called whenever entity models are (re)loaded. */
    public static void bake(EntityModelSet models) {
        helmet = new HumanoidModel<>(models.bakeLayer(LAYER));
        spines = new HumanoidModel<>(models.bakeLayer(SPINES));
        wings = new HumanoidModel<>(models.bakeLayer(WINGS));
    }

    private static IClientItemExtensions extensions(Supplier<@Nullable HumanoidModel<LivingEntity>> model) {
        return new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                HumanoidModel<LivingEntity> replacement = model.get();
                // Babies keep the plain armor, as on the newer game (its baby armor is a model of its own).
                if (replacement == null || entity.isBaby() || slot == EquipmentSlot.LEGS) {
                    return original;
                }
                return replacement;
            }
        };
    }

    /**
     * The worn look of a chitin armor piece, for its item's initializeClient: picked when it is drawn (the item is
     * made before the registry can say which one it is).
     */
    public static IClientItemExtensions extensionsFor(Item item) {
        return new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                return of(item).getHumanoidArmorModel(entity, stack, slot, original);
            }
        };
    }

    /** Every tier's helmet is the same ant's head, in its own skin; spines on the Hardened and Infernal chestplates, wings on the Void one. */
    private static IClientItemExtensions of(Item item) {
        if (item == ModItems.CHITIN_HELMET.get()) {
            return EXTENSIONS;
        }
        for (var tier : ModItems.CHITIN_TIERS.entrySet()) {
            if (tier.getValue().get("helmet").get() == item) {
                return EXTENSIONS;
            }
            if (tier.getValue().get("chestplate").get() == item) {
                return switch (tier.getKey()) {
                    case HARDENED, INFERNAL -> SPINE_EXTENSIONS;
                    case VOID -> WING_EXTENSIONS;
                    default -> IClientItemExtensions.DEFAULT;
                };
            }
        }
        return IClientItemExtensions.DEFAULT;
    }

    /** Every chitin helmet on adult humanoids and armor stands: the antennae and jaws. */
    public static final IClientItemExtensions EXTENSIONS = extensions(() -> helmet);
    /** Hardened and Infernal chestplates: the spines. */
    public static final IClientItemExtensions SPINE_EXTENSIONS = extensions(() -> spines);
    /** The Void chestplate: the wings. */
    public static final IClientItemExtensions WING_EXTENSIONS = extensions(() -> wings);
}
