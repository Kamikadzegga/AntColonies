package com.antcolonies.client.terrarium;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.simulation.ColonySimulator;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.port.LightCoordsUtil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.entity.PartEntity;
import org.jspecify.annotations.Nullable;

/** The fight on a Hunting Ground: a small stand-in of a mob the colony hunts, its hunters round it lunging in turn. */
public final class HuntVisuals {
    /** Ticks one mob is fought: it rises in the first RISE of them and falls in the last FALL. */
    public static final int BOUT = 260;
    public static final int RISE = 10;
    public static final int FALL = 20;
    /** The middle of the site, where the mob stands, in pixels. */
    public static final float SPOT = 8;
    /** Hunters lunge one after another: radians of that round a tick. */
    private static final float LUNGE_SPEED = 0.12F;
    /** The most room a mob takes on the site, in blocks, and the largest it is drawn compared to life. */
    private static final float MAX_WIDTH = 4.4F / 16;
    private static final float MAX_HEIGHT = 5.2F / 16;
    private static final float MAX_SCALE = 0.32F;
    /** The least a mob's longer side is drawn, in blocks: a tiny mob is drawn larger than life so it can be seen. */
    private static final float MIN_SIZE = 2.5F / 16;
    /** The longest a model is drawn along the ground, in blocks: a long mob such as a shark stays inside the case. */
    private static final float MAX_LENGTH = 9F / 16;
    /** Mobs whose height limit is raised, by entity id: a tall thin one is too small to read at the usual limit. */
    private static final Map<String, Float> SIZE_BOOST = Map.of("livingthings:giraffe", 1.35F);
    /** Data a mob gets when it spawns and a stand-in never does, by entity id: a lion's mane is what makes it a lion. */
    private static final Map<String, String> SPAWN_LOOKS = Map.of("livingthings:lion", "{IsMale:1b}");

    /** What a mob's model really covers, in blocks: its longer side across the ground and its height. */
    public record Extent(float width, float height) {}

    private static WeakReference<Level> standInLevel = new WeakReference<>(null);
    private static final Map<EntityType<?>, Optional<Entity>> STAND_INS = new HashMap<>();
    /** Mob types already reported as not drawable: each is logged once a game, not every frame. */
    private static final Set<EntityType<?>> REPORTED = new HashSet<>();
    private static final Map<EntityType<?>, Optional<Extent>> EXTENTS = new HashMap<>();
    /** {@link #SIZE_BOOST} by type, looked up once per type (drawing asks every frame); cleared with the stand-ins. */
    private static final Map<EntityType<?>, Float> BOOSTS = new HashMap<>();

    /** A mob of the type to take the drawing state from: made once per world, never added to it. */
    public static @Nullable Entity standIn(Level level, EntityType<?> type) {
        if (standInLevel.get() != level) {
            STAND_INS.clear();
            standInLevel = new WeakReference<>(level);
        }
        return STAND_INS.computeIfAbsent(type, t -> create(level, t)).orElse(null);
    }

    /**
     * The mob a species' hunters fight in one bout: its weighted pick, or the next of its targets that can be drawn.
     * Null when none can.
     */
    public static @Nullable Entity prey(Level level, @Nullable AntSpecies species, long seed) {
        List<AntSpecies.Combat.Target> targets = targets(species);
        EntityType<?> picked = target(species, seed);
        int first = 0;
        while (first < targets.size() - 1 && targets.get(first).entity().value() != picked) {
            first++;
        }
        for (int i = 0; i < targets.size(); i++) {
            Entity mob = standIn(level, targets.get((first + i) % targets.size()).entity().value());
            if (mob != null) {
                return mob;
            }
        }
        return null;
    }

    /** Stops drawing a mob type whose drawing failed: it is left out from now on, with one line in the log. */
    public static void undrawable(EntityType<?> type, RuntimeException error) {
        STAND_INS.put(type, Optional.empty());
        if (REPORTED.add(type)) {
            AntColonies.LOGGER.warn("Hunting Ground: {} could not be drawn and is left out", EntityType.getKey(type), error);
        }
    }

    /** Drops the stand-ins on leaving a world: each holds its level, which would otherwise stay in memory. */
    public static void clear() {
        STAND_INS.clear();
        EXTENTS.clear();
        BOOSTS.clear();
        standInLevel = new WeakReference<>(null);
    }

    /** The size of the model a mob is drawn with, measured once per type; null when it is not a plain living-mob model. */
    public static @Nullable Extent extent(EntityRenderDispatcher dispatcher, EntityType<?> type, Entity mob, float partialTicks) {
        return EXTENTS.computeIfAbsent(type, t -> Optional.ofNullable(measure(dispatcher, t, mob, partialTicks))).orElse(null);
    }

    /** Whether a mob may be drawn as it stands: its model is posed here first, where a failure is caught before anything is drawn. */
    public static boolean poses(EntityRenderDispatcher dispatcher, EntityType<?> type, Entity mob, float partialTicks) {
        if (leftOut(type)) {
            return false;
        }
        try {
            pose(dispatcher, mob, partialTicks);
            return true;
        } catch (RuntimeException e) {
            undrawable(type, e);
            return false;
        }
    }

    /** Whether a mob type has been left out after its drawing failed. */
    public static boolean leftOut(EntityType<?> type) {
        Optional<Entity> standIn = STAND_INS.get(type);
        return standIn != null && standIn.isEmpty();
    }

    private static @Nullable Extent measure(EntityRenderDispatcher dispatcher, EntityType<?> type, Entity mob, float partialTicks) {
        try {
            EntityModel<LivingEntity> model = pose(dispatcher, mob, partialTicks);
            if (model == null) {
                return null;
            }
            Bounds bounds = new Bounds();
            model.renderToBuffer(new PoseStack(), bounds, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            float[] low = bounds.low;
            float[] high = bounds.high;
            return high[0] < low[0] ? null : new Extent(Math.max(high[0] - low[0], high[2] - low[2]), high[1] - low[1]);
        } catch (RuntimeException e) {
            undrawable(type, e);
            return null;
        }
    }

    /** Poses a living mob's model as its renderer would, standing still; null when it is not a living-mob renderer. */
    @SuppressWarnings("unchecked")
    private static @Nullable EntityModel<LivingEntity> pose(EntityRenderDispatcher dispatcher, Entity mob, float partialTicks) {
        if (!(dispatcher.getRenderer(mob) instanceof LivingEntityRenderer<?, ?> renderer) || !(mob instanceof LivingEntity living)) {
            return null;
        }
        EntityModel<LivingEntity> model = (EntityModel<LivingEntity>) renderer.getModel();
        model.prepareMobModel(living, 0, 0, partialTicks);
        model.setupAnim(living, 0, 0, living.tickCount + partialTicks, 0, 0);
        return model;
    }

    /** Takes the corners of what a model draws, in place of drawing it. */
    private static final class Bounds implements VertexConsumer {
        final float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        final float[] high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        private void add(float x, float y, float z) {
            low[0] = Math.min(low[0], x);
            low[1] = Math.min(low[1], y);
            low[2] = Math.min(low[2], z);
            high[0] = Math.max(high[0], x);
            high[1] = Math.max(high[1], y);
            high[2] = Math.max(high[2], z);
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            add(x, y, z);
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            add((float) x, (float) y, (float) z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    private static Optional<Entity> create(Level level, EntityType<?> type) {
        try {
            Entity mob = type.create(level);
            if (mob == null && REPORTED.add(type)) {
                AntColonies.LOGGER.warn("Hunting Ground: {} cannot be made on the client and is not drawn", EntityType.getKey(type));
            }
            if (mob != null) {
                applySpawnLook(level, mob);
            }
            return Optional.ofNullable(mob);
        } catch (RuntimeException e) {
            // Any mod's mob may be a hunt target: one that can't be made off-world is not drawn.
            if (REPORTED.add(type)) {
                AntColonies.LOGGER.warn("Hunting Ground: {} cannot be made on the client and is not drawn", EntityType.getKey(type), e);
            }
            return Optional.empty();
        }
    }

    /** Gives a stand-in the data its mob would have been given on spawning, where the table has some for its type. */
    private static void applySpawnLook(Level level, Entity mob) {
        String look = SPAWN_LOOKS.get(EntityType.getKey(mob.getType()).toString());
        if (look == null) {
            return;
        }
        try {
            CompoundTag tag = mob.saveWithoutId(new CompoundTag());
            tag.merge(TagParser.parseTag(look));
            mob.load(tag);
        } catch (CommandSyntaxException | RuntimeException e) {
            AntColonies.LOGGER.warn("Hunting Ground: the look of {} could not be set", EntityType.getKey(mob.getType()), e);
        }
    }

    /** What a species' hunters fight in one bout: one of its hunt targets, by their weights. */
    public static EntityType<?> target(@Nullable AntSpecies species, long seed) {
        List<AntSpecies.Combat.Target> targets = targets(species);
        int total = targets.stream().mapToInt(AntSpecies.Combat.Target::weight).sum();
        int pick = Math.floorMod(Mth.murmurHash3Mixer((int) (seed ^ seed >>> 32)), Math.max(1, total));
        for (AntSpecies.Combat.Target target : targets) {
            pick -= target.weight();
            if (pick < 0) {
                return target.entity().value();
            }
        }
        return targets.get(0).entity().value();
    }

    private static List<AntSpecies.Combat.Target> targets(@Nullable AntSpecies species) {
        return species == null || species.combat().targets().isEmpty() ? ColonySimulator.DEFAULT_TARGETS : species.combat().targets();
    }

    /** How large a mob is drawn, so it fits the middle of the site: huge ones shrink, tiny ones are drawn up to a size that shows. */
    public static float scale(Entity mob, @Nullable Extent model) {
        float boost = BOOSTS.computeIfAbsent(mob.getType(), type -> SIZE_BOOST.getOrDefault(EntityType.getKey(type).toString(), 1F));
        return scale(width(mob), height(mob), model, boost);
    }

    /** The fit of a box, with its height limit raised by the boost, and a model longer than the site allows drawn shorter. */
    static float scale(float boxWidth, float boxHeight, @Nullable Extent model, float boost) {
        float width = Math.max(0.1F, boxWidth);
        float height = Math.max(0.1F, boxHeight);
        float fit = Math.min(MAX_WIDTH / width, MAX_HEIGHT * boost / height);
        float scale = Math.min(fit, Math.max(MAX_SCALE, MIN_SIZE / Math.max(width, height)));
        return model == null ? scale : Math.min(scale, MAX_LENGTH / Math.max(0.1F, model.width()));
    }

    /** How wide a mob looks: one of several parts is about as long as its parts laid end to end, whatever its own box. */
    public static float width(Entity mob) {
        float parts = 0;
        if (mob.isMultipartEntity() && mob.getParts() != null) {
            for (PartEntity<?> part : mob.getParts()) {
                parts += part.getBbWidth();
            }
        }
        return Math.max(mob.getBbWidth(), parts);
    }

    private static float height(Entity mob) {
        float height = mob.getBbHeight();
        if (mob.isMultipartEntity() && mob.getParts() != null) {
            for (PartEntity<?> part : mob.getParts()) {
                height = Math.max(height, part.getBbHeight());
            }
        }
        return height;
    }

    /** The side of the mob a hunter stands on, in radians round it. */
    public static float side(int hunter, int hunters) {
        return hunter * Mth.TWO_PI / hunters;
    }

    /** How far a hunter is into its lunge, 0 to 1: they go in turn, and hold back while the mob rises or falls. */
    public static float lunge(float time, float into, int hunter, int hunters) {
        if (into < RISE || into > BOUT - FALL) {
            return 0;
        }
        return Math.max(0, Mth.sin(time * LUNGE_SPEED + side(hunter, hunters)));
    }

    /** The side the mob faces: the hunter lunging at it. It swings between two hunters and turns among more. */
    public static float facing(float time, int hunters) {
        float phase = time * LUNGE_SPEED - Mth.HALF_PI;
        return hunters == 2 ? Mth.PI * (0.5F - 0.5F * Mth.cos(phase)) : -phase;
    }

    private HuntVisuals() {}
}
