package com.antcolonies.colony.simulation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.colony.breeding.QueenRearing;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ColonyAccess;
import com.antcolonies.colony.model.ColonyLayout;
import com.antcolonies.colony.model.ColonyStatus;
import com.antcolonies.colony.model.Founding;
import com.antcolonies.colony.model.ForagingMode;
import com.antcolonies.colony.expedition.Expedition;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.colony.genetics.Genome;
import com.antcolonies.colony.genetics.Genetics;
import com.antcolonies.colony.genetics.Mutation;
import com.antcolonies.colony.genetics.Trait;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.colony.resource.ColonyStorage;
import com.antcolonies.colony.resource.MobLoot;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.SpeciesOutput;
import com.antcolonies.colony.upgrade.SpeciesUpgradeKind;
import com.antcolonies.colony.upgrade.UpgradeType;

import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** One simulation step of a colony, {@code dt} minutes long, worked out from the colony's numbers and its connected structures. */
public final class ColonySimulator {
    /** At most this many finds per site and step, so a long catch-up can't stall the server; what is over waits for the next steps. */
    public static final int MAX_ROLLS = 256;
    /** Loot tables hunts have rolled since the server started; the game tests read it. */
    private static long huntLootRolls;

    /** A Terrarium alone has room for at least this many larvae, however small its capacity is set. */
    private static final double MIN_LARVAE_CAPACITY = 20;
    /** Each Population Upgrade tier in a Nest Chamber adds half the chamber's room again. */
    public static final double NEST_ROOM_PER_UPGRADE = 0.5;

    /** Health lost in a fully wrong climate, before the Queen's Environmental Resistance. */
    private static final double CLIMATE_HEALTH_LOSS = 0.5;
    /** The share of that loss the highest Environmental Resistance takes off: a wrong climate always costs something. */
    private static final double MAX_CLIMATE_RESISTANCE = 0.8;
    /** A climate loss smaller than this shows no warning. */
    private static final double CLIMATE_WARNING = 0.05;
    /** Health lost with no workers on maintenance; less in step with the share that are. */
    private static final double NEGLECT_HEALTH_LOSS = 0.4;
    /** Health lost while the colony starves. */
    private static final double STARVING_HEALTH_LOSS = 0.4;
    /** Health changes by at most this much a minute: ten minutes from full health to none. */
    private static final double HEALTH_CHANGE_PER_MINUTE = 0.1;
    /** Below this the colony shows Low Health. */
    private static final double LOW_HEALTH = 0.5;
    /** A fed colony works off its starved minutes twice as fast as it gained them. */
    private static final double STARVATION_RECOVERY = 2;
    /** Laying holds a colony back when the adults its eggs keep up (eggs a minute x lifespan) fill less than this share of its room... */
    private static final double LAYING_LIMIT_ROOM = 0.95;
    /** ...and its adults have grown to this share of that level: from here on they only replace the old. */
    private static final double LAYING_LIMIT_REACHED = 0.9;

    /** Stage 4 needs a species of tier 1 or higher, or a Queen whose traits average this level. */
    public static final double STAGE_FOUR_QUEEN_LEVEL = 5;
    /** A colony this share short of its next stage earns it in stageEarnMinutes; twice as short takes four times as long. */
    private static final double EARN_SHORT_STEP = 0.05;
    /** At its limit: its adults have reached this share of what its room and laying allow. */
    private static final double EARN_AT_LIMIT = 0.9;
    /** It keeps an earned stage while it keeps this share of the adults it earned it with. */
    private static final double EARN_KEEP = 0.9;
    /** Of the chitin a Foraging Site finds, the share that is Hardened Chitin at stage 2, and from stage 3 on. */
    private static final double HARDENED_CHITIN_STAGE_TWO = 0.1;
    private static final double HARDENED_CHITIN_STAGE_THREE = 0.25;
    /** In the Nether or the End, the share that is that dimension's chitin (Infernal or Void). */
    private static final double DIMENSIONAL_CHITIN = 0.3;
    /** Each Hunting Upgrade tier makes a Hunting Ground's hunters a quarter stronger. */
    public static final double HUNTING_UPGRADE_STRENGTH = 0.25;
    /** Each tier of a species' Efficiency upgrade adds this much to the weight of its rare finds. */
    private static final double RARE_FINDS_PER_EFFICIENCY_TIER = 0.15;
    /** What hunters of species without their own list hunt. */
    public static final List<AntSpecies.Combat.Target> DEFAULT_TARGETS = List.of(
            new AntSpecies.Combat.Target(EntityTypes.ZOMBIE.builtInRegistryHolder(), 30),
            new AntSpecies.Combat.Target(EntityTypes.SKELETON.builtInRegistryHolder(), 25),
            new AntSpecies.Combat.Target(EntityTypes.SPIDER.builtInRegistryHolder(), 25),
            new AntSpecies.Combat.Target(EntityTypes.CREEPER.builtInRegistryHolder(), 15),
            new AntSpecies.Combat.Target(EntityTypes.SLIME.builtInRegistryHolder(), 5));

    /** Everything a step needs, worked out once at its start. */
    static final class Step {
        final ServerLevel level;
        final TerrariumBlockEntity terrarium;
        final Colony colony;
        final AntSpecies species;
        final @Nullable AntSpecies former;
        final Genome genome;
        final Mutation.MutationEffects effects;
        final Map<StructureKind, List<StructureBlockEntity>> sites = new EnumMap<>(StructureKind.class);
        final RandomSource random;
        final double dt;
        int status;
        double healthFactor;
        double foodFactor = 1;
        /** Speed of the jobs that bring food in (farming, hunting): never below hungryFoodWorkFactor. */
        double foodWork = 1;
        /** Work per assigned ant, per kind of job: diminishing returns over all the colony's sites of that kind. */
        final Map<StructureKind, Double> perAnt = new EnumMap<>(StructureKind.class);
        @Nullable Allocation allocation;
        /** Hunters lost in this step's hunts. */
        int killed;
        private ColonyStorage.@Nullable Stores stores;

        Step(ServerLevel level, TerrariumBlockEntity terrarium, AntSpecies species, @Nullable AntSpecies former, double dt) {
            this.level = level;
            this.terrarium = terrarium;
            this.colony = terrarium.colony();
            this.species = species;
            this.former = former;
            Genome queenGenome = colony.queen() != null ? colony.queen().genome() : null;
            this.genome = queenGenome != null ? queenGenome : Genome.basic(colony.species());
            this.effects = Genetics.effects(genome, level.registryAccess());
            this.random = level.getRandom();
            this.dt = dt;
        }

        List<StructureBlockEntity> of(StructureKind kind) {
            return sites.getOrDefault(kind, List.of());
        }

        /** The colony's stores for this step's finds, looked up at the first find. */
        ColonyStorage.Stores stores() {
            if (stores == null) {
                List<StructureBlockEntity> siteStores = new ArrayList<>();
                for (StructureKind kind : StructureKind.SITE_STORES) {
                    siteStores.addAll(of(kind));
                }
                stores = ColonyStorage.stores(level, colony, of(StructureKind.STORAGE), siteStores);
            }
            return stores;
        }

        private @Nullable List<Expedition> expeditions;

        List<Expedition> expeditions() {
            if (expeditions == null) {
                expeditions = Expedition.all(level.registryAccess());
            }
            return expeditions;
        }

        @Nullable Expedition expedition(StructureKind kind) {
            for (Expedition expedition : expeditions()) {
                if (expedition.site() == kind) {
                    return expedition;
                }
            }
            return null;
        }

        int count(StructureKind kind) {
            return of(kind).size();
        }

        int tiers(StructureKind kind, UpgradeType type) {
            int sum = 0;
            for (StructureBlockEntity site : of(kind)) {
                sum += site.upgradeTier(type);
            }
            return sum;
        }

        double trait(Trait trait) {
            return genome.multiplier(trait);
        }

        /** A site's ants as effective workers: their share of the colony's total on this kind of job, after diminishing returns. */
        double effective(Allocation.Site site) {
            double share = perAnt.computeIfAbsent(site.kind(), kind -> {
                double total = 0;
                if (allocation != null) {
                    for (Allocation.Site other : allocation.of(kind)) {
                        total += other.assigned();
                    }
                }
                return ProductionMath.perAnt(total);
            });
            return site.assigned() * share;
        }
    }

    private record Capacity(double adults, double larvae, double food) {}

    /** A step's food per minute: what the farms grew and what the colony eats. */
    private record FoodFlow(double farmed, double consumption) {}

    /** What the working chambers did: finds and hunts per minute, and the food from what the hunters caught. */
    private record Work(double finds, double hunts, double hunted) {}

    public static long huntLootRolls() {
        return huntLootRolls;
    }

    public static void step(TerrariumBlockEntity terrarium, ServerLevel level, double dt) {
        Colony colony = terrarium.colony();
        // The Production page divides finds by these minutes, so a catch-up's finds don't read as a minute's.
        colony.production().addMinutes(level.getGameTime(), dt);
        AntSpecies species = ModRegistries.species(level.registryAccess(), colony.species());
        if (species == null) {
            ColonyAccess.finish(colony, 1, ColonyStatus.UNKNOWN_SPECIES.bit(), Colony.Stats.NONE, Colony.Activity.NONE, List.of(), 0);
            return;
        }
        AntSpecies former = colony.formerSpecies() == null ? null : ModRegistries.species(level.registryAccess(), colony.formerSpecies());
        Step step = new Step(level, terrarium, species, former, dt);
        ColonyLayout layout = colony.layout();
        collectSites(step, layout);
        // Chambers exactly as near to another Terrarium join neither colony, and say so.
        for (BlockPos pos : layout.contested()) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof StructureBlockEntity shared) {
                shared.markContested();
            }
        }

        Capacity capacity = capacity(step);
        // Food from items: the Terrarium's feed slot.
        FoodIntake.Result intake = FoodIntake.take(step, capacity.food());

        double adults = colony.exactAdults();
        int maintenanceNeeded = adults <= 0 ? 0 : (int) Math.ceil(adults * AntConfig.get(AntConfig.MAINTENANCE_FRACTION));
        int workerCount = (int) Math.floor(ColonyAccess.workers(colony));
        int maintenance = Math.min(workerCount, maintenanceNeeded);
        boolean starving = ColonyAccess.starvedMinutes(colony) > 0;
        updateHealth(step, maintenance, maintenanceNeeded, starving);
        applyHunger(step, starving);
        checkFounding(step);

        Allocation allocation = Allocation.allocate(step, workerCount - maintenance);
        step.allocation = allocation;

        FoodFlow food = settleFood(step, allocation, maintenance, capacity.food());
        Breeding.Result bred = breed(step, capacity);
        double deaths = Breeding.deaths(step);
        Work work = workSites(step, allocation, capacity.food());
        for (StructureBlockEntity chamber : step.of(StructureKind.QUEEN_CHAMBER)) {
            QueenRearing.tick(step.level, colony, step.species, chamber, step.dt, step.foodFactor);
        }

        int stage = earnStage(step, stage(step, colony.exactAdults()), capacity, bred, starving);
        growQueen(step, stage);
        noteProblems(step, allocation, bred, starving, capacity);

        double adultsNow = Math.max(1, colony.exactAdults());
        Colony.Activity activity = new Colony.Activity(
                (float) (StructureKind.FORAGING_KINDS.stream().mapToInt(allocation::assigned).sum() / adultsNow),
                (float) (allocation.assigned(StructureKind.HUNTING_GROUND) / adultsNow),
                (float) (allocation.assigned(StructureKind.HARVESTING_SITE) / adultsNow),
                (float) (allocation.assigned(StructureKind.LIQUID_CHAMBER) / adultsNow),
                (float) (maintenance / adultsNow),
                (float) Math.max(0, 1 - (allocation.assignedWorkers() + maintenance) / adultsNow),
                intake.food() > 0 || food.farmed() > 0 || work.hunted() > 0, starving, bred.eggs() > 0);
        int structureCount = step.sites.values().stream().mapToInt(List::size).sum();
        Colony.Stats stats = new Colony.Stats(bred.eggs() / step.dt, bred.raised() / step.dt,
                food.farmed() + (intake.food() + work.hunted()) / step.dt,
                food.consumption(), work.finds(), work.hunts(), (deaths + step.killed) / step.dt, (long) capacity.adults(), (long) capacity.larvae(),
                capacity.food(), structureCount, intake.food() / step.dt);
        ColonyAccess.finish(colony, stage, step.status, stats, activity, allocation.assignments(), maintenance);
        ColonyAccess.setFoodFactor(colony, step.foodFactor);
        colony.history().sample(level.getGameTime(), colony);
        // Structures show their part of the colony's state (problems that concern them, and the link itself).
        for (List<StructureBlockEntity> list : step.sites.values()) {
            for (StructureBlockEntity site : list) {
                site.linkTo(terrarium.getBlockPos(), step.status);
            }
        }
    }

    private static Capacity capacity(Step step) {
        int terrariumPopulation = step.terrarium.upgradeTier(UpgradeType.POPULATION);
        long maxPopulation = AntConfig.get(AntConfig.MAX_COLONY_POPULATION);
        double adultCapacity = AntConfig.get(AntConfig.TERRARIUM_CAPACITY)
                + AntConfig.get(AntConfig.TERRARIUM_CAPACITY_PER_UPGRADE) * (double) terrariumPopulation;
        double larvaeCapacity = Math.max(MIN_LARVAE_CAPACITY, AntConfig.get(AntConfig.TERRARIUM_CAPACITY) / 2.0);
        for (StructureBlockEntity nest : step.of(StructureKind.NEST_CHAMBER)) {
            double room = 1 + NEST_ROOM_PER_UPGRADE * nest.upgradeTier(UpgradeType.POPULATION);
            adultCapacity += AntConfig.get(AntConfig.NEST_ADULT_CAPACITY) * room;
            larvaeCapacity += AntConfig.get(AntConfig.NEST_LARVAE_CAPACITY) * room;
        }
        adultCapacity = Math.min(maxPopulation, adultCapacity);
        double foodCapacity = AntConfig.get(AntConfig.TERRARIUM_FOOD_CAPACITY);
        for (StructureBlockEntity storage : step.of(StructureKind.STORAGE)) {
            // In long: the config allows up to Integer.MAX_VALUE, times the upgrade tiers.
            foodCapacity += (long) AntConfig.get(AntConfig.STORAGE_FOOD_CAPACITY) * (1 + storage.upgradeTier(UpgradeType.STORAGE));
        }
        return new Capacity(adultCapacity, larvaeCapacity, foodCapacity);
    }

    private static void updateHealth(Step step, int maintenance, int maintenanceNeeded, boolean starving) {
        Colony colony = step.colony;
        double resistance = (step.trait(Trait.ENVIRONMENTAL_RESISTANCE) - Trait.multiplier(Trait.MIN_LEVEL))
                / Math.max(0.0001, Trait.multiplier(Trait.maxLevel()) - Trait.multiplier(Trait.MIN_LEVEL));
        resistance = Math.clamp(resistance, 0, 1) * MAX_CLIMATE_RESISTANCE;
        double mismatch = step.terrarium.climateMismatch(step.species.climate());
        boolean tooCold = step.terrarium.tooCold(step.species.climate());
        if (tooCold && step.effects.coldResistant() || !tooCold && step.effects.heatResistant()) {
            mismatch = 0;
        }
        double climatePenalty = mismatch * CLIMATE_HEALTH_LOSS * (1 - resistance);
        if (climatePenalty > CLIMATE_WARNING) {
            step.status |= ColonyStatus.CLIMATE.bit();
        }
        double maintenancePenalty = maintenanceNeeded == 0 ? 0 : NEGLECT_HEALTH_LOSS * (1 - maintenance / (double) maintenanceNeeded);
        double targetHealth = Math.clamp(1 - climatePenalty - maintenancePenalty - (starving ? STARVING_HEALTH_LOSS : 0), 0, 1);
        double health = ColonyAccess.health(colony);
        double change = HEALTH_CHANGE_PER_MINUTE * step.dt;
        health += Math.clamp(targetHealth - health, -change, change);
        ColonyAccess.setHealth(colony, health);
        if (health < LOW_HEALTH) {
            step.status |= ColonyStatus.LOW_HEALTH.bit();
        }
        step.healthFactor = ProductionMath.healthFactor(health);
    }

    /** Food holds up work, laying and growth. What the colony ate per minute in its last step tells how long the food lasts. */
    private static void applyHunger(Step step, boolean starving) {
        Colony colony = step.colony;
        double lowFood = lowFoodFactor(ColonyAccess.food(colony), colony.stats().foodOut());
        step.foodFactor = starving ? AntConfig.get(AntConfig.STARVED_FACTOR) : lowFood;
        if (!starving && lowFood < 0.999) {
            step.status |= ColonyStatus.LOW_FOOD.bit();
        }
        // The jobs that bring food in keep going while food is short, so a hungry colony can always feed itself again.
        step.foodWork = Math.max(step.foodFactor, AntConfig.get(AntConfig.HUNGRY_FOOD_WORK));
    }

    private static void checkFounding(Step step) {
        Colony colony = step.colony;
        if (colony.founding() == Founding.FEEDING && ColonyAccess.food(colony) >= foundingFood() - 0.5) {
            ColonyAccess.beginFoundingBrood(colony);
        }
        if (colony.founding().active()) {
            step.status |= ColonyStatus.FOUNDING.bit();
        }
    }

    /** The farms' food comes in and the colony eats; what it couldn't eat counts as starved minutes. */
    private static FoodFlow settleFood(Step step, Allocation allocation, int maintenance, double foodCapacity) {
        Colony colony = step.colony;
        double farmed = 0;
        for (Allocation.Site site : allocation.of(StructureKind.HARVESTING_SITE)) {
            farmed += Farming.food(step, site);
        }
        double consumption = foodUse(step, allocation, maintenance);
        double food = ColonyAccess.food(colony) + farmed * step.dt;
        double eaten = consumption * step.dt;
        double starvedMinutes = ColonyAccess.starvedMinutes(colony);
        if (food >= eaten) {
            food -= eaten;
            starvedMinutes = Math.max(0, starvedMinutes - step.dt * STARVATION_RECOVERY);
        } else {
            // Ran out partway through the step.
            double fedShare = eaten <= 0 ? 1 : food / eaten;
            food = 0;
            starvedMinutes += step.dt * (1 - fedShare);
        }
        // Farming can't fill past the food room, but food already over it (an unloaded Storage shrank the room) is kept.
        food = Math.min(food, Math.max(foodCapacity, ColonyAccess.food(colony)));
        if (starvedMinutes > 0) {
            step.status |= ColonyStatus.STARVING.bit() | ColonyStatus.NO_FOOD.bit();
        } else if (food <= 0 && consumption > 0) {
            step.status |= ColonyStatus.NO_FOOD.bit();
        }
        ColonyAccess.setFood(colony, food, starvedMinutes);
        return new FoodFlow(farmed, consumption);
    }

    private static Breeding.Result breed(Step step, Capacity capacity) {
        Colony colony = step.colony;
        Breeding.Result bred = Breeding.run(step, capacity.adults(), capacity.larvae());
        if (colony.founding() == Founding.BROOD
                && ColonyAccess.countFoundingRaised(colony, bred.raised()) >= AntConfig.get(AntConfig.FOUNDING_WORKERS)) {
            ColonyAccess.completeFounding(colony);
        }
        return bred;
    }

    private static Work workSites(Step step, Allocation allocation, double foodCapacity) {
        Colony colony = step.colony;
        double finds = 0;
        double hunts = 0;
        double hunted = 0;
        for (StructureKind kind : StructureKind.FORAGING_KINDS) {
            for (Allocation.Site site : allocation.of(kind)) {
                Scavenging.run(step, site);
                finds += site.rate();
            }
        }
        for (Allocation.Site site : allocation.of(StructureKind.HUNTING_GROUND)) {
            // Hunters feed on what they catch: food for the colony, besides the mobs' loot.
            hunted += Hunting.run(step, site) * AntConfig.get(AntConfig.HUNT_FOOD);
            hunts += site.rate();
        }
        if (hunted > 0) {
            ColonyAccess.setFood(colony, Math.max(ColonyAccess.food(colony), Math.min(foodCapacity, ColonyAccess.food(colony) + hunted)),
                    ColonyAccess.starvedMinutes(colony));
        }
        for (Allocation.Site site : allocation.of(StructureKind.HARVESTING_SITE)) {
            Farming.harvest(step, site);
        }
        for (Allocation.Site site : allocation.of(StructureKind.LIQUID_CHAMBER)) {
            // Liquid Ants: droplets of their fluid, counted with the finds.
            Liquids.run(step, site);
            finds += site.rate();
        }
        allocation.publish(step);
        if (!step.of(StructureKind.STORAGE).isEmpty()) {
            for (StructureKind kind : StructureKind.SITE_STORES) {
                for (StructureBlockEntity site : step.of(kind)) {
                    if (!site.isEmpty()) {
                        step.stores().moveToStorage(site);
                    }
                }
            }
        }
        return new Work(finds, hunts, hunted);
    }

    private static void growQueen(Step step, int stage) {
        Colony colony = step.colony;
        if (colony.queen() == null) {
            return;
        }
        List<Trait> raised = new ArrayList<>();
        QueenData grown = colony.queen().growTo(stage, step.dt * growthSpeed(step), step.random, raised, trait -> useful(step, trait));
        if (grown != colony.queen()) {
            ColonyAccess.growQueen(colony, grown);
            if (!raised.isEmpty()) {
                step.terrarium.queenGrew(step.level, grown.grown(), raised);
            }
        }
    }

    /** How much faster the Formicarium's own Breeding Upgrades grow its Queen and earn stages: 1 is normal speed. */
    private static double growthSpeed(Step step) {
        return AntConfig.breedingGrowthSpeed(step.terrarium.upgradeTier(UpgradeType.BREEDING));
    }

    /** Whether a Queen's trait changes what her species does: growing raises those first. */
    private static boolean useful(Step step, Trait trait) {
        AntSpecies species = step.species;
        return switch (trait) {
            case WORKER_PRODUCTIVITY -> forages(step);
            case GATHERING_EFFICIENCY -> forages(step) || species.canFarm() && !species.farming().harvest().isEmpty();
            case SOLDIER_STRENGTH -> species.canHunt();
            case FARMER_PRODUCTIVITY -> species.canFarm();
            case SPECIALIZATION -> rareFinds(step);
            default -> true;
        };
    }

    /** Whether its workers bring finds: from Foraging Sites, on expeditions, or as droplets. */
    private static boolean forages(Step step) {
        AntSpecies species = step.species;
        return species.makesLiquid() || !species.liquidOnly() && (!species.production().outputs().isEmpty() || !expeditionsOf(step).isEmpty());
    }

    /** Whether anything it finds or harvests is a rare find, which Specialization makes more of. */
    private static boolean rareFinds(Step step) {
        AntSpecies species = step.species;
        if (species.canFarm() && species.farming().harvest().stream().anyMatch(SpeciesOutput::special)) {
            return true;
        }
        if (species.liquidOnly()) {
            return false;
        }
        return species.production().outputs().stream().anyMatch(SpeciesOutput::special) || expeditionsOf(step).stream()
                .anyMatch(expedition -> expedition.outputsFor(step.colony.species()).stream().anyMatch(SpeciesOutput::special));
    }

    /** The expeditions the colony's species goes on. */
    private static List<Expedition> expeditionsOf(Step step) {
        return step.expeditions().stream().filter(expedition -> expedition.adapted(step.level.registryAccess(), step.colony.species())).toList();
    }

    private static void noteProblems(Step step, Allocation allocation, Breeding.Result bred, boolean starving, Capacity capacity) {
        Colony colony = step.colony;
        if (colony.queen() == null) {
            step.status |= ColonyStatus.NO_QUEEN.bit();
        }
        // Only a site that wants ants and gets none: sites turned off, paused or of no use to the species want none.
        if (allocation.all().stream().anyMatch(site -> ColonyStatus.NO_WORKERS.in(site.status()))) {
            step.status |= ColonyStatus.NO_WORKERS.bit();
        }
        if (step.count(StructureKind.NEST_CHAMBER) == 0 && colony.queen() != null) {
            step.status |= ColonyStatus.NO_NEST_CHAMBER.bit();
        }

        if (bred.full()) {
            step.status |= ColonyStatus.POPULATION_FULL.bit();
        }
        if (bred.specialShort()) {
            step.status |= ColonyStatus.NO_SPECIAL_FOOD.bit();
        }
        if (colony.queen() != null && !colony.founding().active() && !bred.full() && !bred.specialShort()) {
            // Where old age takes as many adults as the brood brings: below the room, laying is what holds the colony back.
            double level = Breeding.levelOff(step, bred.eggs() / step.dt);
            if (level < capacity.adults() * LAYING_LIMIT_ROOM && colony.exactAdults() >= level * LAYING_LIMIT_REACHED) {
                step.status |= ColonyStatus.LAYING_LIMITED.bit();
            }
        }
        if (allocation.assignedWorkers() > 0 && !starving) {
            step.status |= ColonyStatus.WORKING.bit();
        }
    }

    private static void collectSites(Step step, ColonyLayout layout) {
        for (Map.Entry<StructureKind, List<BlockPos>> entry : layout.structures().entrySet()) {
            List<StructureBlockEntity> found = new ArrayList<>();
            for (BlockPos pos : entry.getValue()) {
                if (step.level.isLoaded(pos) && step.level.getBlockEntity(pos) instanceof StructureBlockEntity site
                        && site.kind() == entry.getKey()) {
                    found.add(site);
                }
            }
            if (!found.isEmpty()) {
                step.sites.put(entry.getKey(), found);
            }
        }
    }

    public static double foundingFood() {
        return AntConfig.get(AntConfig.FOUNDING_FOOD_SHARE) * AntConfig.get(AntConfig.TERRARIUM_FOOD_CAPACITY);
    }

    /** How a colony's food holds up its work: 1 with enough left for a while, falling evenly as the food runs out. */
    public static double lowFoodFactor(double food, double perMinute) {
        double minutes = AntConfig.get(AntConfig.LOW_FOOD_MINUTES);
        if (minutes <= 0 || perMinute <= 0) {
            return 1;
        }
        double left = food / perMinute;
        if (left >= minutes) {
            return 1;
        }
        double low = AntConfig.get(AntConfig.LOW_FOOD_FACTOR);
        return low + (1 - low) * Math.max(0, left) / minutes;
    }

    /** Food per minute the whole colony eats right now. */
    private static double foodUse(Step step, Allocation allocation, int maintenance) {
        Colony colony = step.colony;
        double worker = AntConfig.get(AntConfig.WORKER_FOOD);
        double hunter = AntConfig.get(AntConfig.HUNTER_FOOD);
        double idle = AntConfig.get(AntConfig.IDLE_ACTIVITY);
        int terrariumTiers = step.terrarium.upgradeTier(UpgradeType.FOOD_EFFICIENCY);
        // A founding Queen waiting for her food lives on her own reserves, as real founding Queens do.
        double use = colony.queen() != null && colony.founding() != Founding.FEEDING ? AntConfig.get(AntConfig.QUEEN_FOOD) : 0;
        use += maintenance * worker;
        double idleWorkers = Math.max(0, ColonyAccess.workers(colony) - maintenance - allocation.assignedWorkers());
        use += idleWorkers * worker * idle;
        use += ColonyAccess.larvae(colony) * AntConfig.get(AntConfig.LARVA_FOOD);
        use *= ProductionMath.foodSaving(terrariumTiers);
        for (Allocation.Site site : allocation.all()) {
            double saving = site.entity().upgradeTier(UpgradeType.FOOD_EFFICIENCY)
                    + site.entity().speciesUpgradeTier(colony.species(), SpeciesUpgradeKind.EFFICIENCY);
            // The site's saving and the Formicarium's together: never more than 75%.
            use += site.assigned() * (site.kind() == StructureKind.HUNTING_GROUND ? hunter : worker) * ProductionMath.foodSaving(saving, terrariumTiers);
        }
        double efficiency = step.trait(Trait.FOOD_EFFICIENCY);
        // A colony changing species eats as its two kinds of adults do, each by its share.
        use *= mixed(step, species -> species.diet().consumption()) / Math.max(0.01, efficiency) * step.effects.food();
        return use;
    }

    /** The colony stage, 1 to 4: decides which outputs appear and how the Terrarium looks. */
    static int stage(Step step, double adults) {
        List<? extends Integer> thresholds = AntConfig.get(AntConfig.STAGE_POPULATIONS);
        int two = thresholds.size() > 0 ? thresholds.get(0) : 100;
        int three = thresholds.size() > 1 ? thresholds.get(1) : 1000;
        int four = thresholds.size() > 2 ? thresholds.get(2) : 5000;
        int stage = 1;
        if (adults >= two) {
            stage = 2;
            if (adults >= three) {
                stage = 3;
                if (adults >= four && (step.species.tier() >= 1 || step.genome.averageLevel() >= STAGE_FOUR_QUEEN_LEVEL)) {
                    stage = 4;
                }
            }
        }
        return stage;
    }

    /** The adults stage 2, 3 or 4 needs. */
    static int stageAdults(int stage) {
        List<? extends Integer> thresholds = AntConfig.get(AntConfig.STAGE_POPULATIONS);
        int[] fallback = {100, 1000, 5000};
        int index = Math.clamp(stage - 2, 0, 2);
        return thresholds.size() > index ? thresholds.get(index) : fallback[index];
    }

    /**
     * A colony that can't grow into its next stage (room or laying stops it, or a basic species' Queen is short of stage
     * 4's genetics) earns it over time: the further short, the longer. Returns the stage it has now.
     */
    private static int earnStage(Step step, int natural, Capacity capacity, Breeding.Result bred, boolean starving) {
        Colony colony = step.colony;
        double adults = colony.exactAdults();
        int earned = colony.earnedStage();
        double earnedAdults = ColonyAccess.earnedAdults(colony);
        if (earned <= natural || adults < earnedAdults * EARN_KEEP) {
            earned = 0;
            earnedAdults = 0;
        }
        // Without her Queen (out at the laboratory) the colony doesn't have the stage, but keeps it for her return.
        int stage = Math.max(natural, colony.queen() == null ? 0 : earned);
        // Progress counts towards the stage after this one: a new stage starts it again.
        double progress = stage == ColonyAccess.stage(colony) ? colony.earnProgress() : 0;
        double minutes = AntConfig.get(AntConfig.STAGE_EARN_MINUTES);
        double left = -1;
        if (stage < 4 && minutes > 0 && adults >= 1 && colony.queen() != null && !colony.founding().active() && !starving && !bred.specialShort()) {
            int next = stage + 1;
            double needed = stageAdults(next);
            // A basic species' Queen is short of stage 4 by her genetics, as a colony is short by its adults.
            double genes = next == 4 && step.species.tier() < 1 ? Math.min(1, step.genome.averageLevel() / STAGE_FOUR_QUEEN_LEVEL) : 1;
            double limit = Math.min(capacity.adults(), Breeding.levelOff(step, Breeding.layingRate(step)));
            boolean atLimit = adults >= EARN_AT_LIMIT * Math.min(limit, needed);
            if (atLimit && (limit < needed || genes < 1)) {
                double share = Math.min(1, adults / needed) * genes;
                double time = minutes * Math.pow((1 - share) / EARN_SHORT_STEP, 2);
                double speed = growthSpeed(step);
                progress = time <= 0 ? 1 : progress + step.dt * speed / time;
                if (progress >= 1) {
                    stage = next;
                    earned = next;
                    earnedAdults = adults;
                    progress = 0;
                } else {
                    left = (1 - progress) * time / speed;
                }
            }
        }
        ColonyAccess.setEarning(colony, earned, earnedAdults, progress, left);
        return stage;
    }

    // --- The working chambers ---

    static final class Scavenging {
        static double run(Step step, Allocation.Site site) {
            if (site.assigned() <= 0) {
                return 0;
            }
            StructureBlockEntity entity = site.entity();
            Identifier speciesId = step.colony.species();
            double bonus = ProductionMath.bonus(step.trait(Trait.WORKER_PRODUCTIVITY) * step.effects.production()
                    * ProductionMath.speed(entity.upgradeTier(UpgradeType.SPEED))
                    * (1 + AntConfig.get(AntConfig.SPECIES_UPGRADE_BONUS) * entity.speciesUpgradeTier(speciesId, SpeciesUpgradeKind.EXTRACTION)));
            if (entity.kind().expedition()) {
                // A Nether or End Foraging Site: its workers bring back the expedition's finds, not the species' own.
                Expedition expedition = step.expedition(entity.kind());
                if (expedition == null) {
                    return 0;
                }
                // Weak ants bring less of the dimension's loot: the pace of their tier.
                double rate = AntConfig.get(AntConfig.EXPEDITION_ROLLS) * expedition.rate() * mixed(step, Expedition::pace) * step.effective(site)
                        * bonus * step.healthFactor * step.foodFactor;
                site.setRate(rate);
                // Former ants bring their own species' expedition finds, and none if they aren't adapted to it.
                Identifier formerId = step.colony.formerSpecies();
                boolean formerGoes = formerId != null && expedition.adapted(step.level.registryAccess(), formerId);
                return rollOutputs(step, entity, rate, site, from -> from == step.species ? expedition.outputsFor(speciesId)
                        : formerGoes ? expedition.outputsFor(formerId) : List.of(), false, ForagingMode.BALANCED);
            }
            double rate = AntConfig.get(AntConfig.SCAVENGE_ROLLS) * mixed(step, species -> species.production().rate()) * step.effective(site)
                    * bonus * step.healthFactor * step.foodFactor;
            site.setRate(rate);
            ForagingMode wanted = entity.mode();
            ForagingMode mode = wanted;
            if (wanted != ForagingMode.BALANCED && step.species.production().outputs().stream()
                    .noneMatch(output -> output.minStage() <= ColonyAccess.stage(step.colony) && output.available() && wanted.wants(output))) {
                // Nothing of the kind it looks for: it gathers as if Balanced, and says so.
                site.addStatus(ColonyStatus.NOTHING_TO_FOCUS);
                mode = ForagingMode.BALANCED;
            }
            double rolls = rollOutputs(step, entity, rate, site, from -> from.production().outputs(), false, mode);
            trail(step, entity, (int) rolls);
            chitin(step, entity, (int) rolls);
            return rolls;
        }

        /** Now and then a find comes back with chitin: one chance per find, the kind by colony stage and dimension. */
        static void chitin(Step step, StructureBlockEntity entity, int rolls) {
            double chance = AntConfig.get(AntConfig.CHITIN_FIND_CHANCE);
            if (rolls <= 0 || chance <= 0) {
                return;
            }
            int stage = ColonyAccess.stage(step.colony);
            double hardened = stage >= 3 ? HARDENED_CHITIN_STAGE_THREE : stage == 2 ? HARDENED_CHITIN_STAGE_TWO : 0;
            Item dimensional = step.level.dimension() == Level.NETHER
                    ? ModItems.INFERNAL_CHITIN.get()
                    : step.level.dimension() == Level.END ? ModItems.VOID_CHITIN.get() : null;
            double dimensionalShare = dimensional != null ? DIMENSIONAL_CHITIN : 0;
            int[] counts = new int[3];
            for (int i = 0; i < rolls; i++) {
                if (step.random.nextDouble() >= chance) {
                    continue;
                }
                double kind = step.random.nextDouble();
                if (kind < dimensionalShare) {
                    counts[2]++;
                } else if (kind < dimensionalShare + hardened) {
                    counts[1]++;
                } else {
                    counts[0]++;
                }
            }
            Item[] items = {ModItems.CHITIN_PLATE.get(),
                    ModItems.HARDENED_CHITIN.get(), dimensional};
            for (int k = 0; k < 3; k++) {
                if (counts[k] <= 0 || items[k] == null) {
                    continue;
                }
                ItemStack stack = new ItemStack(items[k], counts[k]);
                if (step.stores().canFit(stack)) {
                    step.stores().insert(stack, entity);
                    ColonyAccess.countFound(step.colony, counts[k]);
                }
            }
        }

        /**
         * A colony living in another dimension sometimes finds that dimension's trail pheromone: one chance per find.
         * Ants adapted to a dimension find its pheromone away from it too, far more rarely.
         */
        private static void trail(Step step, StructureBlockEntity entity, int rolls) {
            if (rolls <= 0) {
                return;
            }
            for (Expedition expedition : step.expeditions()) {
                if (expedition.trail().isEmpty()) {
                    continue;
                }
                Expedition.Trail trail = expedition.trail().get();
                boolean home = expedition.home().equals(step.level.dimension());
                double chance = home ? trail.chance()
                        : expedition.adapted(step.level.registryAccess(), step.colony.species()) ? trail.awayChance() : 0;
                if (chance <= 0) {
                    continue;
                }
                int found = 0;
                for (int i = 0; i < rolls; i++) {
                    if (step.random.nextDouble() < chance) {
                        found++;
                    }
                }
                if (found > 0) {
                    ItemStack stack = new ItemStack(trail.item(), found);
                    if (step.stores().canFit(stack)) {
                        step.stores().insert(stack, entity);
                        ColonyAccess.countFound(step.colony, found);
                    }
                }
            }
        }
    }

    static final class Farming {
        /** Food per minute the site grows. Species that can't farm grow nothing. */
        static double food(Step step, Allocation.Site site) {
            if (site.assigned() <= 0 || !step.species.canFarm()) {
                return 0;
            }
            // A colony still turning into this species: its former ants grow what their own species grows (nothing if they don't farm).
            double perAnt = mixed(step, species -> species.farming().foodPerMinute());
            double rate = AntConfig.get(AntConfig.FARMER_FOOD) * perAnt * step.effective(site)
                    * ProductionMath.bonus(step.trait(Trait.FARMER_PRODUCTIVITY) * step.effects.farming()
                    * ProductionMath.speed(site.entity().upgradeTier(UpgradeType.SPEED))) * step.healthFactor * step.foodWork;
            site.setRate(rate);
            return rate;
        }

        static double harvest(Step step, Allocation.Site site) {
            if (site.assigned() <= 0 || !step.species.canFarm() || step.species.farming().harvest().isEmpty()) {
                return 0;
            }
            double rolls = AntConfig.get(AntConfig.FARMER_BYPRODUCT_ROLLS) * step.effective(site)
                    * ProductionMath.bonus(step.trait(Trait.FARMER_PRODUCTIVITY) * ProductionMath.speed(site.entity().upgradeTier(UpgradeType.SPEED)))
                    * step.healthFactor * step.foodWork;
            return rollOutputs(step, site.entity(), rolls, site, from -> from.farming().harvest(), true, ForagingMode.BALANCED);
        }
    }

    /** Liquid Ants at a Liquid Chamber: droplets of the species' one fluid, and now and then one Ant Food. */
    static final class Liquids {
        static double run(Step step, Allocation.Site site) {
            if (site.assigned() <= 0 || !step.species.makesLiquid()) {
                return 0;
            }
            StructureBlockEntity entity = site.entity();
            Item droplet = droplet(step.species);
            if (droplet == null) {
                // The fluid or its droplet is gone (the mod that added it was removed): the ants stay, and wait.
                site.addStatus(ColonyStatus.NO_DROPLET);
                step.status |= ColonyStatus.NO_DROPLET.bit();
                return 0;
            }
            double bonus = ProductionMath.bonus(step.trait(Trait.WORKER_PRODUCTIVITY) * step.effects.production()
                    * ProductionMath.speed(entity.upgradeTier(UpgradeType.SPEED)));
            // A colony still turning into this species: its former ants make their own species' droplets, if it has any.
            Item formerDroplet = step.former == null ? null : droplet(step.former);
            double converted = step.former == null ? 1 : Math.clamp(step.colony.conversion(), 0, 1);
            double newRate = converted * liquidRate(step.species);
            double formerRate = formerDroplet == null ? 0 : (1 - converted) * liquidRate(step.former);
            double formerShare = newRate + formerRate <= 0 ? 0 : formerRate / (newRate + formerRate);
            double rate = AntConfig.get(AntConfig.DROPLET_ROLLS) * (newRate + formerRate) * step.effective(site) * bonus
                    * step.healthFactor * step.foodFactor;
            site.setRate(rate);
            double gathering = ProductionMath.bonus(step.trait(Trait.GATHERING_EFFICIENCY) * step.effects.gathering());
            double foodChance = AntConfig.get(AntConfig.LIQUID_FOOD_CHANCE);
            double progress = entity.progress() + rate * step.dt;
            int rolls = 0;
            while (progress >= 1 && rolls < MAX_ROLLS) {
                int count = (int) Math.floor(gathering + step.random.nextDouble());
                if (count > 0) {
                    Item made = formerDroplet != null && step.random.nextDouble() < formerShare ? formerDroplet : droplet;
                    ItemStack stack = new ItemStack(made, count);
                    if (!step.stores().canFit(stack)) {
                        site.addStatus(ColonyStatus.STORAGE_FULL);
                        step.status |= ColonyStatus.STORAGE_FULL.bit();
                        progress = 1;
                        break;
                    }
                    step.stores().insert(stack, entity);
                    ColonyAccess.countFound(step.colony, count);
                }
                if (foodChance > 0 && step.random.nextDouble() < foodChance) {
                    // The rare extra: a little of what the ants were fed comes back as Ant Food.
                    ItemStack food = new ItemStack(ModItems.ANT_FOOD.get());
                    if (step.stores().canFit(food)) {
                        step.stores().insert(food, entity);
                    }
                }
                progress -= 1;
                rolls++;
            }
            entity.setProgress(progress);
            return rolls;
        }

        /** A species' droplet item, or null when it makes no liquid or its fluid or droplet is gone. */
        static @Nullable Item droplet(AntSpecies species) {
            AntSpecies.Liquid liquid = species.liquid().orElse(null);
            return liquid == null || !liquid.available() ? null : liquid.dropletItem().orElse(null);
        }

        /** Droplets a species' Liquid Ants make, against the config's base rate. */
        static double liquidRate(AntSpecies species) {
            return species.liquid().map(AntSpecies.Liquid::rate).orElse(0.0);
        }
    }

    /**
     * Hunters at a Hunting Ground catch mobs (their loot tables; no mob is spawned). Returns the catches: they feed the
     * colony even with its stores full, and the loot that has no room is left behind.
     */
    static final class Hunting {
        static double run(Step step, Allocation.Site site) {
            if (site.assigned() <= 0 || !step.species.canHunt()) {
                return 0;
            }
            StructureBlockEntity entity = site.entity();
            double strength = step.trait(Trait.SOLDIER_STRENGTH) * step.effects.soldiers() * hunterStrength(step);
            int huntingTiers = entity.upgradeTier(UpgradeType.HUNTING);
            // A colony still turning into this species hunts with its new ants, and with its former ones only if they hunt too.
            double share = step.former == null || step.former.canHunt() ? 1 : Math.clamp(step.colony.conversion(), 0, 1);
            double rate = AntConfig.get(AntConfig.HUNT_ROLLS) * step.effective(site) * share
                    * ProductionMath.bonus(strength * (1 + HUNTING_UPGRADE_STRENGTH * huntingTiers) * ProductionMath.speed(entity.upgradeTier(UpgradeType.SPEED)))
                    * step.healthFactor * step.foodWork;
            site.setRate(rate);
            double progress = entity.progress() + rate * step.dt;
            int rolls = 0;
            boolean full = false;
            double casualtyChance = AntConfig.get(AntConfig.HUNTER_CASUALTY_CHANCE) / Math.max(0.1, strength * (1 + HUNTING_UPGRADE_STRENGTH * huntingTiers));
            while (progress >= 1 && rolls < MAX_ROLLS) {
                // Each catch is by an ant of one kind: a former hunter goes after its own species' prey.
                AntSpecies hunter = step.former != null && step.former.canHunt() && step.random.nextDouble() >= step.colony.conversion()
                        ? step.former : step.species;
                AntSpecies.Combat.Target target = pick(targets(hunter), step.random);
                List<ItemStack> loot = new ArrayList<>();
                // With no room at all for anything, nothing it brings back could be kept: its loot table is not rolled.
                if (step.stores().anyRoom()) {
                    loot.addAll(MobLoot.roll(step.level, target.entity().value(), entity.getBlockPos()));
                    huntLootRolls++;
                } else {
                    full = true;
                }
                if (target.trophy().isPresent()) {
                    AntSpecies.Combat.Trophy trophy = target.trophy().get();
                    if (ColonyAccess.stage(step.colony) >= trophy.minStage() && step.random.nextDouble() < trophy.chance()) {
                        loot.add(new ItemStack(trophy.item()));
                    }
                }
                for (ItemStack stack : loot) {
                    if (stack.isEmpty()) {
                        continue;
                    }
                    if (step.stores().canFit(stack)) {
                        step.stores().insert(stack, entity);
                    } else {
                        full = true;
                    }
                }
                if (step.random.nextDouble() < casualtyChance && ColonyAccess.workers(step.colony) >= 1) {
                    ColonyAccess.killWorker(step.colony);
                    step.killed++;
                }
                progress -= 1;
                rolls++;
            }
            if (full) {
                site.addStatus(ColonyStatus.STORAGE_FULL);
                step.status |= ColonyStatus.STORAGE_FULL.bit();
            }
            entity.setProgress(progress);
            return rolls;
        }

        /** How strong the colony's hunters are: former hunters (if their species hunts) at their own strength, by their share. */
        private static double hunterStrength(Step step) {
            boolean formerHunts = step.former != null && step.former.canHunt();
            return formerHunts ? mixed(step, species -> species.combat().strength()) : step.species.combat().strength();
        }

        /** What a species hunts: its own list, or the common mobs. */
        private static List<AntSpecies.Combat.Target> targets(AntSpecies species) {
            return species.combat().targets().isEmpty() ? DEFAULT_TARGETS : species.combat().targets();
        }

        private static AntSpecies.Combat.Target pick(List<AntSpecies.Combat.Target> targets, RandomSource random) {
            int total = targets.stream().mapToInt(AntSpecies.Combat.Target::weight).sum();
            int pick = random.nextInt(Math.max(1, total));
            for (AntSpecies.Combat.Target target : targets) {
                pick -= target.weight();
                if (pick < 0) {
                    return target;
                }
            }
            return targets.getFirst();
        }
    }


    /**
     * The adults laying {@code eggsPerMinute} keeps up, where old age takes as many as grow up. While a colony changes
     * species ({@code former} not null), its adults live by both lifespans, each kind by its share, as deaths age them.
     */
    public static double levelOff(AntSpecies species, @Nullable AntSpecies former, double conversion, double eggsPerMinute) {
        double converted = former == null ? 1 : Math.clamp(conversion, 0, 1);
        double lifespan = converted * species.breeding().lifespan() + (former == null ? 0 : (1 - converted) * former.breeding().lifespan());
        return eggsPerMinute * AntConfig.get(AntConfig.ADULT_LIFESPAN_MINUTES) * lifespan;
    }

    /** A per-species number for the colony's adults: while it changes species, each kind counts by its share of them. */
    static double mixed(Step step, ToDoubleFunction<AntSpecies> value) {
        if (step.former == null) {
            return value.applyAsDouble(step.species);
        }
        double converted = Math.clamp(step.colony.conversion(), 0, 1);
        return converted * value.applyAsDouble(step.species) + (1 - converted) * value.applyAsDouble(step.former);
    }

    /**
     * Finds from a species' output list (or its harvest) at {@code rate} per minute. While the colony is still partly its
     * former species, some finds come from that species' list.
     */
    private static double rollOutputs(Step step, StructureBlockEntity entity, double rate, Allocation.Site site,
                                      Function<AntSpecies, List<SpeciesOutput>> source, boolean harvest,
                                      ForagingMode mode) {
        double progress = entity.progress() + rate * step.dt;
        int rolls = 0;
        // Turns of former-species ants with nothing to find here: each uses up its turn and counts towards the step's limit.
        int passed = 0;
        Identifier speciesId = step.colony.species();
        int processingTier = harvest ? 0 : entity.speciesUpgradeTier(speciesId, SpeciesUpgradeKind.PROCESSING);
        int efficiencyTier = harvest ? 0 : entity.speciesUpgradeTier(speciesId, SpeciesUpgradeKind.EFFICIENCY);
        double gathering = ProductionMath.bonus(step.trait(Trait.GATHERING_EFFICIENCY) * step.effects.gathering());
        double specialWeight = ProductionMath.bonus(step.trait(Trait.SPECIALIZATION) * step.effects.special() * (1 + RARE_FINDS_PER_EFFICIENCY_TIER * efficiencyTier));
        int stage = ColonyAccess.stage(step.colony);
        while (progress >= 1 && rolls + passed < MAX_ROLLS) {
            AntSpecies from = step.former != null && step.random.nextDouble() >= step.colony.conversion() ? step.former : step.species;
            List<SpeciesOutput> outputs = source.apply(from);
            SpeciesOutput output = pickOutput(outputs, stage, specialWeight, step.random, mode);
            if (output == null) {
                if (from != step.species) {
                    progress -= 1;
                    passed++;
                    continue;
                }
                progress = Math.min(progress, 1);
                break;
            }
            // Gathering brings more of the common finds; a rare (special) find is one find.
            int count = output.special() ? output.count() : (int) Math.floor(output.count() * gathering + step.random.nextDouble());
            ItemStack stack;
            // Processing credit this find adds, and what its processed items use up once they are stored.
            double added = 0;
            double spent = 0;
            if (processingTier > 0 && output.processed().isPresent()) {
                // Processing: finds pile up as credit, paid out in processed form with a bonus, softened like every other bonus.
                added = count * ProductionMath.bonus(1 + AntConfig.get(AntConfig.SPECIES_UPGRADE_BONUS) * processingTier);
                double credit = entity.addProcessingCredit(output, added);
                int made = (int) (credit / output.ratio());
                stack = made > 0 ? new ItemStack(output.processed().get(), made) : ItemStack.EMPTY;
                spent = made * output.ratio();
            } else {
                stack = count > 0 ? output.create(count) : ItemStack.EMPTY;
            }
            if (!stack.isEmpty()) {
                if (!step.stores().canFit(stack)) {
                    if (added > 0) {
                        // The find is not made: its credit is taken back, the credit from before stays.
                        entity.addProcessingCredit(output, -added);
                    }
                    site.addStatus(ColonyStatus.STORAGE_FULL);
                    step.status |= ColonyStatus.STORAGE_FULL.bit();
                    progress = 1;
                    break;
                }
                step.stores().insert(stack, entity);
                ColonyAccess.countFound(step.colony, stack.getCount());
                if (spent > 0) {
                    entity.addProcessingCredit(output, -spent);
                }
            }
            progress -= 1;
            rolls++;
        }
        entity.setProgress(progress);
        return rolls;
    }

    public static double pickWeight(SpeciesOutput output, double specialWeight) {
        return output.special() ? output.weight() * specialWeight * AntConfig.get(AntConfig.RARE_FIND_MULTIPLIER) : output.weight();
    }

    public static @Nullable SpeciesOutput pickOutput(List<SpeciesOutput> outputs, int stage, double specialWeight, RandomSource random) {
        return pickOutput(outputs, stage, specialWeight, random, ForagingMode.BALANCED);
    }

    public static double pickWeight(SpeciesOutput output, double specialWeight, ForagingMode mode) {
        return pickWeight(output, specialWeight) * mode.weight(output);
    }

    public static @Nullable SpeciesOutput pickOutput(List<SpeciesOutput> outputs, int stage, double specialWeight, RandomSource random,
                                                     ForagingMode mode) {
        double total = 0;
        for (SpeciesOutput output : outputs) {
            if (output.minStage() <= stage && output.available()) {
                total += pickWeight(output, specialWeight, mode);
            }
        }
        if (total <= 0) {
            return null;
        }
        double pick = random.nextDouble() * total;
        for (SpeciesOutput output : outputs) {
            if (output.minStage() <= stage && output.available()) {
                pick -= pickWeight(output, specialWeight, mode);
                if (pick < 0) {
                    return output;
                }
            }
        }
        return null;
    }

    private ColonySimulator() {}
}
