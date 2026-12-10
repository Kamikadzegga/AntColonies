package com.antcolonies.content.item;

import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.antcolonies.AntColonies;
import com.antcolonies.client.model.ChitinHelmetModel;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ForgeTier;
import net.minecraftforge.common.TierSortingRegistry;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Chitin gear in four tiers, and the bonuses of a full armor set (which go by its lowest tier). */
@Mod.EventBusSubscriber(modid = AntColonies.MODID)
public final class ChitinGear {
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** How long the set's Fire Resistance lasts; renewed every second while the set is worn. */
    public static final int FIRE_TICKS = 220;

    public enum Tier {
        /** Iron's defense (2, 6, 5, 2), more durable (iron is 15) and enchantable; mines what iron mines (iron: 250 uses, 6, +2). */
        CHITIN("", 17, new int[] {2, 6, 5, 2}, 15, SoundEvents.ARMOR_EQUIP_TURTLE, 0.5F, 0.0F,
                2, 300, 6.5F, 2.0F, 16, 0.2, false),
        /** A step past iron: more armor, some toughness, three times the uses; still no obsidian. */
        HARDENED("hardened_", 24, new int[] {2, 7, 5, 2}, 13, SoundEvents.ARMOR_EQUIP_TURTLE, 1.0F, 0.0F,
                2, 900, 7.0F, 2.5F, 14, 0.25, false),
        /** Diamond's defense (3, 8, 6, 3) with more toughness and a little knockback resistance; mines what diamond mines. */
        INFERNAL("infernal_", 35, new int[] {3, 8, 6, 3}, 13, SoundEvents.ARMOR_EQUIP_DIAMOND, 2.5F, 0.05F,
                3, 1800, 8.5F, 3.5F, 14, 0.3, true),
        /** Past netherite (37; 3, 8, 6, 3; toughness 3; 2031 uses, 9, +4): one more point of leggings, tougher, longer-lasting. */
        VOID("void_", 42, new int[] {3, 8, 7, 3}, 17, SoundEvents.ARMOR_EQUIP_NETHERITE, 3.5F, 0.15F,
                4, 2400, 9.5F, 4.5F, 17, 0.4, true);

        // Sorted among the vanilla tiers, so each mines exactly what the 26.x "incorrect for" tag allows.
        static {
            TierSortingRegistry.registerTier(CHITIN.tools, AntColonies.id("chitin"), List.of(Tiers.IRON), List.of(Tiers.DIAMOND));
            TierSortingRegistry.registerTier(HARDENED.tools, AntColonies.id("hardened_chitin"), List.of(CHITIN.tools), List.of(Tiers.DIAMOND));
            TierSortingRegistry.registerTier(INFERNAL.tools, AntColonies.id("infernal_chitin"), List.of(Tiers.DIAMOND), List.of(Tiers.NETHERITE));
            TierSortingRegistry.registerTier(VOID.tools, AntColonies.id("void_chitin"), List.of(Tiers.NETHERITE), List.of());
        }

        private final String prefix;
        public final TagKey<Item> repairs;
        public final ArmorMaterial armor;
        public final ForgeTier tools;
        /** The full set's mining speed bonus (a multiplier on the base speed). */
        public final double digBonus;
        /** Fireproof items (they don't burn in lava), and a full set gives Fire Resistance. */
        public final boolean fireproof;

        Tier(String prefix, int durability, int[] defense, int armorEnchant, SoundEvent sound, float toughness, float knockback,
                int level, int uses, float speed, float damage, int toolEnchant, double digBonus, boolean fireproof) {
            this.prefix = prefix;
            this.repairs = TagKey.create(Registries.ITEM, AntColonies.id("repairs_" + prefix + "chitin_gear"));
            this.armor = new Material(AntColonies.id(prefix + "chitin").toString(), durability, defense, armorEnchant, sound,
                    toughness, knockback, repairs);
            TagKey<Block> needs = TagKey.create(Registries.BLOCK, AntColonies.id("needs_" + prefix + "chitin_tool"));
            TagKey<Item> repairTag = repairs;
            this.tools = new ForgeTier(level, uses, speed, damage, toolEnchant, needs, () -> Ingredient.of(repairTag));
            this.digBonus = digBonus;
            this.fireproof = fireproof;
        }

        public String id(String piece) {
            return prefix + "chitin_" + piece;
        }
    }

    /** A tier's armor values; the name is the armor texture's ("antcolonies:chitin" reads textures/models/armor/chitin_layer_1). */
    private record Material(String name, int durability, int[] defense, int enchant, SoundEvent sound, float toughness,
                            float knockback, TagKey<Item> repairs) implements ArmorMaterial {
        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return durability * switch (type) {
                case HELMET -> 11;
                case CHESTPLATE -> 16;
                case LEGGINGS -> 15;
                case BOOTS -> 13;
            };
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return switch (type) {
                case HELMET -> defense[0];
                case CHESTPLATE -> defense[1];
                case LEGGINGS -> defense[2];
                case BOOTS -> defense[3];
            };
        }

        @Override
        public int getEnchantmentValue() {
            return enchant;
        }

        @Override
        public SoundEvent getEquipSound() {
            return sound;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(repairs);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public float getToughness() {
            return toughness;
        }

        @Override
        public float getKnockbackResistance() {
            return knockback;
        }
    }

    // The first tier's materials, by their old names.
    public static final TagKey<Item> REPAIRS = Tier.CHITIN.repairs;
    public static final ArmorMaterial ARMOR = Tier.CHITIN.armor;
    public static final ForgeTier TOOLS = Tier.CHITIN.tools;
    public static final double SET_DIG_BONUS = Tier.CHITIN.digBonus;

    private ChitinGear() {}

    public static boolean fullSet(LivingEntity entity) {
        return setTier(entity) != null;
    }

    /** The lowest tier of a full chitin armor set the entity wears, or null without one. */
    public static @Nullable Tier setTier(LivingEntity entity) {
        Tier lowest = null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (!(entity.getItemBySlot(slot).getItem() instanceof Piece piece && piece.isArmor())) {
                return null;
            }
            if (lowest == null || piece.tier().ordinal() < lowest.ordinal()) {
                lowest = piece.tier();
            }
        }
        return lowest;
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase == TickEvent.Phase.END && !player.level().isClientSide() && player.tickCount % 20 == 0) {
            updateSetBonus(player);
        }
    }

    /** The full set's mining speed bonus (1.20.1 has no block break speed attribute: the break speed event instead). */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Tier tier = setTier(event.getEntity());
        if (tier != null) {
            event.setNewSpeed((float) (event.getNewSpeed() * (1 + tier.digBonus)));
        }
    }

    public static void updateSetBonus(Player player) {
        Tier tier = setTier(player);
        if (tier != null && tier.fireproof) {
            MobEffectInstance fire = player.getEffect(MobEffects.FIRE_RESISTANCE);
            // Renewed before any Fire Resistance runs low, a drunk potion's too: no gap between the potion's end and the next check.
            if (fire == null || !fire.isInfiniteDuration() && fire.getDuration() < FIRE_TICKS - 20) {
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, FIRE_TICKS, 0, true, false, true));
            }
        }
    }

    /** A piece of chitin armor or a chitin tool, of a tier (1.20.1 needs the vanilla armor and tool classes, so one per kind). */
    public interface Piece {
        Tier tier();

        boolean isArmor();
    }

    /** Armor pieces explain the set bonus. */
    public static class Armor extends ArmorItem implements Piece {
        private final Tier tier;

        public Armor(Tier tier, ArmorItem.Type type, Properties properties) {
            super(tier.armor, type, properties);
            this.tier = tier;
        }

        @Override
        public Tier tier() {
            return tier;
        }

        /** Worn, it shows the antennae, jaws, spines or wings. */
        @Override
        public void initializeClient(Consumer<IClientItemExtensions> consumer) {
            consumer.accept(ChitinHelmetModel.extensionsFor(this));
        }

        @Override
        public boolean isArmor() {
            return true;
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
            Consumer<Component> tooltip = lines::add;
            tooltip.accept(Component.translatable("tooltip.antcolonies.chitin_set").withStyle(ChatFormatting.GOLD));
            tooltip.accept(Component.translatable("tooltip.antcolonies.chitin_set.ants").withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("tooltip.antcolonies.chitin_set.dig",
                    Math.round(tier.digBonus * 100)).withStyle(ChatFormatting.GRAY));
            if (tier.fireproof) {
                tooltip.accept(Component.translatable("tooltip.antcolonies.chitin_set.fire").withStyle(ChatFormatting.GRAY));
            }
            if (tier != Tier.CHITIN) {
                tooltip.accept(Component.translatable("tooltip.antcolonies.chitin_set.mixed").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    public static class Sword extends SwordItem implements Piece {
        private final Tier tier;

        public Sword(Tier tier, int damage, float speed, Properties properties) {
            super(tier.tools, damage, speed, properties);
            this.tier = tier;
        }

        @Override
        public Tier tier() {
            return tier;
        }

        @Override
        public boolean isArmor() {
            return false;
        }
    }

    public static class Pickaxe extends PickaxeItem implements Piece {
        private final Tier tier;

        public Pickaxe(Tier tier, int damage, float speed, Properties properties) {
            super(tier.tools, damage, speed, properties);
            this.tier = tier;
        }

        @Override
        public Tier tier() {
            return tier;
        }

        @Override
        public boolean isArmor() {
            return false;
        }
    }

    public static class Axe extends AxeItem implements Piece {
        private final Tier tier;

        public Axe(Tier tier, float damage, float speed, Properties properties) {
            super(tier.tools, damage, speed, properties);
            this.tier = tier;
        }

        @Override
        public Tier tier() {
            return tier;
        }

        @Override
        public boolean isArmor() {
            return false;
        }
    }

    public static class Shovel extends ShovelItem implements Piece {
        private final Tier tier;

        public Shovel(Tier tier, float damage, float speed, Properties properties) {
            super(tier.tools, damage, speed, properties);
            this.tier = tier;
        }

        @Override
        public Tier tier() {
            return tier;
        }

        @Override
        public boolean isArmor() {
            return false;
        }
    }

    /** HoeItem takes a whole-number damage: the exact one is set here, as the 26.x hoes have fractions. */
    public static class Hoe extends HoeItem implements Piece {
        private final Tier tier;
        private final Multimap<Attribute, AttributeModifier> modifiers;

        public Hoe(Tier tier, float damage, float speed, Properties properties) {
            super(tier.tools, (int) damage, speed, properties);
            this.tier = tier;
            this.modifiers = ImmutableMultimap.of(
                    Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Tool modifier", damage + tier.tools.getAttackDamageBonus(),
                            AttributeModifier.Operation.ADDITION),
                    Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Tool modifier", speed, AttributeModifier.Operation.ADDITION));
        }

        @Override
        public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            return slot == EquipmentSlot.MAINHAND ? modifiers : super.getDefaultAttributeModifiers(slot);
        }

        @Override
        public Tier tier() {
            return tier;
        }

        @Override
        public boolean isArmor() {
            return false;
        }
    }
}
