package com.antcolonies.content.entity;

import java.util.UUID;

import com.antcolonies.companion.CompanionCommand;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;
import com.antcolonies.content.item.GuardData;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.core.registry.ModSounds;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A Guard Ant from before the companions (recruits are now ants of their own kind); it lives on as one of them. */
public class GuardAnt extends TamableAnimal implements AntLike {
    private static final EntityDataAccessor<String> DATA_SPECIES = SynchedEntityData.defineId(GuardAnt.class, EntityDataSerializers.STRING);
    /** A Guard's growth over its own body (1.20.1 has no SCALE attribute): its hitbox grows with it. */
    private static final EntityDataAccessor<Float> DATA_GROWTH = SynchedEntityData.defineId(GuardAnt.class, EntityDataSerializers.FLOAT);
    private static final float EYE_HEIGHT = 0.15F;
    /** How much bigger than a wild soldier it is. */
    public static final float SIZE = 1.5F;

    private int strength = 1;

    public GuardAnt(EntityType<? extends GuardAnt> type, Level level) {
        super(type, level);
        refreshDimensions();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, maxHealth(1))
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, damage(1))
                .add(Attributes.ARMOR, 0)
                .add(Attributes.FOLLOW_RANGE, 16.0)
                .add(Attributes.FLYING_SPEED, 0.5);
    }

    public static double maxHealth(int strength) {
        return 20 + 4 * strength;
    }

    public static double damage(int strength) {
        return 3 + 0.6 * strength;
    }

    public static double armor(int tier) {
        return Math.min(5, Math.max(1, tier)) * 2;
    }

    /** The newer game's melee reach (see {@link BoxMeleeAttackGoal}). */
    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return BoxMeleeAttackGoal.reaches(this, target);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new BoxMeleeAttackGoal(this, 1.25, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                // One in the air stays up: a stroll would take it to the ground.
                return !wings.airborne() && super.canUse();
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_SPECIES, ModRegistries.COMMON.toString());
        entityData.define(DATA_GROWTH, 1.0F);
    }

    // --- Body size: what the SCALE attribute does on newer versions ---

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
        return super.getDimensions(pose).scale(SIZE * growth());
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return EYE_HEIGHT * dimensions.height / getType().getHeight();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_GROWTH.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public ResourceLocation species() {
        ResourceLocation id = ResourceLocation.tryParse(entityData.get(DATA_SPECIES));
        return id == null ? ModRegistries.COMMON : id;
    }

    @Override
    public Caste caste() {
        return Caste.SOLDIER;
    }

    @Override
    public float renderScale() {
        return SIZE;
    }

    @Override
    public boolean sitting() {
        CompanionData data = Companions.get(this);
        return data == null ? isInSittingPose() : data.command() == CompanionCommand.STAY && !walkAnimation.isMoving();
    }

    public int strength() {
        return strength;
    }

    public void setup(GuardData data) {
        entityData.set(DATA_SPECIES, data.species().toString());
        strength = Mth.clamp(data.strength(), 1, 10);
        applyStats();
        setHealth(data.health() > 0 ? Math.min(data.health(), getMaxHealth()) : getMaxHealth());
    }

    private void applyStats() {
        AntSpecies species = ModRegistries.species(level().registryAccess(), species());
        set(Attributes.MAX_HEALTH, maxHealth(strength));
        set(Attributes.ATTACK_DAMAGE, damage(strength));
        set(Attributes.ARMOR, armor(species == null ? 1 : species.tier()));
    }

    private void set(Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    /** An owned Guard Ant from before the companions becomes one, with all it had: owner, strength, orders, name and health. */
    public void becomeCompanion() {
        if (Companions.isCompanion(this) || getOwnerUUID() == null) {
            return;
        }
        // An owner who is away is named from the server's list of known players; else the name comes when they are next there.
        UUID owner = getOwnerUUID();
        MinecraftServer server = level().getServer();
        String name = getOwner() instanceof Player player ? player.getGameProfile().getName()
                : server == null || server.getProfileCache() == null ? "" : server.getProfileCache().get(owner).map(GameProfile::getName).orElse("");
        float health = getHealth();
        CompanionData data = Companions.create(this, strength, getRandom()).withId(getUUID())
                .withOwner(new CompanionData.Owner(owner, name))
                .withCommand(isOrderedToSit() ? CompanionCommand.STAY : CompanionCommand.FOLLOW, blockPosition());
        Companions.set(this, data);
        setHealth(health);
        setOrderedToSit(false);
        setInSittingPose(false);
        setPersistenceRequired();
    }

    @Override
    public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
        if (target instanceof Creeper || target instanceof Ghast || target == owner) {
            return false;
        }
        if (target instanceof TamableAnimal pet && pet.isOwnedBy(owner)) {
            return false;
        }
        return !(target instanceof Player player && owner instanceof Player ownerPlayer && !ownerPlayer.canHarmPlayer(player));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide()) {
            wings.tick();
            Companions.rest(this);
        }
    }

    @Override
    protected Component getTypeName() {
        CompanionData data = Companions.get(this);
        return data == null ? super.getTypeName() : Companions.guardName(data);
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    public boolean canFallInLove() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ValueOutput output = ValueOutput.of(tag, level().registryAccess());
        output.putString("species", species().toString());
        output.putInt("strength", strength);
        if (growth() != 1) {
            output.putFloat("growth", growth());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ValueInput input = ValueInput.of(tag, level().registryAccess());
        setGrowth(input.getFloatOr("growth", 1.0F));
        ResourceLocation species = ResourceLocation.tryParse(input.getStringOr("species", ModRegistries.COMMON.toString()));
        entityData.set(DATA_SPECIES, (species == null ? ModRegistries.COMMON : species).toString());
        strength = Mth.clamp(input.getIntOr("strength", 1), 1, 10);
        float health = getHealth();
        applyStats();
        setHealth(Math.min(health, getMaxHealth()));
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.ANT_STEP.get(), 0.2F, 1.2F + getRandom().nextFloat() * 0.3F);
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
            playSound(ModSounds.SOLDIER_BITE.get(), 0.6F, 1.1F);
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
