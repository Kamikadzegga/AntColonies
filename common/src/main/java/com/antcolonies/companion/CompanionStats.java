package com.antcolonies.companion;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import com.antcolonies.AntColonies;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.companion.item.CompanionArmorItem;
import com.antcolonies.content.entity.AntLike;
import com.antcolonies.content.entity.GuardAnt;
import com.antcolonies.content.entity.WildAnt;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModRegistries;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.ForgeMod;
import org.jspecify.annotations.Nullable;

/** A companion's numbers: modifiers with fixed ids over the species' own attributes: applying them again changes nothing. */
public final class CompanionStats {
    private static final ResourceLocation GUARD_FORM = AntColonies.id("guard_form");
    private static final ResourceLocation LEVEL = AntColonies.id("companion_level");
    private static final ResourceLocation PLATES = AntColonies.id("companion_armor");
    private static final ResourceLocation FORM = AntColonies.id("companion_form");
    private static final ResourceLocation EQUIPMENT = AntColonies.id("companion_equipment");

    // --- The Guard Form: what any ant gains when it is recruited ---
    private static final double GUARD_HEALTH = 12;
    private static final double GUARD_HEALTH_PER_STRENGTH = 4;
    private static final double GUARD_DAMAGE = 0.5;
    private static final double GUARD_DAMAGE_PER_STRENGTH = 0.6;
    private static final double GUARD_ARMOR_PER_TIER = 2;
    private static final int MAX_ARMOR_TIER = 5;
    /** How much of a species' own fighting skill (its hunters' strength in a colony) shows in a Guard's bite. */
    private static final double SPECIES_SKILL_WEIGHT = 0.5;
    /** A recruited worker grows a little more than a soldier does: both end up a good size to see and to click. */
    private static final float WORKER_GROWTH = 1.15F;
    /** A wild soldier's own body size (WildAnt's caste scale), which an old Guard Ant's attributes lack. */
    private static final double SOLDIER_BODY = 1.3;

    /** The most one explosion takes, as a share of full health: a creeper at its feet does not kill a Guard Ant that was whole. */
    private static final float MOST_OF_ONE_BLAST = 0.6F;

    /** The Jumping Ant's leap: added to a mob's jump strength, with the fall it then takes unhurt. */
    private static final double JUMP_STRENGTH = 0.2;
    private static final double JUMP_SAFE_FALL = 6;
    private static final double JUMP_STEP = 0.5;

    /** Puts every modifier in place; health that is gained by it is filled. */
    public static void apply(Mob mob, CompanionData data) {
        float before = mob.getMaxHealth();
        // A Guard Ant from before the companions has the Guard Form in its own attributes, all but its species' skill.
        boolean old = mob instanceof GuardAnt;
        AntSpecies species = ModRegistries.species(mob.level().registryAccess(), data.species());
        double bite = GUARD_DAMAGE + GUARD_DAMAGE_PER_STRENGTH * data.strength();
        set(mob, Attributes.MAX_HEALTH, GUARD_FORM, old ? 0 : GUARD_HEALTH + GUARD_HEALTH_PER_STRENGTH * data.strength());
        set(mob, Attributes.ATTACK_DAMAGE, GUARD_FORM, old ? bite * (skill(species) - 1) : bite * skill(species));
        set(mob, Attributes.ARMOR, GUARD_FORM, old ? 0 : GUARD_ARMOR_PER_TIER * tier(species));
        // Its body grows with the ant that is drawn: what is seen is what is hit.
        if (mob instanceof AntLike ant && ant.setGrowth((float) growth(mob, species))) {
            mob.refreshDimensions();
        }
        int levels = Math.max(0, data.level() - 1);
        set(mob, Attributes.MAX_HEALTH, LEVEL, levels * AntConfig.get(AntConfig.COMPANION_HEALTH));
        set(mob, Attributes.ATTACK_DAMAGE, LEVEL, levels * AntConfig.get(AntConfig.COMPANION_DAMAGE));
        set(mob, Attributes.ARMOR, LEVEL, levels * AntConfig.get(AntConfig.COMPANION_ARMOR));
        CompanionArmorItem plates = data.gear().armor().getItem() instanceof CompanionArmorItem item ? item : null;
        set(mob, Attributes.ARMOR, PLATES, plates == null ? 0 : plates.defense());
        set(mob, Attributes.ARMOR_TOUGHNESS, PLATES, plates == null ? 0 : plates.toughness());
        boolean jumping = data.hasForm(CompanionForms.JUMPING);
        // 1.20.1 has no mob attribute for jump strength or safe fall: CompanionEvents adds jumpBoost and safeFall.
        set(mob, ForgeMod.STEP_HEIGHT_ADDITION.get(), FORM, jumping ? JUMP_STEP : 0);
        set(mob, Attributes.ATTACK_DAMAGE, EQUIPMENT, data.has(Equipment.JAWS) ? AntConfig.get(AntConfig.JAWS_DAMAGE) : 0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        if (mob instanceof AntLike ant) {
            ant.setWinged(data.has(Equipment.WINGS));
        }
        float gained = mob.getMaxHealth() - before;
        if (gained > 0) {
            mob.heal(gained);
        } else if (mob.getHealth() > mob.getMaxHealth()) {
            mob.setHealth(mob.getMaxHealth());
        }
    }

    /** Takes every Guard number off a mob that is no companion any more. */
    public static void clear(Mob mob) {
        for (ResourceLocation id : List.of(GUARD_FORM, LEVEL, PLATES, FORM, EQUIPMENT)) {
            for (Attribute attribute : List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS,
                    ForgeMod.STEP_HEIGHT_ADDITION.get())) {
                set(mob, attribute, id, 0);
            }
        }
        if (mob instanceof AntLike ant) {
            ant.setGrowth(1);
        }
        mob.refreshDimensions();
        if (mob instanceof AntLike ant) {
            ant.setWinged(false);
        }
        if (mob.getHealth() > mob.getMaxHealth()) {
            mob.setHealth(mob.getMaxHealth());
        }
    }

    /** Permanent, so a saved companion's health is not cut to its species' own when it loads. */
    private static void set(Mob mob, Attribute attribute, ResourceLocation id, double amount) {
        set(mob, attribute, id, amount, AttributeModifier.Operation.ADDITION);
    }

    /** Puts one of its numbers in place, and says whether that changed anything. */
    private static boolean set(Mob mob, Attribute attribute, ResourceLocation id, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance == null) {
            return false;
        }
        UUID uuid = uuid(id);
        AttributeModifier current = instance.getModifier(uuid);
        if (amount == 0) {
            return current != null && instance.removePermanentModifier(uuid);
        }
        if (current != null && current.getAmount() == amount) {
            return false;
        }
        instance.removeModifier(uuid);
        instance.addPermanentModifier(new AttributeModifier(uuid, id.toString(), amount, operation));
        return true;
    }

    /** 1.20.1 modifiers are known by UUID: a fixed one made from the id. */
    private static UUID uuid(ResourceLocation id) {
        return UUID.nameUUIDFromBytes(id.toString().getBytes(StandardCharsets.UTF_8));
    }

    // --- The Jumping Ant's leap (attributes on newer versions) ---

    private static boolean jumping(LivingEntity mob) {
        CompanionData data = Companions.get(mob);
        return data != null && data.hasForm(CompanionForms.JUMPING);
    }

    /** What a jump adds to a mob's upward speed. */
    public static double jumpBoost(LivingEntity mob) {
        return jumping(mob) ? JUMP_STRENGTH : 0;
    }

    /** How many more blocks it falls unhurt. */
    public static double safeFall(LivingEntity mob) {
        return jumping(mob) ? JUMP_SAFE_FALL : 0;
    }

    private static int tier(@Nullable AntSpecies species) {
        return Mth.clamp(species == null ? 1 : species.tier(), 1, MAX_ARMOR_TIER);
    }

    /** A species that hunts well in a colony bites harder as a Guard, one that fights poorly a little softer. */
    private static double skill(@Nullable AntSpecies species) {
        return species == null ? 1 : Math.max(0.5, 1 + (species.combat().strength() - 1) * SPECIES_SKILL_WEIGHT);
    }

    /** How much a Guard's body grows over its own attributes: its caste's growth and its species' drawn size. */
    private static double growth(Mob mob, @Nullable AntSpecies species) {
        double look = species == null ? 1 : species.look().size();
        if (mob instanceof WildAnt ant) {
            return size(ant.caste()) * look;
        }
        // An old Guard Ant is drawn as a Guard soldier: its body lacks the soldier's own size and the species' size.
        return mob instanceof GuardAnt ? SOLDIER_BODY * look : 1;
    }

    /** How much bigger than a wild ant of its caste a Guard is. */
    public static float size(Caste caste) {
        return caste == Caste.WORKER ? GuardAnt.SIZE * WORKER_GROWTH : GuardAnt.SIZE;
    }

    /** What an explosion's damage comes to on a Guard Ant: a share of it, and never more than a healthy one outlives. */
    public static float blast(LivingEntity mob, float damage) {
        float share = (float) (damage * AntConfig.get(AntConfig.COMPANION_BLAST));
        return Math.min(share, mob.getMaxHealth() * MOST_OF_ONE_BLAST);
    }

    // --- Equipment ---

    /** Ticks between two beams of an Ant Laser. */
    public static int laserTicks() {
        return Math.max(5, (int) Math.round(AntConfig.get(AntConfig.LASER_SECONDS) * 20));
    }

    /** Seconds between two beams, as a tooltip gives them. */
    public static String laserSeconds() {
        double seconds = AntConfig.get(AntConfig.LASER_SECONDS);
        return seconds == Math.rint(seconds) ? String.valueOf((int) seconds) : String.format(Locale.ROOT, "%.1f", seconds);
    }

    public static float laserDamage(Mob mob) {
        return (float) (damage(mob) * AntConfig.get(AntConfig.LASER_DAMAGE));
    }

    /** What Diamond Jaws add to a bite, in percent. */
    public static int jawsPercent() {
        return (int) Math.round(AntConfig.get(AntConfig.JAWS_DAMAGE) * 100);
    }

    public static double damage(Mob mob) {
        return mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    public static double armor(Mob mob) {
        return mob.getAttribute(Attributes.ARMOR) == null ? 0 : mob.getAttributeValue(Attributes.ARMOR);
    }

    private CompanionStats() {}
}
