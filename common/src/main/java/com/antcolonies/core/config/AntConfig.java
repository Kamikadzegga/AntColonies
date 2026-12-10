package com.antcolonies.core.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.antcolonies.colony.upgrade.UpgradeType;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.IConfigSpec.ILoadedConfig;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Every number the simulation uses. Getters fall back to the defaults before the files are loaded (game tests, early world loading). */
public final class AntConfig {
    public static final String FOLDER = "antcolonies";
    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec CLIENT_SPEC;

    // --- Simulation ---
    public static final ModConfigSpec.IntValue SIMULATION_INTERVAL;
    public static final ModConfigSpec.IntValue OFFLINE_CATCH_UP_MINUTES;
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> SIMULATION_UPGRADE_MINUTES;
    public static final ModConfigSpec.LongValue MAX_COLONY_POPULATION;
    public static final ModConfigSpec.IntValue MAX_CHAMBERS;
    public static final ModConfigSpec.IntValue MAX_DECOR_BLOCKS;

    // --- Population ---
    public static final ModConfigSpec.IntValue TERRARIUM_CAPACITY;
    public static final ModConfigSpec.IntValue TERRARIUM_CAPACITY_PER_UPGRADE;
    public static final ModConfigSpec.IntValue NEST_ADULT_CAPACITY;
    public static final ModConfigSpec.IntValue NEST_LARVAE_CAPACITY;
    public static final ModConfigSpec.DoubleValue NEST_GROWTH_BONUS;
    public static final ModConfigSpec.DoubleValue BASE_EGGS_PER_MINUTE;
    public static final ModConfigSpec.DoubleValue NO_NEST_FACTOR;
    public static final ModConfigSpec.DoubleValue NEST_LAYING_BONUS;
    public static final ModConfigSpec.DoubleValue EGG_HATCH_MINUTES;
    public static final ModConfigSpec.DoubleValue LARVAE_GROW_MINUTES;
    public static final ModConfigSpec.DoubleValue MAINTENANCE_FRACTION;
    public static final ModConfigSpec.DoubleValue ADULT_LIFESPAN_MINUTES;
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> STAGE_POPULATIONS;
    public static final ModConfigSpec.DoubleValue STAGE_EARN_MINUTES;
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> BREEDING_GROWTH_PERCENT;
    public static final ModConfigSpec.IntValue CLUSTER_BROOD;
    public static final ModConfigSpec.IntValue TWEEZERS_ANTS;

    // --- Food ---
    public static final ModConfigSpec.DoubleValue QUEEN_FOOD;
    public static final ModConfigSpec.DoubleValue WORKER_FOOD;
    public static final ModConfigSpec.DoubleValue HUNTER_FOOD;
    public static final ModConfigSpec.DoubleValue HUNT_FOOD;
    public static final ModConfigSpec.DoubleValue LARVA_FOOD;
    public static final ModConfigSpec.DoubleValue IDLE_ACTIVITY;
    public static final ModConfigSpec.IntValue TERRARIUM_FOOD_CAPACITY;
    public static final ModConfigSpec.IntValue STORAGE_FOOD_CAPACITY;
    public static final ModConfigSpec.DoubleValue STARVATION_GRACE_MINUTES;
    public static final ModConfigSpec.DoubleValue STARVATION_DECLINE;
    public static final ModConfigSpec.DoubleValue STARVED_FACTOR;
    public static final ModConfigSpec.BooleanValue STORAGE_FEEDING;
    public static final ModConfigSpec.BooleanValue STARVATION_KILLS_QUEEN;
    public static final ModConfigSpec.DoubleValue LOW_FOOD_MINUTES;
    public static final ModConfigSpec.DoubleValue LOW_FOOD_FACTOR;
    public static final ModConfigSpec.DoubleValue HUNGRY_FOOD_WORK;

    // --- Queen-only founding ---
    public static final ModConfigSpec.DoubleValue FOUNDING_FOOD_SHARE;
    public static final ModConfigSpec.IntValue FOUNDING_WORKERS;

    // --- Colony Connectors ---
    public static final ModConfigSpec.IntValue CONNECTOR_INTERVAL;
    public static final ModConfigSpec.IntValue CONNECTOR_FOOD_PACKAGE;
    public static final ModConfigSpec.IntValue CONNECTOR_ITEM_PACKAGE;
    public static final ModConfigSpec.IntValue CONNECTOR_RANGE;
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> RANGE_UPGRADE_PERCENT;

    // --- Production ---
    public static final ModConfigSpec.DoubleValue POPULATION_EXPONENT;
    public static final ModConfigSpec.DoubleValue BONUS_EXPONENT;
    public static final ModConfigSpec.IntValue MAX_BENEFICIAL_MUTATIONS;
    public static final ModConfigSpec.IntValue SITE_BASE_CAPACITY;
    public static final ModConfigSpec.IntValue SITE_CAPACITY_PER_UPGRADE;
    public static final ModConfigSpec.DoubleValue SCAVENGE_ROLLS;
    public static final ModConfigSpec.DoubleValue FARMER_FOOD;
    public static final ModConfigSpec.DoubleValue FARMER_BYPRODUCT_ROLLS;
    public static final ModConfigSpec.DoubleValue HUNT_ROLLS;
    public static final ModConfigSpec.DoubleValue HUNTER_CASUALTY_CHANCE;
    public static final ModConfigSpec.DoubleValue SPEED_UPGRADE_BONUS;
    public static final ModConfigSpec.DoubleValue FOOD_UPGRADE_SAVING;
    public static final ModConfigSpec.DoubleValue SPECIES_UPGRADE_BONUS;
    public static final ModConfigSpec.DoubleValue RARE_FIND_MULTIPLIER;
    public static final ModConfigSpec.IntValue STORAGE_SLOTS_PER_UPGRADE;
    public static final ModConfigSpec.DoubleValue FOCUS_BOOST;
    public static final ModConfigSpec.DoubleValue FOCUS_PENALTY;
    public static final ModConfigSpec.DoubleValue EXPEDITION_ROLLS;
    public static final ModConfigSpec.DoubleValue CHITIN_FIND_CHANCE;
    public static final ModConfigSpec.DoubleValue DROPLET_ROLLS;
    public static final ModConfigSpec.DoubleValue LIQUID_FOOD_CHANCE;

    // --- Genetics ---
    public static final ModConfigSpec.DoubleValue TRAIT_MIN_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue TRAIT_MAX_MULTIPLIER;
    public static final ModConfigSpec.IntValue MAX_TRAIT_LEVEL;
    public static final ModConfigSpec.DoubleValue QUEEN_GROWTH_MINUTES;
    public static final ModConfigSpec.IntValue QUEEN_GROWTH_CAP;
    public static final ModConfigSpec.IntValue QUEEN_GROWTH_TRAITS;
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> STARTING_LEVEL_WEIGHTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PREFERRED_ITEM_MODS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PREFERRED_ITEMS;
    public static final ModConfigSpec.DoubleValue INHERITANCE_VARIATION;
    public static final ModConfigSpec.DoubleValue BASE_MUTATION_CHANCE;
    public static final ModConfigSpec.DoubleValue LAB_TIME_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue LAB_COST_MULTIPLIER;

    // --- Evolution and breeding ---
    public static final ModConfigSpec.DoubleValue EVOLUTION_CHANCE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue HYBRID_CHANCE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue HYBRID_QUALITY_BONUS;
    public static final ModConfigSpec.DoubleValue HYBRID_WEAK_CHANCE;
    public static final ModConfigSpec.IntValue QUEEN_REARING_MIN_POPULATION;
    public static final ModConfigSpec.BooleanValue FEEDING_MAKES_LAB_SPECIES;

    // --- Wild ants ---
    public static final ModConfigSpec.DoubleValue WILD_SPAWN_CHANCE;
    public static final ModConfigSpec.DoubleValue WILD_QUEEN_CHANCE;
    public static final ModConfigSpec.DoubleValue WILD_SOLDIER_CHANCE;
    public static final ModConfigSpec.DoubleValue NEST_QUEEN_CHANCE;
    public static final ModConfigSpec.BooleanValue FIRST_NEST_CATCH_QUEEN;
    public static final ModConfigSpec.IntValue NEST_RECOVERY_SECONDS;
    public static final ModConfigSpec.BooleanValue NEST_ANT;
    public static final ModConfigSpec.IntValue NEST_ANT_SECONDS;
    public static final ModConfigSpec.DoubleValue NEST_CROP_GROWTH;
    public static final ModConfigSpec.BooleanValue NEST_HARVEST;
    public static final ModConfigSpec.IntValue ANTHILL_ALARM_SECONDS;
    public static final ModConfigSpec.DoubleValue BROOD_CLUSTER_MINUTES;
    public static final ModConfigSpec.IntValue ANTHILL_MAX_ANTS;
    public static final ModConfigSpec.IntValue ANTHILL_CROWD_RANGE;
    public static final ModConfigSpec.DoubleValue ROYAL_GUARD_REACH;
    public static final ModConfigSpec.DoubleValue ROYAL_GUARD_LEASH;
    public static final ModConfigSpec.IntValue HOME_NEST_ANTS;
    public static final ModConfigSpec.DoubleValue HOME_NEST_REFILL_MINUTES;

    // --- Guard Ants ---
    public static final ModConfigSpec.IntValue GUARD_COST;
    public static final ModConfigSpec.IntValue COMPANION_MAX;
    public static final ModConfigSpec.DoubleValue COMPANION_REGEN;
    public static final ModConfigSpec.DoubleValue COMPANION_BLAST;
    public static final ModConfigSpec.DoubleValue LASER_SECONDS;
    public static final ModConfigSpec.DoubleValue LASER_DAMAGE;
    public static final ModConfigSpec.DoubleValue JAWS_DAMAGE;
    public static final ModConfigSpec.IntValue COMPANION_MAX_LEVEL;
    public static final ModConfigSpec.DoubleValue COMPANION_XP;
    public static final ModConfigSpec.DoubleValue COMPANION_XP_BASE;
    public static final ModConfigSpec.DoubleValue COMPANION_XP_GROWTH;
    public static final ModConfigSpec.DoubleValue COMPANION_HEALTH;
    public static final ModConfigSpec.DoubleValue COMPANION_DAMAGE;
    public static final ModConfigSpec.DoubleValue COMPANION_ARMOR;
    public static final ModConfigSpec.DoubleValue COMPANION_TELEPORT;
    public static final ModConfigSpec.BooleanValue COMPANION_DIMENSIONS;

    // --- Connections ---
    public static final ModConfigSpec.IntValue GENERATOR_OUTPUT;
    public static final ModConfigSpec.IntValue GENERATOR_PUSH;
    public static final ModConfigSpec.IntValue GENERATOR_CAPACITY;
    public static final ModConfigSpec.IntValue LAB_ENERGY;
    public static final ModConfigSpec.IntValue LAB_ENERGY_INPUT;
    public static final ModConfigSpec.IntValue CENTRIFUGE_ENERGY;
    public static final ModConfigSpec.IntValue CENTRIFUGE_TANK;
    public static final ModConfigSpec.IntValue CENTRIFUGE_PUSH;
    public static final ModConfigSpec.DoubleValue CENTRIFUGE_ENERGY_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue CENTRIFUGE_TIME_MULTIPLIER;

    // --- Client ---
    public static final ModConfigSpec.IntValue MAX_VISUAL_ANTS;
    public static final ModConfigSpec.BooleanValue STRUCTURE_ANTS;
    public static final ModConfigSpec.DoubleValue ANT_DETAIL_DISTANCE;
    public static final ModConfigSpec.BooleanValue ANT_3D_MODELS;
    public static final ModConfigSpec.BooleanValue PARTICLES;
    public static final ModConfigSpec.BooleanValue AMBIENT_SOUNDS;
    public static final ModConfigSpec.DoubleValue VISUAL_DISTANCE;
    public static final ModConfigSpec.BooleanValue DETAILED_COLONY_VIEW;

    static {
        ModConfigSpec.Builder s = new ModConfigSpec.Builder();
        s.push("simulation");
        SIMULATION_INTERVAL = s.comment("Ticks between colony simulation steps. Larger steps cost less and give the same totals.")
                .defineInRange("interval", 20, 5, 200);
        OFFLINE_CATCH_UP_MINUTES = s.comment("Minutes of simulation a colony catches up on when its Formicarium loads again after being unloaded.",
                        "Production never runs while unloaded; this is the most it can make up afterwards (0 = none).")
                .defineInRange("offlineCatchUpMinutes", 5, 0, 1440);
        SIMULATION_UPGRADE_MINUTES = s.comment("Extra catch-up minutes from a Simulation Upgrade of tier 1, 2, 3 and 4.")
                .defineList("simulationUpgradeMinutes", List.of(15, 60, 240, 720), () -> 15, o -> o instanceof Integer i && i >= 0);
        MAX_COLONY_POPULATION = s.comment("Hard cap on the adults of one colony, whatever its housing.")
                .defineInRange("maxColonyPopulation", 1_000_000L, 100L, 100_000_000L);
        MAX_CHAMBERS = s.comment("Most chambers one colony takes. Touching chambers beyond it (the furthest from the Formicarium) don't join.")
                .defineInRange("maxChambers", 32, 1, 512);
        MAX_DECOR_BLOCKS = s.comment("Most decorative blocks (Tunnel Gallery and the like) one colony takes, apart from its chambers.",
                        "Those beyond it (the furthest from the Formicarium) don't join, and nothing joins through them.")
                .defineInRange("maxDecorBlocks", 64, 0, 512);
        s.pop();

        s.push("population");
        TERRARIUM_CAPACITY = s.comment("Adults a Formicarium houses on its own.").defineInRange("terrariumCapacity", 60, 1, 100000);
        TERRARIUM_CAPACITY_PER_UPGRADE = s.comment("Adults each Population Upgrade tier in the Formicarium adds.")
                .defineInRange("terrariumCapacityPerUpgrade", 1000, 0, 1000000);
        NEST_ADULT_CAPACITY = s.comment("Adults each Nest Chamber adds (plus half as many again per Population Upgrade tier).")
                .defineInRange("nestChamberAdults", 3000, 1, 1000000);
        NEST_LARVAE_CAPACITY = s.comment("Larvae each Nest Chamber holds on top of the Formicarium's own room.")
                .defineInRange("nestChamberLarvae", 1500, 1, 1000000);
        NEST_GROWTH_BONUS = s.comment("Larvae growth speed added by each Nest Chamber (diminishing).").defineInRange("nestGrowthBonus", 0.5, 0, 10);
        BASE_EGGS_PER_MINUTE = s.comment("Eggs a Queen with average genetics lays per minute with one Nest Chamber.")
                .defineInRange("baseEggsPerMinute", 12.0, 0.01, 10000);
        NO_NEST_FACTOR = s.comment("Egg laying speed of a Queen without any Nest Chamber.").defineInRange("noNestChamberFactor", 0.5, 0, 1);
        NEST_LAYING_BONUS = s.comment("Egg laying added by each Nest Chamber after the first (diminishing).")
                .defineInRange("nestLayingBonus", 0.75, 0, 10);
        EGG_HATCH_MINUTES = s.comment("Average minutes until an egg hatches into a larva.").defineInRange("eggHatchMinutes", 1.5, 0.05, 1000);
        LARVAE_GROW_MINUTES = s.comment("Average minutes until a larva becomes an adult (before genetics and Nest Chambers).")
                .defineInRange("larvaeGrowMinutes", 3.0, 0.05, 1000);
        MAINTENANCE_FRACTION = s.comment("Share of a colony's adults that must stay home to clean the nest and tend the brood.",
                        "Workers kept for maintenance are never assigned to a job; too few of them lower colony health.")
                .defineInRange("maintenanceFraction", 0.05, 0, 0.9);
        ADULT_LIFESPAN_MINUTES = s.comment("Average minutes an adult ant lives. A colony without a Queen dwindles; with one, eggs replace the dead.")
                .defineInRange("adultLifespanMinutes", 240.0, 1, 1000000);
        STAGE_POPULATIONS = s.comment("Adults a colony needs for stages 2, 3 and 4 at once (stage 4 also needs a mineral or better species,",
                        "or average genetics of 5 or more). A colony that can't grow that big earns the stage over time: see stageEarnMinutes.")
                .defineList("stagePopulations", List.of(100, 1000, 5000), () -> 100, o -> o instanceof Integer i && i >= 0);
        STAGE_EARN_MINUTES = s.comment("Minutes a colony at its limit (room or laying) 5% short of its next stage takes to earn it anyway;",
                        "10% short takes four times as long, 20% short sixteen times. A basic species' Queen counts short of stage 4 by her genetics",
                        "(average 3 of the 5 needed: 40% short). 0 = stages only by adults.")
                .defineInRange("stageEarnMinutes", 10.0, 0, 100000);
        BREEDING_GROWTH_PERCENT = s.comment("How much faster a Formicarium with a Breeding Upgrade of tier 1, 2, 3 and 4 grows its Queen into a bigger",
                        "stage (queenGrowthMinutes) and earns a stage (stageEarnMinutes), in percent. A shorter list repeats its last entry;",
                        "an empty one turns this off. Breeding Upgrades in Nest Chambers don't count.")
                .defineList("breedingGrowthPercent", List.of(25, 50, 75, 100), () -> 25, o -> o instanceof Integer i && i >= 0);
        CLUSTER_BROOD = s.comment("Eggs (Ant Egg Cluster) or larvae (Larva Cluster) one brood cluster from an anthill gives a colony of its species.")
                .defineInRange("clusterBrood", 3, 1, 10000);
        TWEEZERS_ANTS = s.comment("Workers Tweezers take from a colony into a Test Tube in one use (a tube holds up to 1000).")
                .defineInRange("tweezersAnts", 16, 1, 1000);
        s.pop();

        s.push("food");
        QUEEN_FOOD = s.comment("Food a Queen eats per minute.").defineInRange("queen", 2.0, 0, 10000);
        WORKER_FOOD = s.comment("Food a working worker eats per minute.").defineInRange("worker", 0.02, 0, 100);
        HUNTER_FOOD = s.comment("Food an ant hunting at a Hunting Ground eats per minute.").defineInRange("hunter", 0.05, 0, 100);
        HUNT_FOOD = s.comment("Food a colony gets from each mob its hunters catch (they feed on it). Farming stays the main food job;",
                        "hunting mostly brings loot.")
                .defineInRange("huntFoodPerCatch", 10.0, 0, 100000);
        LARVA_FOOD = s.comment("Food a larva eats per minute.").defineInRange("larva", 0.015, 0, 100);
        IDLE_ACTIVITY = s.comment("How much an ant without a job eats, compared to a busy one.").defineInRange("idleActivity", 0.5, 0, 1);
        TERRARIUM_FOOD_CAPACITY = s.comment("Food a Formicarium stores on its own.").defineInRange("terrariumFoodCapacity", 2000, 1, Integer.MAX_VALUE);
        STORAGE_FOOD_CAPACITY = s.comment("Food room each Storage adds (more with Storage Upgrades).").defineInRange("storageFoodCapacity", 25000, 1, Integer.MAX_VALUE);
        STARVATION_GRACE_MINUTES = s.comment("Minutes without food before the population starts to die.").defineInRange("starvationGraceMinutes", 3.0, 0, 1000);
        STARVATION_DECLINE = s.comment("Share of the population lost per minute of starvation after the grace period.")
                .defineInRange("starvationDecline", 0.05, 0, 1);
        STARVED_FACTOR = s.comment("Work, egg laying and growth speed of a colony without food.").defineInRange("starvedFactor", 0.2, 0, 1);
        STORAGE_FEEDING = s.comment("Colonies eat food items from their own Storage and Foraging Sites whenever there is room for them (feeding comes first).",
                "Items in the tag antcolonies:kept_in_storage (Royal Jelly) are never eaten.").define("storageFeeding", true);
        STARVATION_KILLS_QUEEN = s.comment("Whether a Queen dies once her colony has starved down to nothing.")
                .define("starvationKillsQueen", false);
        LOW_FOOD_MINUTES = s.comment("Below this many minutes of food left (food / what the colony eats per minute), a colony works, lays and raises",
                        "its larvae more slowly, down to lowFoodFactor when the food runs out (0 turns this off; starving uses starvedFactor).")
                .defineInRange("lowFoodMinutes", 10.0, 0, 100000);
        LOW_FOOD_FACTOR = s.comment("Work, egg laying and growth speed of a colony whose food is just about gone (but not yet starving).")
                .defineInRange("lowFoodFactor", 0.6, 0, 1);
        HUNGRY_FOOD_WORK = s.comment("The least speed of the jobs that bring food in (Harvesting Sites and Hunting Grounds) while food is low or out,",
                        "so a hungry colony can always feed itself again.")
                .defineInRange("hungryFoodWorkFactor", 0.8, 0, 1);
        s.pop();

        s.push("founding");
        FOUNDING_FOOD_SHARE = s.comment("Queen-only founding (a single Queen put into a completely empty Formicarium): the share of the Formicarium's own",
                        "food room (terrariumFoodCapacity) the player must fill before the Queen lays her first eggs. 1 = a full food bar.",
                        "Colonies started or moved with workers, eggs or larvae never need this.")
                .defineInRange("foundingFoodShare", 1.0, 0.0, 1.0);
        FOUNDING_WORKERS = s.comment("Adults a founding Queen's first brood must raise before the colony counts as founded and runs like any other.")
                .defineInRange("foundingWorkers", 10, 1, 100000);
        s.pop();

        s.push("production");
        POPULATION_EXPONENT = s.comment("Diminishing returns: n ants on one kind of job (all of a colony's sites of that kind together) work like n^exponent ants.")
                .defineInRange("populationExponent", 0.85, 0.1, 1.0);
        BONUS_EXPONENT = s.comment("Stacked bonuses (genetics x mutations x upgrades) above 1 count as bonus^exponent, so they can't multiply without end.",
                        "1 = no softening; 0.6 turns x20 into x6.")
                .defineInRange("bonusExponent", 0.6, 0.1, 1.0);
        SITE_BASE_CAPACITY = s.comment("Ants one Foraging Site, Harvesting Site or Hunting Ground takes before Population Upgrades.")
                .defineInRange("siteBaseCapacity", 256, 1, 1000000);
        SITE_CAPACITY_PER_UPGRADE = s.comment("Ants each Population Upgrade tier adds to one of those sites.")
                .defineInRange("siteCapacityPerUpgrade", 400, 0, 1000000);
        SCAVENGE_ROLLS = s.comment("Foraging finds per minute per effective worker, before the species' own rate.")
                .defineInRange("scavengeRolls", 0.6, 0, 10000);
        FARMER_FOOD = s.comment("Food per minute per effective farmer, before the species' own food production.")
                .defineInRange("farmerFood", 1.2, 0, 10000);
        FARMER_BYPRODUCT_ROLLS = s.comment("Garden harvests (mushrooms, seeds, berries) per minute per effective farmer.")
                .defineInRange("farmerByproductRolls", 0.08, 0, 10000);
        HUNT_ROLLS = s.comment("Simulated hunts per minute per effective hunter, before hunting strength.")
                .defineInRange("huntRolls", 0.05, 0, 10000);
        HUNTER_CASUALTY_CHANCE = s.comment("Chance a hunt costs one hunter, before the hunters' strength.")
                .defineInRange("hunterCasualtyChance", 0.03, 0, 1);
        SPEED_UPGRADE_BONUS = s.comment("Work speed added per Speed Upgrade tier.").defineInRange("speedUpgradeBonus", 0.25, 0, 100);
        FOOD_UPGRADE_SAVING = s.comment("Share of food saved per Food Efficiency Upgrade tier (at most 75% in total).")
                .defineInRange("foodUpgradeSaving", 0.12, 0, 1);
        SPECIES_UPGRADE_BONUS = s.comment("Strength of species-specific upgrades per tier.").defineInRange("speciesUpgradeBonus", 0.3, 0, 100);
        RARE_FIND_MULTIPLIER = s.comment("Multiplier on the chance of every rare (\"special\") find: diamonds, netherite scrap, shells, sponges, sniffer eggs...",
                        "0.5 halves them, 0 turns them off, 2 doubles them. Common finds are not changed (lower scavengeRolls for those).",
                        "Hunting loot comes from mob loot tables and is not affected (use huntRolls).")
                .defineInRange("rareFindMultiplier", 1.0, 0, 100);
        STORAGE_SLOTS_PER_UPGRADE = s.comment("Storage slots each Storage Upgrade tier adds (a Storage starts with 18, at most 162).")
                .defineInRange("storageSlotsPerTier", 18, 0, 18);
        FOCUS_BOOST = s.comment("Foraging Site modes: how much more often a Mineral or Organic Gathering site picks the finds of its kind",
                        "(item tag antcolonies:foraging/mineral; everything else is organic).")
                .defineInRange("focusedForagingBoost", 3.0, 1, 100);
        FOCUS_PENALTY = s.comment("Foraging Site modes: how often a focused site still picks the finds of the other kind (1 = as often as Balanced).")
                .defineInRange("focusedForagingPenalty", 0.25, 0, 1);
        EXPEDITION_ROLLS = s.comment("Nether and End Foraging Sites: expedition finds per minute per effective worker, before the expedition's own rate",
                        "(data/<namespace>/antcolonies/expedition/*.json).")
                .defineInRange("expeditionRolls", 0.6, 0, 10000);
        CHITIN_FIND_CHANCE = s.comment("Chance per Foraging Site find that the ants also bring back chitin (shed and left by ants), about one find",
                        "in 125: Chitin Plates, Hardened Chitin from colony stage 2 (more at stage 3), Infernal Chitin in the Nether, Void Chitin in",
                        "the End. 0 turns it off.")
                .defineInRange("chitinChance", 0.008, 0, 1);
        DROPLET_ROLLS = s.comment("Liquid Chambers: droplets per minute per effective Liquid Ant, before the species' own rate",
                        "(the \"liquid\" part of data/<namespace>/antcolonies/species/*.json).")
                .defineInRange("dropletRolls", 0.3, 0, 10000);
        LIQUID_FOOD_CHANCE = s.comment("Chance that a droplet comes with one Ant Food as well. Keep it small: Farmer Ants are the colony's food makers.",
                        "0 turns it off.")
                .defineInRange("liquidFoodChance", 0.0005, 0, 1);
        PREFERRED_ITEM_MODS = s.comment("Mod ids, in order. When several mods add the item of a find (tin nuggets in a big pack), ants bring",
                        "the one of the first mod listed here that has it. With none of these mods in the pack, they bring the one",
                        "of the mod the game loaded first.")
                .defineListAllowEmpty("preferredItemMods", List.of("minecraft", "alltheores", "allthemodium"), () -> "", o -> o instanceof String);
        PREFERRED_ITEMS = s.comment("Item ids. An item listed here is the one ants bring whenever a find could be it, whatever the mod order",
                        "above says. Example: [\"silentgems:topaz\", \"railcraft:tin_nugget\"].")
                .defineListAllowEmpty("preferredItems", List.of(), () -> "", o -> o instanceof String);
        s.pop();

        s.push("connectors");
        CONNECTOR_INTERVAL = s.comment("Ticks between Colony Connector transfers.").defineInRange("transferInterval", 20, 5, 1200);
        CONNECTOR_FOOD_PACKAGE = s.comment("Most food in one package a Colony Connector sends (its own setting can be lower).")
                .defineInRange("maxFoodPackage", 2500, 1, 10_000_000);
        CONNECTOR_ITEM_PACKAGE = s.comment("Most items in one package a Colony Connector sends (its own setting can be lower).")
                .defineInRange("maxItemPackage", 256, 0, 100_000);
        CONNECTOR_RANGE = s.comment("How far apart two Colony Connectors may be and still link: at most this many blocks apart on x and on z",
                        "(height doesn't count). Connectors further apart on the same channel don't trade.")
                .defineInRange("connectorRange", 30, 1, 100_000);
        RANGE_UPGRADE_PERCENT = s.comment("How much further a Colony Connector reaches with a Range Upgrade of tier 1, 2 and 3, in percent of connectorRange",
                        "(upgrades add up). Tier 4 reaches any distance in the same dimension.")
                .defineList("rangeUpgradePercent", List.of(50, 100, 200), () -> 50, o -> o instanceof Integer i && i >= 0);
        s.pop();

        s.push("genetics");
        TRAIT_MIN_MULTIPLIER = s.comment("Effect of a level 1 trait.").defineInRange("level1Multiplier", 0.8, 0.01, 100);
        TRAIT_MAX_MULTIPLIER = s.comment("Effect of a trait at the maximum level.").defineInRange("maxLevelMultiplier", 2.0, 0.01, 1000);
        MAX_TRAIT_LEVEL = s.comment("Highest level the Genetic Laboratory can raise a trait to.").defineInRange("maxTraitLevel", 10, 2, 10);
        QUEEN_GROWTH_MINUTES = s.comment("A Queen grows with her colony: minutes her colony must spend at a bigger stage before she grows into it,",
                        "times the step (stage 2 takes this, stage 3 twice this, stage 4 three times). Each new stage raises two of her traits.")
                .defineInRange("queenGrowthMinutes", 10.0, 0, 10000);
        QUEEN_GROWTH_CAP = s.comment("Highest level growing can raise a Queen's trait to (the Genetic Laboratory can go further, up to maxTraitLevel).")
                .defineInRange("queenGrowthCap", 7, 1, 10);
        QUEEN_GROWTH_TRAITS = s.comment("Traits that go up by one each time a Queen grows into a bigger stage.")
                .defineInRange("queenGrowthTraits", 2, 0, 10);
        STARTING_LEVEL_WEIGHTS = s.comment("Weights of starting trait levels 1 to 10 for a new wild Queen.")
                .defineList("startingLevelWeights", List.of(30, 30, 18, 10, 6, 3, 2, 1, 0, 0), () -> 1, o -> o instanceof Integer i && i >= 0);
        INHERITANCE_VARIATION = s.comment("Chance per trait that a daughter Queen's level differs by one from her mother's.")
                .defineInRange("inheritanceVariation", 0.35, 0, 1);
        BASE_MUTATION_CHANCE = s.comment("Chance a daughter Queen is born with a random mutation (before Mutation Probability).")
                .defineInRange("baseMutationChance", 0.08, 0, 1);
        MAX_BENEFICIAL_MUTATIONS = s.comment("Most beneficial mutations one Queen can carry (flaws don't count).")
                .defineInRange("maxBeneficialMutations", 3, 0, 100);
        LAB_TIME_MULTIPLIER = s.comment("Multiplier on Genetic Laboratory processing times.").defineInRange("labTimeMultiplier", 1.0, 0.01, 100);
        LAB_COST_MULTIPLIER = s.comment("Multiplier on Genetic Laboratory material costs (rounded up, at least 1).")
                .defineInRange("labCostMultiplier", 1.0, 0.01, 100);
        s.pop();

        s.push("evolution");
        EVOLUTION_CHANCE_MULTIPLIER = s.comment("Multiplier on every evolution chance.").defineInRange("chanceMultiplier", 1.0, 0, 100);
        HYBRID_CHANCE_MULTIPLIER = s.comment("Multiplier on every hybrid chance.").defineInRange("hybridChanceMultiplier", 1.0, 0, 100);
        HYBRID_QUALITY_BONUS = s.comment("How much of a hybrid's chance is added for each trait level the two Queens average above the cross's level",
                "(0.15 = 15% more a level; 0 = better traits do not raise the chance).").defineInRange("hybridQualityBonus", 0.15, 0, 10);
        HYBRID_WEAK_CHANCE = s.comment("Share of a hybrid's chance left when every trait of both Queens is at level 1; it grows to the whole chance",
                "at the cross's trait level (1 = weak traits do not cut the chance).").defineInRange("hybridWeakChance", 0.1, 0, 1);
        QUEEN_REARING_MIN_POPULATION = s.comment("Adults a colony needs before its Queen Chamber can raise a new Queen.")
                .defineInRange("queenRearingMinPopulation", 150, 0, 1000000);
        FEEDING_MAKES_LAB_SPECIES = s.comment("Whether feeding a Formicarium still evolves a colony into a species that has a research entry",
                        "(the mineral and endgame species). Off: those are made only in the Genetic Laboratory, once researched.")
                .define("feedingMakesLabSpecies", false);
        s.pop();

        s.push("wild");
        WILD_SPAWN_CHANCE = s.comment("Chance a natural spawn attempt of a wild ant succeeds (0 turns them off).")
                .defineInRange("spawnChance", 1.0, 0, 1);
        WILD_QUEEN_CHANCE = s.comment("Chance a naturally spawned wild ant is a Queen.").defineInRange("queenChance", 0.02, 0, 1);
        WILD_SOLDIER_CHANCE = s.comment("Chance a naturally spawned wild ant is a soldier.").defineInRange("soldierChance", 0.15, 0, 1);
        NEST_QUEEN_CHANCE = s.comment("Chance Tweezers pull a Queen instead of workers from a wild nest.").defineInRange("nestQueenChance", 0.05, 0, 1);
        FIRST_NEST_CATCH_QUEEN = s.comment("A player's first catch from each kind of wild nest is always a Queen. Later catches from that kind use nestQueenChance.")
                .define("firstNestCatchQueen", true);
        NEST_RECOVERY_SECONDS = s.comment("Seconds a nest needs until its ants are back after Tweezers took some. Ten minutes by default.")
                .defineInRange("nestRecoverySeconds", 600, 0, 86400);
        NEST_ANT = s.comment("A wild nest keeps one worker walking around it while a player is near, so the nest is easier to spot.")
                .define("nestAnt", true);
        NEST_ANT_SECONDS = s.comment("Seconds before a wild nest sends out a new ant after its ant was caught or killed.")
                .defineInRange("nestAntSeconds", 300, 0, 86400);
        NEST_CROP_GROWTH = s.comment("Chance per tick that an ant from a home nest, standing at a crop or sapling, grows it a stage (0 turns tending off).")
                .defineInRange("nestCropGrowth", 0.02, 0, 1);
        NEST_HARVEST = s.comment("Ants from a home nest harvest ripe crops around it, replant them and carry the harvest into the nest.")
                .define("nestHarvest", true);
        ANTHILL_ALARM_SECONDS = s.comment("Seconds an anthill stays alarmed at a player who opened one of its chests, stepped into its Queen's chamber",
                        "or struck one of its ants (even in a full Chitin set, its ants attack them meanwhile).")
                .defineInRange("anthillAlarmSeconds", 300, 10, 86400);
        BROOD_CLUSTER_MINUTES = s.comment("Minutes, on average, an anthill's Ant Egg Cluster takes to become a Larva Cluster, and a Larva Cluster to become",
                        "1 to 3 ants (only clusters an anthill was built with, and only while a player is near enough for the chunk to tick).")
                .defineInRange("broodHatchMinutes", 60.0, 0.1, 10000);
        ANTHILL_MAX_ANTS = s.comment("A Larva Cluster waits to hatch while this many wild ants or more are within anthillCrowdRange blocks of it.")
                .defineInRange("anthillMaxAnts", 60, 0, 1000);
        ANTHILL_CROWD_RANGE = s.comment("Blocks around a Larva Cluster in which wild ants count towards anthillMaxAnts.")
                .defineInRange("anthillCrowdRange", 24, 1, 128);
        ROYAL_GUARD_REACH = s.comment("Royal Guard Ants (the great Queen's guards) attack a player who comes within this many blocks of their post.")
                .defineInRange("royalGuardReach", 4.0, 0, 64);
        ROYAL_GUARD_LEASH = s.comment("Royal Guard Ants stop chasing anyone more than this many blocks from their post and walk back to it.")
                .defineInRange("royalGuardLeash", 10.0, 1, 128);
        HOME_NEST_ANTS = s.comment("Ants living in a home nest (the wild nests a player places).").defineInRange("homeNestAnts", 3, 1, 32);
        HOME_NEST_REFILL_MINUTES = s.comment("Minutes a home nest takes to raise a new ant after one of its ants died.")
                .defineInRange("homeNestRefillMinutes", 5.0, 0.05, 10000);
        s.pop();

        s.push("guards");
        GUARD_COST = s.comment("Ants a colony gives up for one Guard Ant (a Rally Pheromone used on its Formicarium).")
                .defineInRange("antCost", 50, 1, 1000000);
        COMPANION_MAX = s.comment("Guard Ants one player may have out in the world at once (those in tubes do not count). 0: any number.")
                .defineInRange("maxGuardAntsOut", 8, 0, 10000);
        COMPANION_REGEN = s.comment("Seconds a resting Guard Ant takes to get one health point back. 0: only food heals it.")
                .defineInRange("restSeconds", 4.0, 0, 3600);
        COMPANION_BLAST = s.comment("Share of an explosion's damage a Guard Ant takes. 1: all of it, 0: none.")
                .defineInRange("explosionDamage", 0.25, 0, 1);
        COMPANION_MAX_LEVEL = s.comment("The highest level a Guard Ant reaches.").defineInRange("maxLevel", 50, 1, 1000);
        COMPANION_XP = s.comment("Experience from kills, compared to the normal amount.").defineInRange("experience", 1.0, 0, 1000);
        COMPANION_XP_BASE = s.comment("Experience from level 1 to 2.").defineInRange("levelExperience", 40.0, 1, 1000000);
        COMPANION_XP_GROWTH = s.comment("How fast the experience a level takes grows: level to this power, times levelExperience.")
                .defineInRange("experienceGrowth", 1.2, 0, 10);
        COMPANION_HEALTH = s.comment("Health a level adds.").defineInRange("healthPerLevel", 0.4, 0, 100);
        COMPANION_DAMAGE = s.comment("Attack damage a level adds.").defineInRange("damagePerLevel", 0.04, 0, 100);
        COMPANION_ARMOR = s.comment("Armor a level adds.").defineInRange("armorPerLevel", 0.08, 0, 100);
        COMPANION_TELEPORT = s.comment("A following Guard Ant this many blocks from its owner catches up at once.")
                .defineInRange("catchUpDistance", 14.0, 8, 64);
        COMPANION_DIMENSIONS = s.comment("Whether a following Guard Ant near its owner goes through portals with them.")
                .define("followsThroughDimensions", true);
        LASER_SECONDS = s.comment("Seconds between two beams of a Guard Ant with an Ant Laser.").defineInRange("laserSeconds", 2.0, 0.25, 60);
        LASER_DAMAGE = s.comment("A beam's damage, as a share of the ant's bite. 1: as much as a bite.").defineInRange("laserDamage", 1.0, 0, 100);
        JAWS_DAMAGE = s.comment("How much Diamond Jaws add to a Guard Ant's bite, as a share of it. 0.5: half as much again.")
                .defineInRange("jawsDamage", 0.5, 0, 100);
        s.pop();

        s.push("power");
        GENERATOR_OUTPUT = s.comment("FE a Generator makes per tick while it burns fuel (one coal burns for 1600 ticks).")
                .defineInRange("generatorOutput", 40, 1, 100000);
        GENERATOR_PUSH = s.comment("Most FE a Generator gives to the blocks around it per tick.").defineInRange("generatorPush", 1000, 1, 1000000);
        GENERATOR_CAPACITY = s.comment("FE a Generator stores.").defineInRange("generatorCapacity", 100000, 1000, 100000000);
        LAB_ENERGY = s.comment("FE a Genetic Laboratory stores.").defineInRange("labEnergy", 1000000, 1000, 100000000);
        LAB_ENERGY_INPUT = s.comment("Most FE a Genetic Laboratory takes in per tick.").defineInRange("labEnergyInput", 4000, 1, 100000000);
        CENTRIFUGE_ENERGY = s.comment("FE a Droplet Centrifuge stores.").defineInRange("centrifugeEnergy", 50000, 1000, 100000000);
        CENTRIFUGE_TANK = s.comment("Millibuckets of fluid a Droplet Centrifuge's tank holds.").defineInRange("centrifugeTank", 8000, 1000, 100000000);
        CENTRIFUGE_PUSH = s.comment("Most millibuckets a Droplet Centrifuge gives per tick to the tanks and pipes touching it (0: it only lets them take).",
                        "What they take out by themselves has no limit.")
                .defineInRange("centrifugePushRate", 1000, 0, 100000000);
        CENTRIFUGE_ENERGY_MULTIPLIER = s.comment("Multiplier on the FE every Droplet Centrifuge recipe takes (the recipes are data: data/<namespace>/recipe/*.json,",
                        "type antcolonies:centrifuging).")
                .defineInRange("centrifugeEnergyMultiplier", 1.0, 0, 1000);
        CENTRIFUGE_TIME_MULTIPLIER = s.comment("Multiplier on the time every Droplet Centrifuge recipe takes.")
                .defineInRange("centrifugeTimeMultiplier", 1.0, 0.01, 1000);
        s.pop();
        SERVER_SPEC = s.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        MAX_VISUAL_ANTS = c.comment("Most animated ants drawn in one Formicarium (they only show the colony; they never decide anything).")
                .defineInRange("maxVisualAnts", 40, 0, 120);
        STRUCTURE_ANTS = c.comment("Ants at work on and in the chambers.").define("structureAnts", true);
        PARTICLES = c.comment("Colony particles (soil, food, crystals, genetics).").define("particles", true);
        AMBIENT_SOUNDS = c.comment("Colony ambience and ant footsteps.").define("ambientSounds", true);
        VISUAL_DISTANCE = c.comment("Blocks from which the ants in a Formicarium and its chambers are no longer drawn.").defineInRange("visualDistance", 32.0, 4, 128);
        ANT_3D_MODELS = c.comment("Draw the ants on top of a Formicarium as 3D models up close. False draws them as 2D sprites like the ants in the",
                "tunnels: they look flatter but cost far less, which helps with many colonies in view.").define("ant3DModels", true);
        ANT_DETAIL_DISTANCE = c.comment("Blocks within which the ants on top of a Formicarium are 3D models (if ant3DModels is on); further away (where they are a pixel or",
                        "two) they are 2D sprites, which are far cheaper to draw.")
                .defineInRange("antDetailDistance", 8.0, 0, 128);
        DETAILED_COLONY_VIEW = c.comment("The Formicarium screen in Detailed Mode (exact numbers, rates per minute, efficiency) instead of Visual Mode",
                "(pictures, bars and short notes). The screen's mode button switches it and remembers the choice here.")
                .define("detailedColonyView", false);
        CLIENT_SPEC = c.build();
    }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SYNCED, SERVER_SPEC, FOLDER + "/server.toml");
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC, FOLDER + "/client.toml");
    }

    // --- Renamed keys ---

    public static void onConfigLoading(ModConfigEvent.Loading event) {
        migrate(event.getConfig(), true);
    }

    public static void onConfigReloading(ModConfigEvent.Reloading event) {
        migrate(event.getConfig(), false);
    }

    private static void migrate(ModConfig config, boolean loading) {
        ILoadedConfig loaded = config.getLoadedConfig();
        if (config.getSpec() != SERVER_SPEC || loaded == null) {
            return;
        }
        if (loading) {
            restoreFromBackup(config.getFullPath(), loaded.config());
        }
        if (migrateRenamedKeys(loaded.config())) {
            loaded.save();
        }
    }

    /**
     * The loader corrects a file before the load event and drops the keys the spec does not know; the backup it makes of a
     * file it had to correct (name-1.toml.bak, seconds old) still holds them, so the old values are read from there.
     */
    static void restoreFromBackup(Path file, CommentedConfig loaded) {
        if (file == null || file.getParent() == null) {
            return;
        }
        String base = file.getFileName().toString().replaceFirst("\\.toml$", "");
        try (Stream<Path> files = Files.list(file.getParent())) {
            Path newest = files.filter(p -> p.getFileName().toString().matches(Pattern.quote(base) + "-\\d+\\.toml\\.bak"))
                    .max(Comparator.comparingLong(p -> p.toFile().lastModified())).orElse(null);
            if (newest == null || System.currentTimeMillis() - newest.toFile().lastModified() > 60_000) {
                return;
            }
            CommentedConfig old;
            try (Reader reader = Files.newBufferedReader(newest)) {
                old = new TomlParser().parse(reader);
            }
            for (String path : RENAMED_KEYS) {
                if (old.contains(path) && !loaded.contains(path)) {
                    loaded.set(path, old.get(path));
                }
            }
        } catch (IOException | RuntimeException e) {
            // No backup, or one that does not read: the new keys keep their defaults.
        }
    }

    /** Moves the values of keys renamed before 1.0 to their new keys; true if the file changed. */
    private static final List<String> RENAMED_KEYS = List.of("production.chamberBaseCapacity", "production.chamberCapacityPerUpgrade");

    public static boolean migrateRenamedKeys(CommentedConfig config) {
        boolean changed = moveKey(config, "production.chamberBaseCapacity", "production.siteBaseCapacity", SITE_BASE_CAPACITY.getDefault());
        changed |= moveKey(config, "production.chamberCapacityPerUpgrade", "production.siteCapacityPerUpgrade", SITE_CAPACITY_PER_UPGRADE.getDefault());
        return changed;
    }

    /** The old value goes to the new key unless the player already changed that; the old key is dropped. */
    private static boolean moveKey(CommentedConfig config, String oldPath, String newPath, Number newDefault) {
        if (!config.contains(oldPath)) {
            return false;
        }
        Object old = config.get(oldPath);
        Object current = config.get(newPath);
        if (old instanceof Number && (current == null || current instanceof Number number && number.longValue() == newDefault.longValue())) {
            config.set(newPath, old);
        }
        config.remove(oldPath);
        return true;
    }

    public static double get(ModConfigSpec.DoubleValue value) {
        return SERVER_SPEC.isLoaded() ? value.getAsDouble() : value.getDefault();
    }

    public static int get(ModConfigSpec.IntValue value) {
        return SERVER_SPEC.isLoaded() ? value.getAsInt() : value.getDefault();
    }

    public static long get(ModConfigSpec.LongValue value) {
        return SERVER_SPEC.isLoaded() ? value.getAsLong() : value.getDefault();
    }

    public static boolean get(ModConfigSpec.BooleanValue value) {
        return SERVER_SPEC.isLoaded() ? value.getAsBoolean() : value.getDefault();
    }

    public static List<? extends String> strings(ModConfigSpec.ConfigValue<List<? extends String>> value) {
        return SERVER_SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static List<? extends Integer> get(ModConfigSpec.ConfigValue<List<? extends Integer>> value) {
        return SERVER_SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static int client(ModConfigSpec.IntValue value) {
        return CLIENT_SPEC.isLoaded() ? value.getAsInt() : value.getDefault();
    }

    public static boolean client(ModConfigSpec.BooleanValue value) {
        return CLIENT_SPEC.isLoaded() ? value.getAsBoolean() : value.getDefault();
    }

    public static double client(ModConfigSpec.DoubleValue value) {
        return CLIENT_SPEC.isLoaded() ? value.getAsDouble() : value.getDefault();
    }

    public static int simulationUpgradeMinutes(int tier) {
        List<? extends Integer> list = get(SIMULATION_UPGRADE_MINUTES);
        return tier <= 0 || list.isEmpty() ? 0 : list.get(Math.min(tier, list.size()) - 1);
    }

    /** The extra reach in percent of one Range Upgrade of tier 1 to 3 (tier 4 has no percentage: it reaches any distance). */
    public static int rangeUpgradePercent(int tier) {
        List<? extends Integer> list = get(RANGE_UPGRADE_PERCENT);
        return tier <= 0 || tier >= UpgradeType.MAX_TIER || list.isEmpty() ? 0 : list.get(Math.min(tier, list.size()) - 1);
    }

    /** How much faster, in percent, a Formicarium's Breeding Upgrades of this many tiers grow its Queen and earn stages. */
    public static int breedingGrowthPercent(int tier) {
        List<? extends Integer> list = get(BREEDING_GROWTH_PERCENT);
        return tier <= 0 || list.isEmpty() ? 0 : list.get(Math.min(tier, list.size()) - 1);
    }

    /** The same as a speed: 1 is normal, 2 twice as fast. */
    public static double breedingGrowthSpeed(int tier) {
        return 1 + breedingGrowthPercent(tier) / 100.0;
    }

    private AntConfig() {}
}
