package com.antcolonies.core.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.antcolonies.AntColonies;
import com.antcolonies.companion.item.CompanionArmorItem;
import com.antcolonies.companion.Equipment;
import com.antcolonies.companion.item.CompanionEquipmentItem;
import com.antcolonies.companion.item.CompanionHatItem;
import com.antcolonies.companion.item.RallyPheromoneItem;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.content.item.AntTestTubeItem;
import com.antcolonies.content.item.BroodClusterItem;
import com.antcolonies.content.item.ChitinGear;
import com.antcolonies.content.item.ChitinShieldItem;
import com.antcolonies.content.item.GuardAntItem;
import com.antcolonies.content.item.ColonyScannerItem;
import com.antcolonies.content.item.DescribedItem;

import com.antcolonies.content.item.IdentificationBookItem;
import com.antcolonies.content.item.SpeciesItem;
import com.antcolonies.content.item.SpeciesUpgradeItem;
import com.antcolonies.content.item.TweezersItem;
import com.antcolonies.content.item.UpgradeItem;
import com.antcolonies.colony.upgrade.UpgradeType;

import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.ForgeSpawnEggItem;
import com.antcolonies.port.DeferredBlock;
import com.antcolonies.port.DeferredItem;
import com.antcolonies.port.DeferredRegister;
import org.jspecify.annotations.Nullable;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AntColonies.MODID);

    // --- Catching and carrying ants ---
    public static final DeferredItem<TweezersItem> TWEEZERS = ITEMS.registerItem("tweezers", TweezersItem::new, p -> p.durability(256));
    public static final DeferredItem<DescribedItem> TEST_TUBE = ITEMS.registerItem("test_tube", DescribedItem::new);
    public static final DeferredItem<AntTestTubeItem> ANT_TEST_TUBE = ITEMS.registerItem("ant_test_tube",
            p -> new AntTestTubeItem(AntTestTubeItem.Contents.ANTS, p), p -> p.stacksTo(1));
    public static final DeferredItem<AntTestTubeItem> QUEEN_TEST_TUBE = ITEMS.registerItem("queen_test_tube",
            p -> new AntTestTubeItem(AntTestTubeItem.Contents.QUEEN, p), p -> p.stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<AntTestTubeItem> GENETIC_SAMPLE = ITEMS.registerItem("genetic_sample",
            p -> new AntTestTubeItem(AntTestTubeItem.Contents.SAMPLE, p), p -> p.stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<SpeciesItem> ANT_EGG = ITEMS.registerItem("ant_egg", SpeciesItem::new, p -> p.stacksTo(16));
    public static final DeferredItem<SpeciesItem> ANT_LARVA = ITEMS.registerItem("ant_larva", SpeciesItem::new, p -> p.stacksTo(16));

    // --- Food ---
    public static final DeferredItem<DescribedItem> ANT_FOOD = ITEMS.registerItem("ant_food", DescribedItem::new);
    public static final DeferredItem<DescribedItem> MINERAL_ANT_FOOD = ITEMS.registerItem("mineral_ant_food", DescribedItem::new);
    public static final DeferredItem<DescribedItem> CRYSTAL_ANT_FOOD = ITEMS.registerItem("crystal_ant_food", DescribedItem::new,
            p -> p.rarity(Rarity.UNCOMMON));
    public static final DeferredItem<DescribedItem> NETHER_ANT_FOOD = ITEMS.registerItem("nether_ant_food", DescribedItem::new,
            p -> p.rarity(Rarity.RARE));

    // --- Breeding, evolution and genetics materials ---
    public static final DeferredItem<DescribedItem> ROYAL_JELLY = ITEMS.registerItem("royal_jelly", DescribedItem::new);
    public static final DeferredItem<DescribedItem> NUPTIAL_PHEROMONE = ITEMS.registerItem("nuptial_pheromone", DescribedItem::new);
    public static final DeferredItem<DescribedItem> EVOLUTION_CATALYST = ITEMS.registerItem("evolution_catalyst", DescribedItem::new,
            p -> p.rarity(Rarity.UNCOMMON));
    public static final DeferredItem<DescribedItem> REROLL_SERUM = ITEMS.registerItem("reroll_serum", DescribedItem::new,
            p -> p.rarity(Rarity.RARE));
    public static final DeferredItem<DescribedItem> CHITIN_PLATE = ITEMS.registerItem("chitin_plate", DescribedItem::new);
    // The Chitin ladder: hardened (Blast Furnace), infernal (the Nether), void (the End).
    public static final DeferredItem<DescribedItem> HARDENED_CHITIN = ITEMS.registerItem("hardened_chitin", DescribedItem::new);
    public static final DeferredItem<DescribedItem> INFERNAL_CHITIN = ITEMS.registerItem("infernal_chitin", DescribedItem::new,
            p -> p.fireResistant());
    public static final DeferredItem<DescribedItem> VOID_CHITIN = ITEMS.registerItem("void_chitin", DescribedItem::new,
            p -> p.rarity(Rarity.UNCOMMON));
    public static final DeferredItem<DescribedItem> UPGRADE_BASE = ITEMS.registerItem("upgrade_base", DescribedItem::new);
    /** Trail pheromones, found only by a colony living in that dimension: the Nether and End Foraging Sites are made from them. */
    public static final DeferredItem<DescribedItem> NETHER_TRAIL_PHEROMONE = ITEMS.registerItem("nether_trail_pheromone", DescribedItem::new,
            p -> p.fireResistant().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<DescribedItem> END_TRAIL_PHEROMONE = ITEMS.registerItem("end_trail_pheromone", DescribedItem::new,
            p -> p.rarity(Rarity.UNCOMMON));
    /** Tree resin that Wood Ants gather: the Resin building blocks are made from it. */
    public static final DeferredItem<DescribedItem> ANT_RESIN = ITEMS.registerItem("ant_resin", DescribedItem::new);
    /** Only the creative tab's icon: the ant's head from the mod's logo. Not in the tab, no recipe. */
    public static final DeferredItem<Item> ANT_HEAD = ITEMS.registerSimpleItem("ant_head");
    public static final DeferredItem<DescribedItem> GENETIC_CIRCUIT = ITEMS.registerItem("genetic_circuit", DescribedItem::new);
    public static final DeferredItem<DescribedItem> CRYSTAL_CORE = ITEMS.registerItem("crystal_core", DescribedItem::new,
            p -> p.rarity(Rarity.UNCOMMON));
    /** What Diamond and Emerald Ants mostly find: nine make a gem, so gem output stays slow and steady. */
    public static final DeferredItem<DescribedItem> DIAMOND_FRAGMENT = ITEMS.registerItem("diamond_fragment", DescribedItem::new);
    public static final DeferredItem<DescribedItem> EMERALD_FRAGMENT = ITEMS.registerItem("emerald_fragment", DescribedItem::new);

    // --- Tools ---
    public static final DeferredItem<IdentificationBookItem> ANT_IDENTIFICATION_BOOK = ITEMS.registerItem("ant_identification_book",
            IdentificationBookItem::new, p -> p.stacksTo(1));
    public static final DeferredItem<ColonyScannerItem> COLONY_SCANNER = ITEMS.registerItem("colony_scanner", ColonyScannerItem::new,
            p -> p.stacksTo(1));


    // --- Upgrades ---
    public static final DeferredItem<SpeciesUpgradeItem> SPECIES_UPGRADE = ITEMS.registerItem("species_upgrade", SpeciesUpgradeItem::new,
            p -> p.stacksTo(1));
    public static final Map<UpgradeType, List<DeferredItem<UpgradeItem>>> UPGRADES = new EnumMap<>(UpgradeType.class);

    static {
        for (UpgradeType type : UpgradeType.values()) {
            List<DeferredItem<UpgradeItem>> tiers = new ArrayList<>();
            for (int tier = 1; tier <= UpgradeType.MAX_TIER; tier++) {
                int t = tier;
                tiers.add(ITEMS.registerItem(type.itemName(tier), p -> new UpgradeItem(type, t, p),
                        p -> p.stacksTo(16).rarity(t == 3 ? Rarity.RARE : t == 2 ? Rarity.UNCOMMON : Rarity.COMMON)));
            }
            UPGRADES.put(type, List.copyOf(tiers));
        }
    }

    public static Item upgrade(UpgradeType type, int tier) {
        return UPGRADES.get(type).get(tier - 1).get();
    }

    // --- Block items ---
    public static final DeferredItem<BlockItem> TERRARIUM = ITEMS.registerItem("terrarium",
            p -> new BlockItem(ModBlocks.TERRARIUM.get(), p) {
                @Override
                public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
                    Consumer<Component> tooltip = lines::add;
                    tooltip.accept(Component.translatable("tooltip.antcolonies.terrarium").withStyle(ChatFormatting.GRAY));
                    GlassDye.tooltip(stack, tooltip);
                    FrameWood.tooltip(stack, tooltip);
                }
            });

    static {
        ModBlocks.STRUCTURES.values().forEach(ModItems::described);
        ModBlocks.DECOR.values().forEach(ModItems::described);
    }

    public static final DeferredItem<BlockItem> UPGRADE_STATION = described(ModBlocks.UPGRADE_STATION);
    public static final DeferredItem<BlockItem> GENETIC_LAB = described(ModBlocks.GENETIC_LAB);
    public static final DeferredItem<BlockItem> GENERATOR = described(ModBlocks.GENERATOR);
    public static final DeferredItem<BlockItem> CENTRIFUGE = described(ModBlocks.CENTRIFUGE);

    static {
        ModBlocks.NESTS.values().forEach(ModItems::described);
    }

    /** Its own texture, so the egg colours Forge asks for are never drawn. */
    public static final DeferredItem<ForgeSpawnEggItem> WILD_ANT_SPAWN_EGG = ITEMS.registerItem("wild_ant_spawn_egg",
            p -> new ForgeSpawnEggItem(ModEntities.WILD_ANT, 0xFFFFFF, 0xFFFFFF, p));

    // --- Guard Ants ---
    public static final DeferredItem<RallyPheromoneItem> RALLY_PHEROMONE = ITEMS.registerItem("rally_pheromone", RallyPheromoneItem::new);
    public static final DeferredItem<GuardAntItem> GUARD_ANT = ITEMS.registerItem("guard_ant", GuardAntItem::new,
            p -> p.stacksTo(1).rarity(Rarity.UNCOMMON).fireResistant());
    /** What a Guard Ant wears: plates by tier, hats by name, and one piece of equipment. */
    public static final Map<ChitinGear.Tier, DeferredItem<CompanionArmorItem>> COMPANION_ARMOR = companionArmor();
    public static final Map<String, DeferredItem<CompanionHatItem>> HATS = hats();
    public static final DeferredItem<CompanionEquipmentItem> ANT_CART = equipment("ant_cart", Equipment.CART, Rarity.COMMON);
    public static final DeferredItem<CompanionEquipmentItem> ANT_WINGS = equipment("ant_wings", Equipment.WINGS, Rarity.RARE);
    public static final DeferredItem<CompanionEquipmentItem> ANT_LASER = equipment("ant_laser", Equipment.LASER, Rarity.RARE);
    public static final DeferredItem<CompanionEquipmentItem> DIAMOND_JAWS = equipment("diamond_jaws", Equipment.JAWS, Rarity.RARE);

    private static DeferredItem<CompanionEquipmentItem> equipment(String name, Equipment kind, Rarity rarity) {
        return ITEMS.registerItem(name, p -> new CompanionEquipmentItem(kind, p), p -> p.stacksTo(1).rarity(rarity));
    }

    private static Map<ChitinGear.Tier, DeferredItem<CompanionArmorItem>> companionArmor() {
        Map<ChitinGear.Tier, DeferredItem<CompanionArmorItem>> plates = new EnumMap<>(ChitinGear.Tier.class);
        for (ChitinGear.Tier tier : ChitinGear.Tier.values()) {
            plates.put(tier, ITEMS.registerItem(tier.id("ant_plates"), p -> new CompanionArmorItem(tier, p),
                    p -> tier.fireproof ? p.stacksTo(1).fireResistant() : p.stacksTo(1)));
        }
        return Collections.unmodifiableMap(plates);
    }

    private static Map<String, DeferredItem<CompanionHatItem>> hats() {
        Map<String, DeferredItem<CompanionHatItem>> hats = new LinkedHashMap<>();
        for (String name : List.of("pirate", "explorer", "miner", "crown", "chef", "flower", "backpack", "party", "wizard", "cowboy", "top_hat",
                "viking", "winter", "propeller", "straw", "detective", "jester", "halo")) {
            String id = name.equals("backpack") ? "ant_backpack" : "ant_hat_" + name;
            hats.put(name, ITEMS.registerItem(id, p -> new CompanionHatItem(AntColonies.id(name), p), p -> p.stacksTo(1)));
        }
        return Collections.unmodifiableMap(hats);
    }

    // --- Chitin gear ---
    public static final DeferredItem<ChitinGear.Armor> CHITIN_HELMET = armor("chitin_helmet", ArmorItem.Type.HELMET);
    public static final DeferredItem<ChitinGear.Armor> CHITIN_CHESTPLATE = armor("chitin_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<ChitinGear.Armor> CHITIN_LEGGINGS = armor("chitin_leggings", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<ChitinGear.Armor> CHITIN_BOOTS = armor("chitin_boots", ArmorItem.Type.BOOTS);
    public static final DeferredItem<ChitinGear.Sword> CHITIN_SWORD = ITEMS.registerItem("chitin_sword",
            p -> new ChitinGear.Sword(ChitinGear.Tier.CHITIN, 3, -2.4F, p));
    public static final DeferredItem<ChitinGear.Pickaxe> CHITIN_PICKAXE = ITEMS.registerItem("chitin_pickaxe",
            p -> new ChitinGear.Pickaxe(ChitinGear.Tier.CHITIN, 1, -2.8F, p));
    public static final DeferredItem<ChitinGear.Axe> CHITIN_AXE = ITEMS.registerItem("chitin_axe",
            p -> new ChitinGear.Axe(ChitinGear.Tier.CHITIN, 6.0F, -3.1F, p));
    public static final DeferredItem<ChitinGear.Shovel> CHITIN_SHOVEL = ITEMS.registerItem("chitin_shovel",
            p -> new ChitinGear.Shovel(ChitinGear.Tier.CHITIN, 1.5F, -3.0F, p));
    public static final DeferredItem<ChitinGear.Hoe> CHITIN_HOE = ITEMS.registerItem("chitin_hoe",
            p -> new ChitinGear.Hoe(ChitinGear.Tier.CHITIN, -2.0F, -1.0F, p));
    public static final DeferredItem<ChitinShieldItem> CHITIN_SHIELD = ITEMS.registerItem("chitin_shield",
            ChitinShieldItem::new, ChitinShieldItem::properties);

    public static final String[] GEAR_PIECES = {"helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"};

    /** The higher chitin tiers (Hardened, Infernal, Void): armor and the five tools each, by tier and piece name. */
    public static final Map<ChitinGear.Tier, Map<String, DeferredItem<? extends Item>>> CHITIN_TIERS = tiers();
    /** Smithing templates: Hardened chitin gear to Infernal (with Infernal Chitin), Infernal to Void (with a netherite ingot). */
    public static final DeferredItem<DescribedItem> INFERNAL_REINFORCEMENT = ITEMS.registerItem("infernal_reinforcement", DescribedItem::new,
            p -> p.fireResistant());
    public static final DeferredItem<DescribedItem> VOID_REINFORCEMENT = ITEMS.registerItem("void_reinforcement", DescribedItem::new,
            p -> p.fireResistant().rarity(Rarity.UNCOMMON));

    private static Map<ChitinGear.Tier, Map<String, DeferredItem<? extends Item>>> tiers() {
        Map<ChitinGear.Tier, Map<String, DeferredItem<? extends Item>>> tiers = new EnumMap<>(ChitinGear.Tier.class);
        ArmorItem.Type[] armor = {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};
        for (ChitinGear.Tier tier : ChitinGear.Tier.values()) {
            if (tier == ChitinGear.Tier.CHITIN) {
                continue;
            }
            Map<String, DeferredItem<? extends Item>> pieces = new LinkedHashMap<>();
            UnaryOperator<Item.Properties> extra = p -> tier == ChitinGear.Tier.VOID ? p.fireResistant().rarity(Rarity.UNCOMMON)
                    : tier.fireproof ? p.fireResistant() : p;
            for (int i = 0; i < armor.length; i++) {
                ArmorItem.Type type = armor[i];
                pieces.put(GEAR_PIECES[i], ITEMS.registerItem(tier.id(GEAR_PIECES[i]), p -> new ChitinGear.Armor(tier, type, p), extra));
            }
            pieces.put("sword", ITEMS.registerItem(tier.id("sword"), p -> new ChitinGear.Sword(tier, 3, -2.4F, p), extra));
            pieces.put("pickaxe", ITEMS.registerItem(tier.id("pickaxe"), p -> new ChitinGear.Pickaxe(tier, 1, -2.8F, p), extra));
            pieces.put("axe", ITEMS.registerItem(tier.id("axe"), p -> tier == ChitinGear.Tier.HARDENED
                    ? new ChitinGear.Axe(tier, 6.0F, -3.1F, p) : new ChitinGear.Axe(tier, 5.0F, -3.0F, p), extra));
            pieces.put("shovel", ITEMS.registerItem(tier.id("shovel"), p -> new ChitinGear.Shovel(tier, 1.5F, -3.0F, p), extra));
            pieces.put("hoe", ITEMS.registerItem(tier.id("hoe"), p -> new ChitinGear.Hoe(tier, -tier.tools.getAttackDamageBonus(),
                    tier == ChitinGear.Tier.HARDENED ? -1.0F : 0.0F, p), extra));
            tiers.put(tier, Collections.unmodifiableMap(pieces));
        }
        return Collections.unmodifiableMap(tiers);
    }

    private static DeferredItem<ChitinGear.Armor> armor(String name, ArmorItem.Type type) {
        return ITEMS.registerItem(name, p -> new ChitinGear.Armor(ChitinGear.Tier.CHITIN, type, p));
    }

    static {
        // The nest-building palette, after everything else in the creative tab.
        for (DeferredBlock<? extends Block> block : ModDecor.ALL.values()) {
            if (block == ModDecor.ANT_EGG_CLUSTER || block == ModDecor.LARVA_CLUSTER) {
                // Taken from an anthill with Silk Touch: they carry its species.
                boolean eggs = block == ModDecor.ANT_EGG_CLUSTER;
                ITEMS.registerItem(block.getId().getPath(), p -> new BroodClusterItem(block.get(), eggs, p));
            } else if (block == ModDecor.NEST_DOOR) {
                ITEMS.registerItem(block.getId().getPath(), p -> new DoubleHighBlockItem(block.get(), p));
            } else {
                ITEMS.registerSimpleBlockItem(block);
            }
        }
    }

    private static DeferredItem<BlockItem> described(DeferredBlock<?> block) {
        String key = "tooltip.antcolonies." + block.getId().getPath();
        return ITEMS.registerItem(block.getId().getPath(), p -> new BlockItem(block.get(), p) {
            @Override
            public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
                Consumer<Component> tooltip = lines::add;
                tooltip.accept(Component.translatable(key).withStyle(ChatFormatting.GRAY));
                GlassDye.tooltip(stack, tooltip);
                FrameWood.tooltip(stack, tooltip);
            }
        });
    }

    private ModItems() {}
}
