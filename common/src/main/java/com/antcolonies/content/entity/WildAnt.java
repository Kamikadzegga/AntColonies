package com.antcolonies.content.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.antcolonies.AntColonies;
import com.antcolonies.companion.CompanionCommand;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.CompanionStats;
import com.antcolonies.companion.Companions;
import com.antcolonies.content.block.WildNestBlock;
import com.antcolonies.content.blockentity.HomeNestBlockEntity;
import com.antcolonies.content.blockentity.WildNestBlockEntity;
import com.antcolonies.content.item.ChitinGear;
import com.antcolonies.content.worldgen.AnthillAlarm;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModEntities;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.core.registry.ModSounds;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import org.jspecify.annotations.Nullable;

/** A wild ant, caught with Tweezers; its species comes from the biome it spawned in. */
public class WildAnt extends PathfinderMob implements AntLike, OwnableEntity {
    private static final EntityDataAccessor<String> DATA_SPECIES = SynchedEntityData.defineId(WildAnt.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Byte> DATA_CASTE = SynchedEntityData.defineId(WildAnt.class, EntityDataSerializers.BYTE);

    /** The colour of what it carries in its mandibles (0: nothing), for the renderer. */
    private static final EntityDataAccessor<Integer> DATA_CARRY = SynchedEntityData.defineId(WildAnt.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Byte> DATA_RANK = SynchedEntityData.defineId(WildAnt.class, EntityDataSerializers.BYTE);
    /** A Guard's growth over its own body (1.20.1 has no SCALE attribute): its hitbox grows with it. */
    private static final EntityDataAccessor<Float> DATA_GROWTH = SynchedEntityData.defineId(WildAnt.class, EntityDataSerializers.FLOAT);
    private static final float EYE_HEIGHT = 0.15F;

    /** Guards a giant anthill: its soldiers attack players who come close (not ones in a full Chitin set). */
    private boolean guardian;
    /** The anthill it belongs to, named by its Queen's spot (null for ants of no anthill). */
    private @Nullable BlockPos anthill;
    /** A great Queen's chamber: a player stepping into it raises the alarm. */
    private @Nullable AABB chamber;
    /** Players its anthill is alarmed at, and the game time each alarm ends. */
    private final Map<UUID, Long> alarms = new HashMap<>();
    /** Whether any alarm is on (worked out once a tick, server side). */
    private boolean alarmed;
    /** It left its anthill for another dimension: the anthill's hold that kept it in the world is gone. */
    private boolean strayed;

    /** An anthill ant's rank: royal guards are bigger and stronger soldiers, the great Queen twice any Queen's size. */
    public enum Rank {
        NORMAL, ROYAL, GREAT_QUEEN;

        /** One copy of values(), never changed: each call to values() makes a new array. */
        private static final Rank[] BY_ID = values();

        static Rank byId(int id) {
            return id >= 0 && id < BY_ID.length ? BY_ID[id] : NORMAL;
        }
    }

    /** One copy of Caste.values() for {@link #caste()}, read many times a tick; never changed. */
    private static final Caste[] CASTES = Caste.values();

    public static final int NEST_RANGE = 10;
    /** Crops and saplings an ant grows on one trip, like a bee's limit. */
    private static final int TENDS_PER_TRIP = 5;
    /** The home nest it lives in (a nest a player placed), or null for a wild ant. */
    private @Nullable BlockPos nest;
    /** How far (blocks) a wild nest's own ant walks from it. */
    public static final int WILD_NEST_RANGE = 5;
    /** The wild nest it walks around so players can spot the nest, or null. */
    private @Nullable BlockPos wildNest;
    private final List<ItemStack> carried = new ArrayList<>();
    private boolean returning;
    private int outTicks;
    private int tripTicks;
    private int tended;

    public WildAnt(EntityType<? extends WildAnt> type, Level level) {
        super(type, level);
        refreshDimensions();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 12.0)
                // Only one with Ant Wings ever flies.
                .add(Attributes.FLYING_SPEED, 0.5);
    }

    public static void registerSpawnPlacement(SpawnPlacementRegisterEvent event) {
        event.register(ModEntities.WILD_ANT.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                WildAnt::checkSpawnRules, SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    public static boolean checkSpawnRules(EntityType<WildAnt> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                          RandomSource random) {
        // The chance thins out both the spawns of a new chunk and the later ones, so 0 turns wild ants off.
        if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION)
                && random.nextDouble() >= AntConfig.get(AntConfig.WILD_SPAWN_CHANCE)) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        return Mob.checkMobSpawnRules(type, level, reason, pos, random) && below.isSolid();
    }

    /** The newer game's melee reach (see {@link BoxMeleeAttackGoal}). */
    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return BoxMeleeAttackGoal.reaches(this, target);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new BoxMeleeAttackGoal(this, 1.2, true) {
            @Override
            public boolean canUse() {
                // An alarmed anthill's workers swarm the intruder too.
                return (caste() == Caste.SOLDIER || companion() || alarmed && caste() == Caste.WORKER) && super.canUse();
            }
        });
        goalSelector.addGoal(2, new PanicGoal(this, 1.4) {
            @Override
            public boolean canUse() {
                return caste() != Caste.SOLDIER && !alarmed && !companion() && super.canUse();
            }
        });
        goalSelector.addGoal(3, new ReturnToNestGoal());
        goalSelector.addGoal(3, new GuardPostGoal());
        goalSelector.addGoal(3, new ReturnToRoomGoal());
        goalSelector.addGoal(4, new WorkLandGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                // A Royal Guard Ant keeps its post, and one in the air stays up.
                return !royalGuard() && !wings.airborne() && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 4.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        // An alarmed anthill goes for the players it is alarmed at, wherever they are in it.
        targetSelector.addGoal(0, new AlarmTargetGoal());
        // Hurting any ant of a group brings its soldiers.
        targetSelector.addGoal(1, new AlertSoldiersGoal());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                target -> guardian && caste() == Caste.SOLDIER && (!royalGuard() || atPost(target))));
    }

    // --- Royal Guard Ants: the great Queen's guard ---

    public boolean royalGuard() {
        return rank() == Rank.ROYAL && caste() == Caste.SOLDIER && !companion();
    }

    public BlockPos post() {
        return hasHome() ? getHomePosition() : blockPosition();
    }

    public boolean atPost(Entity other) {
        return other.distanceToSqr(Vec3.atBottomCenterOf(post())) <= Mth.square(AntConfig.get(AntConfig.ROYAL_GUARD_REACH));
    }

    public boolean withinLeash(Entity other) {
        return other.distanceToSqr(Vec3.atBottomCenterOf(post())) <= Mth.square(AntConfig.get(AntConfig.ROYAL_GUARD_LEASH));
    }

    @Override
    protected Component getTypeName() {
        CompanionData data = Companions.get(this);
        if (data != null) {
            return Companions.guardName(data);
        }
        return royalGuard() ? Component.translatable("entity." + AntColonies.MODID + ".royal_guard_ant") : super.getTypeName();
    }

    /** A Royal Guard Ant with nothing to fight walks back to its post and stands there. */
    private class GuardPostGoal extends Goal {
        private int retry;

        GuardPostGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return royalGuard() && getTarget() == null && distanceToSqr(Vec3.atBottomCenterOf(post())) > 1.0;
        }

        @Override
        public boolean canContinueToUse() {
            return royalGuard() && getTarget() == null && distanceToSqr(Vec3.atBottomCenterOf(post())) > 0.3;
        }

        @Override
        public void start() {
            retry = 0;
        }

        @Override
        public void tick() {
            if (--retry <= 0) {
                retry = 20;
                Vec3 at = Vec3.atBottomCenterOf(post());
                getNavigation().moveTo(at.x, at.y, at.z, 1.0);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    /**
     * An anthill's ant outside its room with nothing to fight (after a chase, or carried off) walks straight back into
     * it: a stroll alone only brings it back from near the room.
     */
    private class ReturnToRoomGoal extends Goal {
        private int retry;

        ReturnToRoomGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return anthill != null && hasHome() && !royalGuard() && !companion() && getTarget() == null && !isWithinHome();
        }

        /** It walks on a step into the room, so it doesn't stop on the very edge. */
        @Override
        public boolean canContinueToUse() {
            double inside = Math.max(1, getHomeRadius() - 1);
            return anthill != null && hasHome() && getTarget() == null
                    && distanceToSqr(Vec3.atBottomCenterOf(getHomePosition())) > inside * inside;
        }

        @Override
        public void start() {
            retry = 0;
        }

        @Override
        public void tick() {
            if (--retry <= 0) {
                retry = 20;
                Vec3 at = Vec3.atBottomCenterOf(getHomePosition());
                getNavigation().moveTo(at.x, at.y, at.z, 1.0);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_SPECIES, ModRegistries.COMMON.toString());
        entityData.define(DATA_CASTE, (byte) Caste.WORKER.ordinal());
        entityData.define(DATA_CARRY, 0);
        entityData.define(DATA_RANK, (byte) 0);
        entityData.define(DATA_GROWTH, 1.0F);
    }

    public Rank rank() {
        return Rank.byId(entityData.get(DATA_RANK));
    }

    /** Makes it a royal guard or the great Queen (after its caste: the rank scales the caste's size and strength). */
    public void setRank(Rank rank) {
        entityData.set(DATA_RANK, (byte) rank.ordinal());
        applyCaste();
    }

    @Override
    public float renderScale() {
        if (companion()) {
            return CompanionStats.size(caste());
        }
        return switch (rank()) {
            case GREAT_QUEEN -> 2.0F;
            case ROYAL -> 1.3F;
            case NORMAL -> 1.0F;
        };
    }

    @Override
    public ResourceLocation species() {
        ResourceLocation id = ResourceLocation.tryParse(entityData.get(DATA_SPECIES));
        return id == null ? ModRegistries.COMMON : id;
    }

    public void setSpecies(ResourceLocation species) {
        entityData.set(DATA_SPECIES, species.toString());
    }

    @Override
    public Caste caste() {
        byte id = entityData.get(DATA_CASTE);
        return id >= 0 && id < CASTES.length ? CASTES[id] : Caste.WORKER;
    }

    public void setCaste(Caste caste) {
        entityData.set(DATA_CASTE, (byte) caste.ordinal());
        applyCaste();
    }

    // --- Body size: what the SCALE attribute does on newer versions ---

    /** Its caste's and rank's body size over the entity type's (the base the SCALE attribute had). */
    private float baseScale() {
        Caste caste = caste();
        Rank rank = rank();
        // In double, then float, as the SCALE attribute gives it: 1.3F * 1.3F is a hair under 1.69, and a Royal Guard
        // that wide could never step off a path node's center (1.20.1's waypoint check).
        double scale = caste == Caste.QUEEN ? 1.6 : caste == Caste.SOLDIER ? 1.3 : 1.0;
        return (float) (rank == Rank.ROYAL ? scale * 1.3 : rank == Rank.GREAT_QUEEN ? scale * 2.0 : scale);
    }

    public float growth() {
        return entityData.get(DATA_GROWTH);
    }

    @Override
    public boolean setGrowth(float growth) {
        if (growth() == growth) {
            return false;
        }
        entityData.set(DATA_GROWTH, growth);
        return true;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return super.getDimensions(pose).scale(baseScale() * growth());
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return EYE_HEIGHT * dimensions.height / getType().getHeight();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_CASTE.equals(key) || DATA_RANK.equals(key) || DATA_GROWTH.equals(key)) {
            refreshDimensions();
        }
    }

    // --- The newer versions' home names over 1.20.1's restriction ---

    public void setHomeTo(BlockPos pos, int radius) {
        restrictTo(pos, radius);
    }

    public boolean hasHome() {
        return hasRestriction();
    }

    public BlockPos getHomePosition() {
        return getRestrictCenter();
    }

    public float getHomeRadius() {
        return getRestrictRadius();
    }

    public void clearHome() {
        clearRestriction();
    }

    public boolean isWithinHome() {
        return isWithinRestriction();
    }

    public boolean isWithinHome(BlockPos pos) {
        return isWithinRestriction(pos);
    }

    private void applyCaste() {
        Caste caste = caste();
        Rank rank = rank();
        double health = caste == Caste.QUEEN ? 10 : caste == Caste.SOLDIER ? 8 : 4;
        double damage = caste == Caste.SOLDIER ? 2.5 : 1.0;
        double speed = caste == Caste.QUEEN ? 0.18 : 0.28;
        double armor = 0;
        if (rank == Rank.ROYAL) {
            health = 18;
            damage = 3.5;
            armor = 4;
            speed = 0.3;
        } else if (rank == Rank.GREAT_QUEEN) {
            health = 40;
            speed = 0.1;
        }
        set(Attributes.MAX_HEALTH, health);
        set(Attributes.ATTACK_DAMAGE, damage);
        set(Attributes.MOVEMENT_SPEED, speed);
        set(Attributes.ARMOR, armor);
        // An anthill's ants keep chasing an intruder through its tunnels.
        set(Attributes.FOLLOW_RANGE, guardian ? 24 : 12);
        setHealth(getMaxHealth());
    }

    private void set(Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                                  @Nullable SpawnGroupData groupData, @Nullable CompoundTag spawnTag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData, spawnTag);
        if (reason != MobSpawnType.TRIGGERED && !companion()) {
            setSpecies(speciesFor(level, blockPosition(), getRandom()));
            double roll = getRandom().nextDouble();
            // A spawner (a mob farm's too) makes workers and soldiers only, never a Queen.
            double queen = reason == MobSpawnType.SPAWNER ? 0 : AntConfig.get(AntConfig.WILD_QUEEN_CHANCE);
            setCaste(roll < queen ? Caste.QUEEN
                    : roll < queen + AntConfig.get(AntConfig.WILD_SOLDIER_CHANCE) ? Caste.SOLDIER
                    : Caste.WORKER);
        }
        return data;
    }

    public static ResourceLocation speciesFor(ServerLevelAccessor level, BlockPos pos, RandomSource random) {
        return speciesFor(level.registryAccess(), level.getBiome(pos), random);
    }

    /** A species that lives in a biome, or Common Ants where none does. */
    public static ResourceLocation speciesFor(RegistryAccess registries, Holder<Biome> biome, RandomSource random) {
        List<ResourceLocation> candidates = natives(registries, biome);
        return candidates.isEmpty() ? ModRegistries.COMMON : candidates.get(random.nextInt(candidates.size()));
    }

    /**
     * Every species that lives in a biome. Where nest dwellers are at home (Crimson Ants in a crimson forest), they
     * are the biome's ants, and the species whose nests they live in is not.
     */
    public static List<ResourceLocation> natives(RegistryAccess registries, Holder<Biome> biome) {
        List<ResourceLocation> natives = new ArrayList<>();
        List<ResourceLocation> dwellers = new ArrayList<>();
        registries.lookup(ModRegistries.SPECIES).ifPresent(lookup -> lookup.listElements().forEach(entry -> {
            AntSpecies species = entry.value();
            if (species.spawn().isPresent() && biome.is(species.spawn().get())) {
                natives.add(entry.key().location());
                if (entry.is(WildNestBlockEntity.NEST_DWELLERS)) {
                    dwellers.add(entry.key().location());
                }
            }
        }));
        return dwellers.isEmpty() ? natives : dwellers;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // The newer game's Mob saves its home; 1.20.1's restriction is not saved, so the ant keeps it here (same keys).
        if (hasRestriction()) {
            tag.putIntArray("home_pos", new int[] {getRestrictCenter().getX(), getRestrictCenter().getY(), getRestrictCenter().getZ()});
            tag.putInt("home_radius", (int) getRestrictRadius());
        }
        ValueOutput output = ValueOutput.of(tag, level().registryAccess());
        output.putString("species", species().toString());
        output.putString("caste", caste().getSerializedName());
        output.putBoolean("guardian", guardian);
        output.putString("rank", rank().name().toLowerCase(Locale.ROOT));
        if (guardian || anthill != null) {
            output.store("anthill_level", Level.RESOURCE_KEY_CODEC, level().dimension());
        }
        if (strayed) {
            output.putBoolean("strayed", true);
        }
        if (anthill != null) {
            output.putLong("anthill", anthill.asLong());
        }
        if (chamber != null) {
            output.putIntArray("chamber", new int[] {(int) Math.floor(chamber.minX), (int) Math.floor(chamber.minY), (int) Math.floor(chamber.minZ),
                    (int) Math.ceil(chamber.maxX), (int) Math.ceil(chamber.maxY), (int) Math.ceil(chamber.maxZ)});
        }
        long now = level().getGameTime();
        var alarmList = output.childrenList("alarms");
        alarms.forEach((player, until) -> {
            if (until > now) {
                var entry = alarmList.addChild();
                entry.store("player", UUIDUtil.CODEC, player);
                entry.putLong("until", until);
            }
        });
        if (wildNest != null) {
            output.putLong("wild_nest", wildNest.asLong());
        }
        if (nest != null) {
            output.putLong("nest", nest.asLong());
            output.store("nest_level", Level.RESOURCE_KEY_CODEC, level().dimension());
            output.putBoolean("returning", returning);
            output.putInt("out_ticks", outTicks);
            output.putInt("trip_ticks", tripTicks);
            output.putInt("tended", tended);
            output.store("carried", ItemStack.CODEC.listOf(), List.copyOf(carried));
        }
        if (growth() != 1) {
            output.putFloat("growth", growth());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int[] home = tag.getIntArray("home_pos");
        if (home.length == 3 && tag.contains("home_radius")) {
            restrictTo(new BlockPos(home[0], home[1], home[2]), tag.getInt("home_radius"));
        }
        ValueInput input = ValueInput.of(tag, level().registryAccess());
        ResourceLocation id = ResourceLocation.tryParse(input.getStringOr("species", ModRegistries.COMMON.toString()));
        setSpecies(id != null ? id : ModRegistries.COMMON);
        setGrowth(input.getFloatOr("growth", 1.0F));
        guardian = input.getBooleanOr("guardian", false);
        anthill = input.getLong("anthill").map(BlockPos::of).orElse(null);
        chamber = input.getIntArray("chamber").filter(box -> box.length == 6)
                .map(box -> new AABB(box[0], box[1], box[2], box[3], box[4], box[5])).orElse(null);
        alarms.clear();
        input.childrenListOrEmpty("alarms").forEach(entry -> entry.read("player", UUIDUtil.CODEC)
                .ifPresent(player -> alarms.put(player, entry.getLongOr("until", 0))));
        input.getLong("wild_nest").ifPresent(packed -> setWildNest(BlockPos.of(packed)));
        input.getLong("nest").ifPresent(packed -> {
            // A copy in another dimension (it went through a portal) is no ant of that nest any more; old saves name no dimension.
            if (input.read("nest_level", Level.RESOURCE_KEY_CODEC).filter(saved -> !saved.equals(level().dimension())).isPresent()) {
                return;
            }
            setNest(BlockPos.of(packed));
            returning = input.getBooleanOr("returning", false);
            outTicks = input.getIntOr("out_ticks", 0);
            tripTicks = input.getIntOr("trip_ticks", tripTicks);
            tended = input.getIntOr("tended", 0);
            carried.clear();
            input.read("carried", ItemStack.CODEC.listOf()).ifPresent(carried::addAll);
            updateCarry();
        });
        String caste = input.getStringOr("caste", "worker");
        for (Caste value : Caste.values()) {
            if (value.getSerializedName().equals(caste)) {
                entityData.set(DATA_CASTE, (byte) value.ordinal());
            }
        }
        String rank = input.getStringOr("rank", "");
        for (Rank value : Rank.values()) {
            if (value.name().toLowerCase(Locale.ROOT).equals(rank)) {
                entityData.set(DATA_RANK, (byte) value.ordinal());
            }
        }
        if (guardian && anthill == null && hasHome()) {
            // An anthill ant from before 0.2.0: all of them were kept near the Queen's spot, which names the anthill.
            anthill = getHomePosition();
            if (caste() == Caste.QUEEN && rank.isEmpty()) {
                setRank(Rank.GREAT_QUEEN);
            }
        }
        strayed = input.getBooleanOr("strayed", false);
        // A copy in another dimension (it went through a portal) is no ant of that anthill any more; old saves name no dimension.
        if (input.read("anthill_level", Level.RESOURCE_KEY_CODEC).filter(saved -> !saved.equals(level().dimension())).isPresent()) {
            leaveAnthill();
        }
    }

    /** Leaves its anthill for good: no guard, no alarm, no room to go back to, and it may despawn like any wild ant. */
    private void leaveAnthill() {
        boolean anthillAnt = guardian || anthill != null;
        setGuardian(false);
        anthill = null;
        chamber = null;
        alarms.clear();
        alarmed = false;
        if (rank() != Rank.NORMAL) {
            // It left the Queen's guard; a new rank fills its health, which the trip did not.
            float health = getHealth();
            setRank(Rank.NORMAL);
            setHealth(Math.min(health, getMaxHealth()));
        }
        if (anthillAnt && nest == null && wildNest == null) {
            clearHome();
            // Its anthill made it stay; nothing else does now.
            strayed = true;
        }
    }

    /** One that strayed from its anthill is kept only by what keeps any mob (a name tag, a lead, being recruited). */
    @Override
    public boolean isPersistenceRequired() {
        return super.isPersistenceRequired() && !strayed;
    }

    @Override
    public void setPersistenceRequired() {
        strayed = false;
        super.setPersistenceRequired();
    }

    public boolean guardian() {
        return guardian;
    }

    public void setGuardian(boolean guardian) {
        this.guardian = guardian;
        // An anthill's ants keep chasing an intruder through its tunnels (as applyCaste sets it).
        set(Attributes.FOLLOW_RANGE, guardian ? 24 : 12);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        // The game lets no mob go for a ghast: a Guard Ant does, for the one its owner hit.
        if (companion() && target instanceof Ghast) {
            return target.canBeSeenAsEnemy();
        }
        // A Guard Ant bites back like a wolf, even at a player its wild kin leave alone.
        return (companion() || hostileTo(target)) && super.canAttack(target);
    }

    /** Whether it would fight this one (whatever the difficulty): anyone not in a full Chitin set, or whom its anthill is alarmed at. */
    public boolean hostileTo(LivingEntity target) {
        return !ignores(target) || alarmedAt(target);
    }

    public @Nullable BlockPos anthill() {
        return anthill;
    }

    public void setAnthill(@Nullable BlockPos anthill) {
        this.anthill = anthill == null ? null : anthill.immutable();
    }

    public @Nullable AABB chamber() {
        if (chamber == null && rank() == Rank.GREAT_QUEEN && anthill != null) {
            // A Queen from before 0.2.0: her chamber was about this big round her spot.
            return new AABB(anthill).inflate(4.5, 0, 4.5).expandTowards(0, 4, 0).move(0, -0.5, 0);
        }
        return chamber;
    }

    public void setChamber(@Nullable AABB chamber) {
        this.chamber = chamber;
    }

    public boolean alarmedAt(LivingEntity target) {
        Long until = target instanceof Player ? alarms.get(target.getUUID()) : null;
        return until != null && until > level().getGameTime();
    }

    public boolean alarmed() {
        return alarmed;
    }

    public void alarm(Player player, long until) {
        alarms.merge(player.getUUID(), until, Math::max);
        alarmed = true;
    }

    /** An alarmed ant after a living intruder: only then may it leave its room. */
    private boolean chasing() {
        LivingEntity target = getTarget();
        return alarmed && target != null && target.isAlive();
    }

    @Override
    public boolean isWithinRestriction(BlockPos pos) {
        // An alarmed ant chases an intruder anywhere; otherwise (and once the chase is over) it keeps to its room.
        return chasing() || super.isWithinRestriction(pos);
    }

    @Override
    public boolean hurt(DamageSource source, float damage) {
        if (level() instanceof ServerLevel level && anthill != null && source.getEntity() instanceof Player player && !AnthillAlarm.exempt(player)) {
            // Striking an anthill's ant (its great Queen too, who can't be hurt) brings the whole anthill down on you.
            AnthillAlarm.raise(level, anthill, player, AnthillAlarm.Reason.ATTACK);
        }
        return super.hurt(source, damage);
    }

    public static boolean ignores(LivingEntity target) {
        return target instanceof Player player && ChitinGear.fullSet(player);
    }

    /** 26.1.2 never lets a persistent mob go idle: anthill ants rest unless a player is within the no-despawn distance. */
    @Override
    public void checkDespawn() {
        int idle = getNoActionTime();
        super.checkDespawn();
        if (isPersistenceRequired() && !isRemoved() && getNoActionTime() == 0 && idle > 0) {
            int near = getType().getCategory().getNoDespawnDistance();
            Player player = level().getNearestPlayer(this, -1.0);
            if (player == null || player.distanceToSqr(this) >= near * near) {
                setNoActionTime(idle);
            }
        }
    }

    /** A wild ant despawns, a wild Queen too; an anthill's (its great Queen, its guards), a nest's and a companion stay. */
    @Override
    public boolean removeWhenFarAway(double distance) {
        return !guardian && nest == null && wildNest == null && !companion();
    }

    /** A nest's ant stays while it has its nest: a wild nest's until {@link #watchWildNest} lets it go, a home nest's until the nest is gone. */
    @Override
    public boolean requiresCustomPersistence() {
        return wildNest != null || nest != null || super.requiresCustomPersistence();
    }

    // --- A wild nest's own ant: it walks around the nest while a player is near ---

    public void setWildNest(BlockPos pos) {
        wildNest = pos.immutable();
        setHomeTo(wildNest, WILD_NEST_RANGE);
    }

    public @Nullable BlockPos wildNest() {
        return wildNest;
    }

    /** Goes back in once no player is near, and lives wild from then on if its nest is gone or has become a home. */
    private void watchWildNest(ServerLevel level) {
        if (!level.isLoaded(wildNest)) {
            return;
        }
        BlockState state = level.getBlockState(wildNest);
        if (!(state.getBlock() instanceof WildNestBlock) || state.getValue(WildNestBlock.HOME)) {
            wildNest = null;
            clearHome();
        } else if (!level.hasNearbyAlivePlayer(wildNest.getX() + 0.5, wildNest.getY() + 0.5, wildNest.getZ() + 0.5,
                WildNestBlockEntity.ANT_LEAVE_RANGE)) {
            discard();
        }
    }

    /** Tells its wild nest it won't come back: the nest sends out another after a while. */
    private void leaveWildNest() {
        if (wildNest != null && level() instanceof ServerLevel server && server.isLoaded(wildNest)
                && server.getBlockEntity(wildNest) instanceof WildNestBlockEntity nestEntity) {
            nestEntity.antLost();
        }
        wildNest = null;
    }

    /** Whether this is an anthill's Queen: she can't be hurt and never despawns, so she only leaves in a Test Tube. */
    public boolean isAnthillQueen() {
        return guardian && caste() == Caste.QUEEN;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (isAnthillQueen() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPushable() {
        // Nothing shoves the anthill's Queen out of her chamber.
        return !isAnthillQueen() && super.isPushable();
    }

    // --- Home nests: ants that live in a nest a player placed, working the land around it like bees ---

    public void setNest(BlockPos pos) {
        nest = pos.immutable();
        setHomeTo(nest, NEST_RANGE);
        tripTicks = 1200 + getRandom().nextInt(1200);
    }

    public @Nullable BlockPos nest() {
        return nest;
    }

    public boolean returning() {
        return returning;
    }

    public void goHome() {
        returning = true;
    }

    public List<ItemStack> carried() {
        return carried;
    }

    public int carryColor() {
        return entityData.get(DATA_CARRY);
    }

    private void updateCarry() {
        entityData.set(DATA_CARRY, carried.isEmpty() ? 0 : loadColor(carried.get(0)));
    }

    private static int loadColor(ItemStack stack) {
        Item item = stack.getItem();
        int rgb = item == Items.WHEAT || item == Items.WHEAT_SEEDS ? 0xE3C95A : item == Items.CARROT ? 0xE8862A : item == Items.POTATO ? 0xC9A35A
                : item == Items.BEETROOT || item == Items.BEETROOT_SEEDS ? 0x9E2A2B : item == Items.SWEET_BERRIES ? 0xB8202A
                : item == Items.NETHER_WART ? 0x8A1A1A : item == Items.PUMPKIN ? 0xE3902D : item == Items.MELON_SLICE || item == Items.MELON ? 0x6EA33A
                : 0xD8C49A;
        return 0xFF000000 | rgb;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof ServerLevel server) {
            wings.tick();
            Companions.rest(this);
            if (!alarms.isEmpty()) {
                long now = server.getGameTime();
                if (tickCount % 40 == 0) {
                    alarms.values().removeIf(until -> until <= now);
                }
                alarmed = alarms.values().stream().anyMatch(until -> until > now);
            } else {
                alarmed = false;
            }
            // A Royal Guard Ant lets go of anyone who gets away from its post, and goes back to the Queen.
            if (royalGuard() && getTarget() != null && !withinLeash(getTarget())) {
                setTarget(null);
            }
            // The great Queen watches her chamber: whoever steps in raises the alarm.
            if (tickCount % 10 == 0 && rank() == Rank.GREAT_QUEEN && anthill != null && chamber() != null) {
                for (Player player : server.getEntitiesOfClass(Player.class, chamber(), player -> !AnthillAlarm.exempt(player))) {
                    AnthillAlarm.raise(server, anthill, player, AnthillAlarm.Reason.QUEEN);
                }
            }
        }
        if (wildNest != null && level() instanceof ServerLevel server && tickCount % WildNestBlockEntity.ANT_CHECK_INTERVAL == 0) {
            watchWildNest(server);
        }
        if (nest != null && !level().isClientSide() && !returning) {
            outTicks++;
            if (outTicks > tripTicks || !HomeNestBlockEntity.foragingWeather(level(), nest)) {
                returning = true;
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        leaveHomeNest();
        leaveWildNest();
        super.die(source);
    }

    /** Caught in Tweezers: it leaves the world without dying, so its nest must still be told. */
    public void caught() {
        leaveHomeNest();
        leaveWildNest();
        discard();
    }

    /**
     * Gone for good in any other way too (another mod took it, it left the dimension): its home nest is told all the same.
     * A catcher's saved copy still carries its crops, so they are dropped only when it leaves the dimension (its copy there drops its nest and load).
     */
    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        Entity.RemovalReason reason = getRemovalReason();
        if (reason != null && reason != Entity.RemovalReason.UNLOADED_TO_CHUNK && reason != Entity.RemovalReason.UNLOADED_WITH_PLAYER) {
            leaveHomeNest(reason == Entity.RemovalReason.CHANGED_DIMENSION);
        }
    }

    // --- A companion: recruited, it has no nest and no anthill any more ---

    public boolean companion() {
        return Companions.isCompanion(this);
    }

    /** A Guard Ant's owner, as a pet's: the game and other mods can tell whose it is. A wild ant has none. */
    @Override
    public @Nullable UUID getOwnerUUID() {
        CompanionData data = Companions.get(this);
        return data == null ? null : data.owner().map(CompanionData.Owner::id).orElse(null);
    }

    /** As a tamed wolf: its owner, and whoever its owner counts as an ally, is its ally too. */
    @Override
    public boolean isAlliedTo(Entity other) {
        LivingEntity owner = getOwner();
        if (owner != null && (other == owner || owner.isAlliedTo(other))) {
            return true;
        }
        return super.isAlliedTo(other);
    }

    @Override
    public boolean sitting() {
        CompanionData data = Companions.get(this);
        return data != null && data.command() == CompanionCommand.STAY && !walkAnimation.isMoving();
    }

    /** Leaves whatever it belonged to, in peace. */
    public void leaveHome() {
        leaveHomeNest();
        leaveWildNest();
        setGuardian(false);
        anthill = null;
        chamber = null;
        alarms.clear();
        alarmed = false;
        returning = false;
        clearHome();
        if (rank() != Rank.NORMAL) {
            // It left the Queen's guard.
            setRank(Rank.NORMAL);
        }
    }

    /** Tells its home nest it won't come back (the nest raises a new ant) and drops what it carried. */
    private void leaveHomeNest() {
        leaveHomeNest(true);
    }

    private void leaveHomeNest(boolean dropCarried) {
        if (nest != null && level() instanceof ServerLevel server) {
            // An unloaded nest is not loaded for this: it counts the ant off when it ticks again.
            if (!server.isLoaded(nest)) {
                HomeNestBlockEntity.lostWhileUnloaded(server, nest);
            } else if (server.getBlockEntity(nest) instanceof HomeNestBlockEntity home) {
                home.lost();
            }
            if (dropCarried) {
                carried.forEach(stack -> spawnAtLocation(stack));
            }
            carried.clear();
            nest = null;
        }
    }

    private void enterNest(ServerLevel level) {
        if (!level.isLoaded(nest)) {
            // Its nest's chunk is not loaded: it waits there rather than load it.
            return;
        }
        if (!(level.getBlockEntity(nest) instanceof HomeNestBlockEntity home)) {
            // The nest is gone: it drops what it carried and lives wild from now on.
            carried.forEach(stack -> spawnAtLocation(stack));
            carried.clear();
            updateCarry();
            nest = null;
            clearHome();
            returning = false;
            return;
        }
        home.returned(ItemStack.EMPTY);
        for (ItemStack stack : carried) {
            ItemStack rest = home.store(stack);
            if (!rest.isEmpty()) {
                Block.popResource(level, nest.above(), rest);
            }
        }
        carried.clear();
        // Counted home: leaving the world now must not count it lost as well.
        nest = null;
        discard();
    }

    /** Whether a block could be work for a home nest's ants at all: a quick test before the closer look. */
    public static boolean farmed(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.NETHER_WART) || state.is(Blocks.PUMPKIN)
                || state.is(Blocks.MELON) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.BEE_GROWABLES);
    }

    public static boolean ripe(Level level, BlockPos pos) {
        return ripe(level, pos, level.getBlockState(pos));
    }

    /** The same for a state already in hand. */
    public static boolean ripe(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        if (state.is(Blocks.SWEET_BERRY_BUSH)) {
            return state.getValue(SweetBerryBushBlock.AGE) >= 2;
        }
        if (state.is(Blocks.NETHER_WART)) {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        }
        if (state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                // A stem in a chunk that isn't loaded is left there: asking for its block would load the chunk.
                if (!level.isLoaded(pos.relative(side))) {
                    continue;
                }
                BlockState stem = level.getBlockState(pos.relative(side));
                if (stem.getBlock() instanceof AttachedStemBlock && stem.getValue(AttachedStemBlock.FACING) == side.getOpposite()) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean growable(Level level, BlockPos pos) {
        return growable(level, pos, level.getBlockState(pos));
    }

    /** The same for a state already in hand: only what {@link #tend} can move on (no full-grown stem, no cave vines). */
    public static boolean growable(Level level, BlockPos pos, BlockState state) {
        if (state.is(BlockTags.SAPLINGS)) {
            return state.getBlock() instanceof SaplingBlock;
        }
        if (!state.is(BlockTags.BEE_GROWABLES) || ripe(level, pos, state)) {
            return false;
        }
        return state.getBlock() instanceof CropBlock crop ? !crop.isMaxAge(state)
                : state.getBlock() instanceof StemBlock ? state.getValue(StemBlock.AGE) < StemBlock.MAX_AGE
                : state.is(Blocks.SWEET_BERRY_BUSH);
    }

    /** Whether it may change crops at all: the mobGriefing rule, and any mod that guards land, can stop it. */
    public boolean mayFarm(ServerLevel level) {
        return ForgeEventFactory.getMobGriefingEvent(level, this);
    }

    public boolean harvest(ServerLevel level, BlockPos pos) {
        if (!ripe(level, pos) || !mayFarm(level)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        List<ItemStack> drops = new ArrayList<>();
        BlockState after;
        if (state.is(Blocks.SWEET_BERRY_BUSH)) {
            int age = state.getValue(SweetBerryBushBlock.AGE);
            drops.add(new ItemStack(Items.SWEET_BERRIES, 1 + getRandom().nextInt(2) + (age == 3 ? 1 : 0)));
            after = state.setValue(SweetBerryBushBlock.AGE, 1);
        } else if (state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON)) {
            drops.addAll(Block.getDrops(state, level, pos, null, this, ItemStack.EMPTY));
            after = Blocks.AIR.defaultBlockState();
        } else {
            drops.addAll(Block.getDrops(state, level, pos, null, this, ItemStack.EMPTY));
            ItemStack seed = state.getBlock().getCloneItemStack(level, pos, state);
            for (ItemStack drop : drops) {
                if (ItemStack.isSameItem(drop, seed)) {
                    drop.shrink(1);
                    break;
                }
            }
            after = state.getBlock() instanceof CropBlock crop ? crop.getStateForAge(0) : state.setValue(NetherWartBlock.AGE, 0);
        }
        level.setBlockAndUpdate(pos, after);
        level.playSound(null, pos, state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.5F, 1.2F);
        drops.stream().filter(stack -> !stack.isEmpty()).forEach(carried::add);
        updateCarry();
        return true;
    }

    /** Grows the crop or sapling at {@code pos} one stage, as a bee does; true if it grew. */
    public boolean tend(ServerLevel level, BlockPos pos) {
        if (!mayFarm(level)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        BlockState grown = null;
        if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
            grown = crop.getStateForAge(crop.getAge(state) + 1);
        } else if (state.getBlock() instanceof StemBlock && state.getValue(StemBlock.AGE) < StemBlock.MAX_AGE) {
            grown = state.setValue(StemBlock.AGE, state.getValue(StemBlock.AGE) + 1);
        } else if (state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) < 3) {
            grown = state.setValue(SweetBerryBushBlock.AGE, state.getValue(SweetBerryBushBlock.AGE) + 1);
        } else if (state.is(Blocks.NETHER_WART) && state.getValue(NetherWartBlock.AGE) < NetherWartBlock.MAX_AGE) {
            grown = state.setValue(NetherWartBlock.AGE, state.getValue(NetherWartBlock.AGE) + 1);
        } else if (state.getBlock() instanceof SaplingBlock sapling) {
            level.levelEvent(2011, pos, 15);
            sapling.advanceTree(level, pos, state, getRandom());
            return true;
        }
        if (grown == null) {
            return false;
        }
        level.levelEvent(2011, pos, 15);
        level.setBlockAndUpdate(pos, grown);
        return true;
    }

    /** Fights back when hurt, and brings the soldiers of its own species near it; a Guard Ant neither calls nor comes. */
    private class AlertSoldiersGoal extends HurtByTargetGoal {
        AlertSoldiersGoal() {
            super(WildAnt.this);
            setAlertOthers();
        }

        @Override
        protected void alertOthers() {
            if (!companion()) {
                super.alertOthers();
            }
        }

        @Override
        protected void alertOther(Mob other, LivingEntity attacker) {
            if (other instanceof WildAnt ant && ant.caste() == Caste.SOLDIER && !ant.companion() && ant.species().equals(species())
                    && ant.canAttack(attacker)) {
                super.alertOther(other, attacker);
            }
        }
    }

    /** Targets the nearest player its anthill is alarmed at and keeps after them while the alarm lasts. */
    private class AlarmTargetGoal extends Goal {
        private static final double RANGE = 40;
        private @Nullable Player intruder;

        AlarmTargetGoal() {
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!alarmed || caste() == Caste.QUEEN || !(level() instanceof ServerLevel server)
                    || server.getDifficulty() == Difficulty.PEACEFUL) {
                return false;
            }
            intruder = null;
            double best = RANGE * RANGE;
            for (UUID id : alarms.keySet()) {
                Player player = server.getPlayerByUUID(id);
                if (player != null && valid(player) && distanceToSqr(player) < best) {
                    best = distanceToSqr(player);
                    intruder = player;
                }
            }
            return intruder != null;
        }

        private boolean valid(Player player) {
            // Alarmed, a Royal Guard Ant still only fights by the Queen.
            return player.isAlive() && !player.isCreative() && !player.isSpectator() && alarmedAt(player) && (!royalGuard() || withinLeash(player));
        }

        @Override
        public boolean canContinueToUse() {
            return intruder != null && valid(intruder) && intruder.level() == level() && distanceToSqr(intruder) < RANGE * RANGE;
        }

        @Override
        public void start() {
            setTarget(intruder);
        }

        @Override
        public void stop() {
            if (getTarget() == intruder) {
                setTarget(null);
            }
            intruder = null;
        }
    }

    /** Goes back into its nest when its trip is over, it carries a harvest, or night or rain comes. */
    private class ReturnToNestGoal extends Goal {
        private int retry;
        private int waited;

        ReturnToNestGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return nest != null && returning;
        }

        @Override
        public void start() {
            retry = 0;
            waited = 0;
        }

        @Override
        public void tick() {
            if (nest == null || !(level() instanceof ServerLevel server)) {
                return;
            }
            waited++;
            // It crawls in from any side: right beside the nest is close enough. Stuck long enough, it finds its own way.
            Vec3 nestCenter = Vec3.atBottomCenterOf(nest);
            if (distanceToSqr(nestCenter) < 1.8 || waited > 1200) {
                enterNest(server);
                return;
            }
            if (--retry <= 0) {
                retry = 20;
                getNavigation().moveTo(nestCenter.x, nestCenter.y, nestCenter.z, 1.0);
            }
        }
    }

    /** Works the land around the nest: harvests a ripe crop and heads home, or tends a growing one. */
    private class WorkLandGoal extends Goal {
        private @Nullable BlockPos target;
        private boolean harvesting;
        private int cooldown;
        private int stay;
        private int retry;

        WorkLandGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (nest == null || returning || !(level() instanceof ServerLevel) || --cooldown > 0) {
                return false;
            }
            cooldown = 40 + getRandom().nextInt(40);
            target = findWork();
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && !returning && stay > 0;
        }

        @Override
        public void start() {
            stay = 300;
            retry = 0;
        }

        @Override
        public void stop() {
            target = null;
        }

        @Override
        public void tick() {
            if (target == null || !(level() instanceof ServerLevel server)) {
                return;
            }
            stay--;
            Vec3 spot = Vec3.atBottomCenterOf(target);
            // Beside the target is close enough: a path can end there, and an ant waiting to stand on it could wait for ever.
            if (distanceToSqr(spot) > 2.8) {
                // A new path only once the last one has ended (or failed), not every second on the way.
                if (--retry <= 0 && getNavigation().isDone()) {
                    retry = 20;
                    var path = getNavigation().createPath(target, 0);
                    if (path != null) {
                        getNavigation().moveTo(path, 0.9);
                    }
                }
                return;
            }
            getNavigation().stop();
            getLookControl().setLookAt(spot);
            if (harvesting) {
                if (harvest(server, target) && !carried.isEmpty()) {
                    returning = true;
                }
                target = null;
            } else if (!growable(server, target) || tended >= TENDS_PER_TRIP) {
                target = null;
            } else if (getRandom().nextDouble() < AntConfig.get(AntConfig.NEST_CROP_GROWTH)) {
                // Grown or not, it moves on: a plant it can't grow must not hold it here.
                if (tend(server, target)) {
                    tended++;
                }
                target = null;
            }
        }

        /** A spot from the nest's own look at its land (one search for all its ants), or null: nothing to do. */
        private @Nullable BlockPos findWork() {
            if (!(level() instanceof ServerLevel server) || !server.isLoaded(nest) || !(server.getBlockEntity(nest) instanceof HomeNestBlockEntity home)
                    || !mayFarm(server)) {
                return null;
            }
            boolean harvest = AntConfig.get(AntConfig.NEST_HARVEST) && carried.isEmpty();
            boolean grow = tended < TENDS_PER_TRIP && AntConfig.get(AntConfig.NEST_CROP_GROWTH) > 0;
            HomeNestBlockEntity.Land land = home.land(server);
            harvesting = harvest && !land.ripe().isEmpty();
            List<BlockPos> choices = harvesting ? land.ripe() : grow ? land.growing() : List.of();
            if (choices.isEmpty()) {
                return null;
            }
            // Of three picked at random, the closest: ants spread over a field but don't cross it for every crop.
            BlockPos best = null;
            for (int i = 0; i < 3; i++) {
                BlockPos pick = choices.get(getRandom().nextInt(choices.size()));
                if (best == null || pick.distSqr(blockPosition()) < best.distSqr(blockPosition())) {
                    best = pick;
                }
            }
            // Hers now: the nest's other ants pick something else.
            home.claim(best);
            return best;
        }
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.ANT_STEP.get(), 0.15F, 1.6F + getRandom().nextFloat() * 0.4F);
    }

    @Override
    protected @Nullable SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ANT_HURT.get();
    }

    @Override
    protected @Nullable SoundEvent getDeathSound() {
        return ModSounds.ANT_HURT.get();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            playSound(ModSounds.SOLDIER_BITE.get(), 0.5F, 1.4F);
        }
        return hit;
    }

    // --- Wings ---

    private final Wings wings = new Wings(this, this::flight);

    @Override
    public void setWinged(boolean winged) {
        wings.wear(winged);
    }

    /** Swaps to the move control and navigation of the air or the ground. */
    private void flight(boolean air) {
        getNavigation().stop();
        moveControl = air ? new WingedMoveControl(this) : new MoveControl(this);
        navigation = air ? flyingNavigation() : groundNavigation();
    }

    private PathNavigation flyingNavigation() {
        FlyingPathNavigation flight = new FlyingPathNavigation(this, level());
        flight.setCanFloat(true);
        return flight;
    }

    /** The newer loaders' waypoint check (see {@link AntGroundNavigation}). */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new AntGroundNavigation(this, level);
    }

    /** A new ground navigation swims at the top, as the first one does once FloatGoal has set it. */
    private PathNavigation groundNavigation() {
        PathNavigation ground = createNavigation(level());
        ground.setCanFloat(true);
        return ground;
    }

    @Override
    public boolean winged() {
        return wings.worn();
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float damageModifier, DamageSource damageSource) {
        return !wings.worn() && super.causeFallDamage(fallDistance, damageModifier, damageSource);
    }
}
