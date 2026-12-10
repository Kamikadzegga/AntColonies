package com.antcolonies.client.renderer;

import java.util.Map;
import java.util.WeakHashMap;

import com.antcolonies.client.ClientSpecies;
import com.antcolonies.client.companion.CompanionLook;
import com.antcolonies.client.model.AntDrawer;
import com.antcolonies.client.model.AntModel;
import com.antcolonies.client.model.AntPose;
import com.antcolonies.content.entity.AntLike;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;
import com.antcolonies.content.entity.WildAnt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

/** Draws wild ants and Guard Ants with the shared ant model, in their species' colors. */
public class WildAntRenderer<T extends Mob & AntLike> extends EntityRenderer<T> {
    /** How much of a fight stance a soldier takes or drops a tick, 0..1. */
    private static final float REAR_RATE = 0.15F;
    /** How far a dead ant lies sunk on its back: the share of its height lifted again after the roll. */
    private static final float BACK_LIFT = 0.85F;
    /** A flying ant's rise and fall: radians a tick, and how far each way in model units. */
    private static final float HOVER_RATE = 0.3F;
    private static final float HOVER_HEIGHT = 0.4F;
    /** The most a winged ant's legs stride on the ground (AntPose.walkAmount). */
    private static final float WINGED_STRIDE = 0.3F;
    private final AntDrawer drawer;
    private final AntPose pose = new AntPose();
    /** Each ant's eased fight stance, kept while it is on screen (the render state is shared between ants). */
    private final Map<Entity, Stance> stances = new WeakHashMap<>();

    private static final class Stance {
        float amount;
        float time = Float.NaN;
    }

    /** The newer game's render state, filled right before each ant is drawn. */
    public static class State {
        int lightCoords;
        float ageInTicks;
        int outlineColor;
        Caste caste = Caste.WORKER;
        AntLook look = AntLook.UNKNOWN;
        float bodyRot;
        float walkPos;
        float walkSpeed;
        float deathTime;
        boolean hurt;
        boolean aggressive;
        /** The fight stance, eased in and out: rearing up, jaws working (soldiers). */
        float rear;
        float seed;
        float scale = 1;
        boolean sitting;
        /** ARGB of what it carries home (a home nest ant's harvest), 0 for nothing. */
        int carry;
        /** What it wears as a companion, or null. */
        @Nullable CompanionLook companion;
    }

    public WildAntRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.drawer = new AntDrawer(context.getModelSet());
        this.shadowRadius = 0.2F;
    }

    private final State state = new State();

    @Override
    public ResourceLocation getTextureLocation(T ant) {
        return AntDrawer.baseTexture(ant.caste());
    }

    @Override
    public void render(T ant, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light) {
        extractRenderState(ant, state, partialTicks);
        state.lightCoords = light;
        submit(state, poseStack, buffers);
        super.render(ant, yaw, partialTicks, poseStack, buffers, light);
    }

    public void extractRenderState(T ant, State state, float partialTicks) {
        state.ageInTicks = ant.tickCount + partialTicks;
        state.caste = ant.caste();
        state.look = ClientSpecies.look(ant.species());
        state.bodyRot = Mth.rotLerp(partialTicks, ant.yBodyRotO, ant.yBodyRot);
        state.walkPos = ant.walkAnimation.position(partialTicks);
        state.walkSpeed = Math.min(1, ant.walkAnimation.speed(partialTicks));
        state.deathTime = ant.deathTime > 0 ? ant.deathTime + partialTicks : 0;
        state.hurt = ant.hurtTime > 0 || ant.deathTime > 0;
        // The target is known only to the server; the melee goal's synced flag reaches every client.
        state.aggressive = ant.isAggressive();
        state.rear = stance(ant, state.aggressive && ant.caste() == Caste.SOLDIER, ant.tickCount + partialTicks);
        state.seed = (ant.getId() % 97) * 0.37F;
        state.scale = ant.renderScale();
        state.sitting = ant.sitting();
        CompanionData companion = Companions.get(ant);
        state.companion = companion == null ? null : CompanionLook.of(ant, companion, partialTicks);
        state.carry = ant instanceof WildAnt wild ? wild.carryColor() : 0;
    }

    public void submit(State state, PoseStack poseStack, MultiBufferSource collector) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180 - state.bodyRot));
        float length = 0.5F * AntDrawer.casteScale(state.caste) * state.scale;
        if (state.deathTime > 0) {
            float roll = Math.min(1, Mth.sqrt((state.deathTime - 1) / 20.0F * 1.6F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll * 180));
            // On its back it is lifted by its own height, so a big Queen does not sink into the ground.
            float height = AntModel.height(state.caste) * length * state.look.size() / AntModel.length(state.caste);
            poseStack.translate(0, -BACK_LIFT * height * roll, 0);
        }
        pose.reset();
        pose.time = state.ageInTicks;
        pose.seed = state.seed;
        pose.walkPhase = state.walkPos * 2.2F;
        pose.walkAmount = state.walkSpeed * 1.4F;
        if (state.sitting) {
            pose.walkAmount = 0;
            poseStack.translate(0, -0.04F * state.scale, 0);
        }
        if (state.rear > 0) {
            pose.rear = 0.6F * state.rear;
            pose.mandibleOpen = state.rear * (0.5F + 0.5F * Mth.sin(state.ageInTicks * 0.6F));
            pose.alert = state.rear;
        }
        if (state.caste == Caste.QUEEN) {
            pose.gasterPulse = 0.5F;
        }
        if (state.companion != null) {
            poseCompanion(state, state.companion);
        }
        int overlay = OverlayTexture.pack(0, OverlayTexture.v(state.hurt));
        drawer.draw(collector, poseStack, state.caste, state.look, pose, length, state.lightCoords, overlay, state.carry, state.outlineColor,
                state.companion);
        poseStack.popPose();
    }

    /** Moves an ant's fight stance toward on or off by the time gone since it was last drawn. */
    private float stance(Entity ant, boolean fighting, float now) {
        Stance stance = stances.computeIfAbsent(ant, key -> new Stance());
        float passed = Float.isNaN(stance.time) ? 0 : Mth.clamp(now - stance.time, 0, 20);
        stance.time = now;
        stance.amount = Mth.approach(stance.amount, fighting ? 1 : 0, passed * REAR_RATE);
        return stance.amount;
    }

    /** A companion's manners: its transformation's, and the little things it does while it stands around. */
    private void poseCompanion(State state, CompanionLook look) {
        if (look.jumping()) {
            pose.bounce = -Math.abs(Mth.sin(state.ageInTicks * 0.22F)) * 0.5F;
            pose.alert = 1;
        }
        if (look.sad()) {
            pose.droop = 1;
            pose.walkAmount *= 0.7F;
            pose.bounce = 0.5F + Mth.sin(state.ageInTicks * 0.05F) * 0.25F;
        }
        if (look.wings() != null) {
            // On the ground it only shuffles: a full stride would lift its hind legs into its folded wings.
            pose.walkAmount = Math.min(pose.walkAmount, WINGED_STRIDE);
        }
        if (look.wings() != null && look.wings().spread() > 0) {
            // On the wing: no steps in the air, hanging legs and a slow rise and fall. Nothing idle up there.
            float air = look.wings().spread();
            pose.fly = air;
            pose.walkAmount *= 1 - air;
            pose.bounce += Mth.sin(state.ageInTicks * HOVER_RATE) * HOVER_HEIGHT * air;
            return;
        }
        if (look.idle() == null || state.walkSpeed > 0.1F || state.aggressive) {
            return;
        }
        // In and out gently.
        float amount = Mth.sin(look.idleAmount() * Mth.PI);
        switch (look.idle()) {
            case LOOK -> {
                pose.headYaw = Mth.sin(look.idleAmount() * Mth.TWO_PI) * 0.6F;
                pose.alert = Math.max(pose.alert, amount);
            }
            case GROOM -> {
                pose.groom = amount * (0.75F + 0.25F * Mth.sin(state.ageInTicks * 0.7F));
                pose.headPitch = 0.25F * amount;
            }
            case REST -> pose.bounce += 0.9F * amount;
            case OWNER -> {
                pose.headYaw = look.ownerYaw() * amount;
                pose.headPitch = -0.25F * amount;
            }
        }
    }
}
