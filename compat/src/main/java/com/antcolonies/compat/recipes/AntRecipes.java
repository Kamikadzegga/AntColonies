package com.antcolonies.compat.recipes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.expedition.Expedition;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.colony.simulation.ColonySimulator;
import com.antcolonies.colony.upgrade.UpgradeEffects;
import com.antcolonies.colony.upgrade.UpgradeType;
import com.antcolonies.content.blockentity.UpgradeStationBlockEntity;
import com.antcolonies.colony.breeding.Hybrid;
import com.antcolonies.content.recipe.CentrifugingRecipe;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.colony.evolution.Evolution;
import com.antcolonies.colony.evolution.SpeciesMutation;
import com.antcolonies.colony.research.Researches;
import com.antcolonies.colony.genetics.Genetics;
import com.antcolonies.colony.genetics.Mutation;
import com.antcolonies.colony.genetics.Trait;
import com.antcolonies.colony.genetics.TraitUpgrade;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.SpeciesUpgrade;
import com.antcolonies.content.item.Tooltips;
import com.antcolonies.content.item.TweezersItem;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.colony.species.Cost;
import com.antcolonies.colony.species.SpeciesOutput;
import com.antcolonies.colony.upgrade.SpeciesUpgradeKind;
import com.antcolonies.port.ItemData;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.fluids.FluidStack;

/** Builds every JEI and EMI entry from the synced species, evolution, hybrid, mutation and trait upgrade data. */
public final class AntRecipes {
    private final RegistryAccess registries;
    private final List<Holder.Reference<AntSpecies>> species;
    private final RandomSource random = RandomSource.create(1);

    public AntRecipes(RegistryAccess registries) {
        this.registries = registries;
        this.species = registries.lookup(ModRegistries.SPECIES).map(lookup -> lookup.listElements().toList()).orElse(List.of());
    }

    private ItemStack queen(ResourceLocation species) {
        return TweezersItem.queenTube(Genetics.wildQueen(species, random));
    }

    private ItemStack sample(ResourceLocation species) {
        ItemStack stack = new ItemStack(ModItems.GENETIC_SAMPLE.get());
        ItemData.set(stack, ModDataComponents.QUEEN.get(), Genetics.wildQueen(species, random));
        return stack;
    }

    private static ItemStack ants(ResourceLocation species, Caste caste) {
        return TweezersItem.antTube(new AntSample(species, caste, AntSample.pinch()));
    }

    private static ItemStack brood(ResourceLocation species, boolean larva) {
        ItemStack stack = new ItemStack(larva ? ModItems.ANT_LARVA.get() : ModItems.ANT_EGG.get());
        ItemData.set(stack, ModDataComponents.SPECIES.get(), species);
        return stack;
    }

    private static List<ItemStack> stacks(Cost cost) {
        return items(cost.ingredient()).map(stack -> stack.copyWithCount(cost.count())).toList();
    }

    /** An ingredient's stacks, copied (1.20.1 ingredients hold stacks, not items). */
    private static Stream<ItemStack> items(Ingredient ingredient) {
        return Arrays.stream(ingredient.getItems()).map(ItemStack::copy);
    }

    private static MutableComponent line(String key, Object... args) {
        return Component.translatable("jei.antcolonies." + key, args);
    }

    private static String percent(double value) {
        double p = value * 100;
        return p >= 10 ? String.format(Locale.ROOT, "%.0f", p) : p >= 0.1 ? String.format(Locale.ROOT, "%.1f", p)
                : p >= 0.01 ? String.format(Locale.ROOT, "%.2f", p) : "<0.01";
    }

    private static ResourceLocation id(String category, ResourceLocation of) {
        return AntColonies.id(category + "/" + of.getNamespace() + "/" + of.getPath());
    }

    private static List<AntRecipe.Output> outputs(List<SpeciesOutput> list) {
        List<AntRecipe.Output> outputs = new ArrayList<>();
        // Chances as the simulation picks them (rare finds scaled by the config's rareFindMultiplier), before genetics.
        double total = list.stream().mapToDouble(o -> ColonySimulator.pickWeight(o, 1)).sum();
        for (SpeciesOutput output : list) {
            ItemStack stack = output.create();
            if (stack.isEmpty()) {
                continue;
            }
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(line("weight", percent(ColonySimulator.pickWeight(output, 1) / Math.max(0.0001, total)) + "%").withStyle(ChatFormatting.GRAY));
            if (output.minStage() > 1) {
                tooltip.add(line("stage", output.minStage()).withStyle(ChatFormatting.GOLD));
            }
            if (output.special()) {
                tooltip.add(line("special").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            output.processed().ifPresent(processed -> tooltip.add(Component.literal(output.ratio() + " -> 1 ")
                    .append(new ItemStack(processed).getHoverName()).withStyle(ChatFormatting.DARK_AQUA)));
            outputs.add(new AntRecipe.Output(List.of(stack), tooltip));
        }
        return outputs;
    }

    // --- The categories ---

    public List<AntRecipe> species() {
        List<AntRecipe> list = new ArrayList<>();
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            List<Component> lines = new ArrayList<>();
            lines.add(Tooltips.species(id).withStyle(ChatFormatting.DARK_GREEN));
            lines.add(Component.translatable("book.antcolonies.kind", Component.translatable("category.antcolonies." + data.category().getSerializedName()),
                    data.tier(), Component.translatable("climate.antcolonies." + data.climate().getSerializedName())));
            lines.add(data.spawn().isPresent() ? Component.translatable("book.antcolonies.wild", data.spawn().get().location().getPath().replace("spawns/", ""))
                    : Component.translatable("book.antcolonies.not_wild"));
            if (data.needsSpecialFood()) {
                lines.add(line("diet", data.diet().specialKind(), data.diet().specialPerEgg()));
            }
            // What it brings: a Liquid Ant its one droplet, a farmer its harvest, anyone else their finds.
            List<AntRecipe.Output> brings = data.liquidOnly() && data.liquid().isPresent() && data.liquid().get().available()
                    ? List.of(AntRecipe.Output.of(new ItemStack(data.liquid().get().dropletItem().get())))
                    : outputs(data.canFarm() ? data.farming().harvest() : data.production().outputs());
            list.add(new AntRecipe(id("species", id), List.of(List.of(queen(id)), List.of(ants(id, Caste.WORKER)), List.of(ants(id, Caste.SOLDIER))),
                    brings, lines));
        }
        return list;
    }

    public List<AntRecipe> liquids() {
        List<AntRecipe> list = new ArrayList<>();
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            AntSpecies.Liquid liquid = data.liquid().orElse(null);
            if (!data.makesLiquid() || liquid == null || !liquid.available()) {
                continue;
            }
            ItemStack droplet = new ItemStack(liquid.dropletItem().get());
            list.add(new AntRecipe(id("liquid", id), List.of(List.of(queen(id)), List.of(ants(id, Caste.WORKER))),
                    List.of(AntRecipe.Output.of(droplet, Component.translatable("info.antcolonies.liquid.fluid",
                            liquid.fluidValue().get().getFluidType().getDescription()).withStyle(ChatFormatting.GRAY))),
                    List.of(Tooltips.species(id).withStyle(ChatFormatting.DARK_GREEN), line(data.liquidOnly() ? "liquid.only" : "liquid.also"),
                            line("liquid.rate", String.format(Locale.ROOT, "%.2f", liquid.rate()),
                                    String.format(Locale.ROOT, "%.2f", data.diet().consumption())))));
        }
        return list;
    }

    public List<AntRecipe> centrifuging() {
        List<AntRecipe> list = new ArrayList<>();
        int index = 0;
        for (CentrifugingRecipe recipe : CentrifugingRecipe.all(ClientLevelAccess.level())) {
            List<ItemStack> inputs = items(recipe.ingredient()).toList();
            if (inputs.isEmpty()) {
                continue;
            }
            FluidStack fluid = recipe.createResult();
            ResourceLocation input = BuiltInRegistries.ITEM.getKey(inputs.get(0).getItem());
            list.add(new AntRecipe(AntColonies.id("centrifuging/" + input.getNamespace() + "/" + input.getPath() + "/" + index++), List.of(inputs),
                    List.of(AntRecipe.Output.ofFluid(fluid)),
                    List.of(line("centrifuging.fluid", recipe.amount(), fluid.getFluid().getFluidType().getDescription(fluid)),
                            line("centrifuging.cost", recipe.energyCost(), String.format(Locale.ROOT, "%.1f", recipe.duration() / 20.0)))));
        }
        return list;
    }

    public List<AntRecipe> rearing() {
        List<AntRecipe> list = new ArrayList<>();
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            List<List<ItemStack>> inputs = new ArrayList<>();
            inputs.add(List.of(queen(id)));
            inputs.add(List.of(new ItemStack(ModItems.TEST_TUBE.get())));
            data.rearing().cost().forEach(cost -> inputs.add(stacks(cost)));
            list.add(new AntRecipe(id("rearing", id), inputs, List.of(AntRecipe.Output.of(queen(id))),
                    List.of(line("time", data.rearing().time() / 20), line("needs_stage", 1, AntConfig.get(AntConfig.QUEEN_REARING_MIN_POPULATION)))));
        }
        return list;
    }

    /** Species mutations: the evolutions the Genetic Laboratory makes, each with its material, its catalysts and what it asks for. */
    public List<AntRecipe> speciesMutations() {
        List<AntRecipe> list = new ArrayList<>();
        registries.lookup(ModRegistries.EVOLUTION).ifPresent(lookup -> lookup.listElements().forEach(entry -> {
            Evolution evolution = entry.value();
            Researches.Entry research = Researches.forSpecies(registries, evolution.to());
            if (research == null) {
                return;
            }
            List<List<ItemStack>> inputs = new ArrayList<>();
            inputs.add(List.of(queen(evolution.from())));
            inputs.add(items(evolution.item()).map(stack -> stack.copyWithCount(evolution.labAmount())).toList());
            research.research().catalysts().forEach(cost -> inputs.add(stacks(cost)));
            ItemStack scanned = items(research.research().material()).findFirst().orElse(ItemStack.EMPTY);
            List<Component> lines = new ArrayList<>(List.of(line("research", scanned.getHoverName()),
                    line("queen_stage", evolution.minStage()),
                    line("energy", String.format(Locale.ROOT, "%,d", research.research().energyCost()))));
            evolution.dimension().ifPresent(dimension -> lines.add(line("lab_dimension", Tooltips.dimension(dimension)).withStyle(ChatFormatting.RED)));
            list.add(new AntRecipe(id("species_mutation", entry.key().location()), inputs, List.of(AntRecipe.Output.of(queen(evolution.to()))), lines));
        }));
        return list;
    }

    /** Evolutions by feeding the Formicarium: the ones the laboratory has not taken over. */
    public List<AntRecipe> evolution() {
        List<AntRecipe> list = new ArrayList<>();
        registries.lookup(ModRegistries.EVOLUTION).ifPresent(lookup -> lookup.listElements().forEach(entry -> {
            Evolution evolution = entry.value();
            if (SpeciesMutation.laboratoryOnly(registries, evolution)) {
                return;
            }
            List<ItemStack> items = items(evolution.item()).toList();
            double chance = Math.min(1, evolution.chance() * AntConfig.get(AntConfig.EVOLUTION_CHANCE_MULTIPLIER));
            list.add(new AntRecipe(id("evolution", entry.key().location()), List.of(List.of(queen(evolution.from())), items),
                    List.of(AntRecipe.Output.of(queen(evolution.to()))),
                    evolution.dimension().isEmpty()
                            ? List.of(line("chance", percent(chance)), line("guaranteed", evolution.guaranteedAfter()),
                                    line("needs_stage", evolution.minStage(), evolution.minPopulation()))
                            : List.of(line("chance", percent(chance)), line("guaranteed", evolution.guaranteedAfter()),
                                    line("needs_stage", evolution.minStage(), evolution.minPopulation()),
                                    line("dimension", Tooltips.dimension(evolution.dimension().get())).withStyle(ChatFormatting.RED))));
        }));
        return list;
    }

    public List<AntRecipe> hybrids() {
        List<AntRecipe> list = new ArrayList<>();
        registries.lookup(ModRegistries.HYBRID).ifPresent(lookup -> lookup.listElements().forEach(entry -> {
            Hybrid hybrid = entry.value();
            list.add(new AntRecipe(id("hybrid", entry.key().location()), List.of(List.of(queen(hybrid.first())), List.of(sample(hybrid.second()))),
                    List.of(AntRecipe.Output.of(queen(hybrid.result()))),
                    List.of(Component.translatable("jei.antcolonies.hybrid_of", Tooltips.species(hybrid.first()), Tooltips.species(hybrid.second()),
                                    Tooltips.species(hybrid.result()).withStyle(ChatFormatting.DARK_GREEN)),
                            line("hybrid_chance", percent(hybrid.chance()), hybrid.minAverageLevel()), line("hybrid_quality"))));
        }));
        return list;
    }

    public List<AntRecipe> mutations() {
        List<AntRecipe> list = new ArrayList<>();
        registries.lookup(ModRegistries.MUTATION).ifPresent(lookup -> lookup.listElements().forEach(entry -> {
            Mutation mutation = entry.value();
            ResourceLocation id = entry.key().location();
            List<List<ItemStack>> inputs = new ArrayList<>();
            inputs.add(List.of(new ItemStack(ModItems.QUEEN_TEST_TUBE.get())));
            mutation.catalyst().ifPresent(cost -> inputs.add(stacks(cost)));
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(Mutation.translationKey(id)).withStyle(mutation.negative() ? ChatFormatting.RED : ChatFormatting.DARK_PURPLE));
            lines.add(effects(mutation.effects()));
            lines.add(mutation.catalyst().isPresent() ? line("catalyst") : line("random", mutation.randomWeight()));
            if (mutation.negative()) {
                lines.add(line("negative"));
            }
            list.add(new AntRecipe(id("mutation", id), inputs, List.of(), lines));
        }));
        return list;
    }

    private static Component effects(Mutation.MutationEffects e) {
        List<Component> parts = new ArrayList<>();
        add(parts, "production", e.production());
        add(parts, "gathering", e.gathering());
        add(parts, "food", e.food());
        add(parts, "eggs", e.eggs());
        add(parts, "growth", e.growth());
        add(parts, "soldiers", e.soldiers());
        add(parts, "farming", e.farming());
        add(parts, "special", e.special());
        if (e.coldResistant()) {
            parts.add(Component.translatable("jei.antcolonies.effect.cold_resistant"));
        }
        if (e.heatResistant()) {
            parts.add(Component.translatable("jei.antcolonies.effect.heat_resistant"));
        }
        MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            out.append(i == 0 ? Component.empty() : Component.literal(", ")).append(parts.get(i));
        }
        return out;
    }

    private static void add(List<Component> parts, String name, double factor) {
        if (factor != 1) {
            parts.add(Component.translatable("jei.antcolonies.effect." + name, String.format(Locale.ROOT, "x%.2f", factor)));
        }
    }

    public List<AntRecipe> eggs() {
        List<AntRecipe> list = new ArrayList<>();
        double base = AntConfig.get(AntConfig.BASE_EGGS_PER_MINUTE);
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            List<Component> lines = new ArrayList<>(List.of(line("eggs_info", String.format(Locale.ROOT, "%.1f", base * data.breeding().eggs()),
                    AntConfig.get(AntConfig.EGG_HATCH_MINUTES))));
            if (data.needsSpecialFood()) {
                lines.add(line("diet", data.diet().specialKind(), data.diet().specialPerEgg()));
            }
            list.add(new AntRecipe(id("eggs", id), List.of(List.of(queen(id))), List.of(AntRecipe.Output.of(brood(id, false))), lines));
        }
        return list;
    }

    public List<AntRecipe> larvae() {
        List<AntRecipe> list = new ArrayList<>();
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            double minutes = AntConfig.get(AntConfig.LARVAE_GROW_MINUTES) / Math.max(0.01, data.breeding().growth());
            list.add(new AntRecipe(id("larvae", id), List.of(List.of(brood(id, false))),
                    List.of(AntRecipe.Output.of(brood(id, true)), AntRecipe.Output.of(ants(id, Caste.WORKER)), AntRecipe.Output.of(ants(id, Caste.SOLDIER))),
                    List.of(line("larvae_info", String.format(Locale.ROOT, "%.1f", minutes), data.breeding().growth()))));
        }
        return list;
    }

    public List<AntRecipe> production() {
        List<AntRecipe> list = new ArrayList<>();
        double base = AntConfig.get(AntConfig.SCAVENGE_ROLLS);
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            if (data.production().outputs().isEmpty()) {
                continue;
            }
            list.add(new AntRecipe(id("production", id), List.of(List.of(ants(id, Caste.WORKER))), outputs(data.production().outputs()),
                    List.of(line("rate", String.format(Locale.ROOT, base * data.production().rate() < 0.01 ? "%.4f" : "%.3f", base * data.production().rate())))));
        }
        return list;
    }

    /** Where a trail pheromone is found: a Foraging Site. */
    private static List<ItemStack> foragingSites() {
        return sites(StructureKind.FORAGING_SITE);
    }

    /** A kind of site as an entry's slot. */
    private static List<ItemStack> sites(StructureKind kind) {
        return List.of(new ItemStack(ModBlocks.STRUCTURES.get(kind).get()));
    }

    public List<AntRecipe> expeditions() {
        List<AntRecipe> list = new ArrayList<>();
        double base = AntConfig.get(AntConfig.EXPEDITION_ROLLS);
        // Any species finds a trail pheromone: the entry turns through the worker of each.
        List<ItemStack> anyWorkers = species.stream().map(entry -> ants(entry.key().location(), Caste.WORKER)).toList();
        for (Expedition expedition : Expedition.all(registries)) {
            ItemStack site = new ItemStack(ModBlocks.STRUCTURES.get(expedition.site()).get());
            Component dimension = Component.translatable("dimension." + expedition.home().location().getNamespace() + "."
                    + expedition.home().location().getPath());
            if (expedition.trail().isPresent() && !anyWorkers.isEmpty()) {
                // Where its trail pheromone comes from: any colony living in the dimension, at an ordinary Foraging Site.
                Expedition.Trail trail = expedition.trail().get();
                list.add(new AntRecipe(id("expedition", AntColonies.id(expedition.site().getSerializedName() + "_trail")),
                        List.of(anyWorkers, foragingSites()),
                        List.of(AntRecipe.Output.of(new ItemStack(trail.item()),
                                line("trail_chance", percent(trail.chance())).withStyle(ChatFormatting.GRAY),
                                line("trail_use", site.getHoverName()).withStyle(ChatFormatting.GRAY))),
                        List.of(line("trail_home", dimension).withStyle(ChatFormatting.DARK_PURPLE), line("trail_site"))));
                List<ItemStack> adapted = expedition.adaptedSpecies(registries).stream().map(id -> ants(id, Caste.WORKER)).toList();
                if (trail.awayChance() > 0 && !adapted.isEmpty()) {
                    // The ants that go on this expedition find the pheromone at home too, far more rarely.
                    list.add(new AntRecipe(id("expedition", AntColonies.id(expedition.site().getSerializedName() + "_away_trail")),
                            List.of(adapted, foragingSites()),
                            List.of(AntRecipe.Output.of(new ItemStack(trail.item()),
                                    line("trail_chance", percent(trail.awayChance())).withStyle(ChatFormatting.GRAY),
                                    line("trail_use", site.getHoverName()).withStyle(ChatFormatting.GRAY))),
                            List.of(line("trail_away", dimension).withStyle(ChatFormatting.DARK_PURPLE), line("trail_away_site"))));
                }
            }
            for (ResourceLocation id : expedition.adaptedSpecies(registries)) {
                List<SpeciesOutput> finds = expedition.outputsFor(id);
                if (finds.isEmpty()) {
                    continue;
                }
                list.add(new AntRecipe(id("expedition", AntColonies.id(expedition.site().getSerializedName() + "_" + id.getNamespace() + "_" + id.getPath())),
                        List.of(List.of(ants(id, Caste.WORKER)), sites(expedition.site())), outputs(finds),
                        List.of(line("rate", String.format(Locale.ROOT, "%.3f", base * expedition.rate())),
                                line("expedition_dimension", Component.translatable("dimension." + expedition.home().location().getNamespace() + "."
                                        + expedition.home().location().getPath())).withStyle(ChatFormatting.DARK_PURPLE))));
            }
        }
        return list;
    }

    public List<AntRecipe> farming() {
        List<AntRecipe> list = new ArrayList<>();
        double base = AntConfig.get(AntConfig.FARMER_FOOD);
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            if (!data.canFarm()) {
                continue;
            }
            list.add(new AntRecipe(id("farming", id), List.of(List.of(ants(id, Caste.WORKER))), outputs(data.farming().harvest()),
                    List.of(line("food_rate", String.format(Locale.ROOT, "%.2f", base * data.farming().foodPerMinute())))));
        }
        return list;
    }

    public List<AntRecipe> fighting() {
        List<AntRecipe> list = new ArrayList<>();
        for (Holder.Reference<AntSpecies> entry : species) {
            ResourceLocation id = entry.key().location();
            AntSpecies data = entry.value();
            if (!data.canHunt()) {
                continue;
            }
            List<AntSpecies.Combat.Target> targets = data.combat().targets().isEmpty() ? defaultTargets() : data.combat().targets();
            int total = targets.stream().mapToInt(AntSpecies.Combat.Target::weight).sum();
            List<AntRecipe.Output> outputs = new ArrayList<>();
            for (AntSpecies.Combat.Target target : targets) {
                ItemStack egg = spawnEgg(target.entity().value());
                List<Component> lines = new ArrayList<>(List.of(target.entity().value().getDescription().copy().withStyle(ChatFormatting.GOLD),
                        line("weight", percent(target.weight() / (double) total) + "%"), line("loot").withStyle(ChatFormatting.GRAY)));
                target.trophy().ifPresent(trophy -> lines.add(line("trophy", new ItemStack(trophy.item()).getHoverName(),
                        percent(trophy.chance()), trophy.minStage()).withStyle(ChatFormatting.AQUA)));
                outputs.add(new AntRecipe.Output(List.of(egg), lines));
            }
            list.add(new AntRecipe(id("fighting", id), List.of(List.of(ants(id, Caste.WORKER))), outputs,
                    List.of(line("strength", String.format(Locale.ROOT, "%.2f", data.combat().strength())), line("loot"))));
        }
        return list;
    }

    private static List<AntSpecies.Combat.Target> defaultTargets() {
        return List.of(new AntSpecies.Combat.Target(EntityType.ZOMBIE.builtInRegistryHolder(), 30),
                new AntSpecies.Combat.Target(EntityType.SKELETON.builtInRegistryHolder(), 25),
                new AntSpecies.Combat.Target(EntityType.SPIDER.builtInRegistryHolder(), 25),
                new AntSpecies.Combat.Target(EntityType.CREEPER.builtInRegistryHolder(), 15),
                new AntSpecies.Combat.Target(EntityType.SLIME.builtInRegistryHolder(), 5));
    }

    private static ItemStack spawnEgg(EntityType<?> type) {
        SpawnEggItem egg = ForgeSpawnEggItem.fromEntityType(type);
        return egg == null ? new ItemStack(Items.BONE) : new ItemStack(egg);
    }

    public List<AntRecipe> lab() {
        List<AntRecipe> list = new ArrayList<>();
        double costs = AntConfig.get(AntConfig.LAB_COST_MULTIPLIER);
        for (Trait trait : Trait.values()) {
            TraitUpgrade upgrade = registries.lookup(ModRegistries.TRAIT_UPGRADE)
                    .flatMap(lookup -> lookup.listElements().map(Holder::value).filter(u -> u.trait() == trait).findFirst()).orElse(null);
            if (upgrade == null) {
                continue;
            }
            for (int level = Trait.MIN_LEVEL; level < Trait.maxLevel(); level++) {
                TraitUpgrade.Step step = upgrade.step(level);
                List<List<ItemStack>> inputs = new ArrayList<>();
                inputs.add(List.of(new ItemStack(ModItems.QUEEN_TEST_TUBE.get())));
                for (Cost cost : step.cost()) {
                    inputs.add(items(cost.ingredient()).map(stack -> stack.copyWithCount(cost.scaled(costs))).toList());
                }
                list.add(new AntRecipe(AntColonies.id("lab/" + trait.getSerializedName() + "/" + level), inputs, List.of(),
                        List.of(Component.translatable(trait.translationKey()).withStyle(ChatFormatting.DARK_PURPLE),
                                line("level_step", level, level + 1), line("energy", String.format(Locale.ROOT, "%,d", step.energy())), line("time", step.time() / 20))));
            }
        }
        return list;
    }

    public List<AntRecipe> traits() {
        List<AntRecipe> list = new ArrayList<>();
        for (Trait trait : Trait.values()) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(trait.translationKey()).withStyle(ChatFormatting.DARK_PURPLE));
            StringBuilder levels = new StringBuilder();
            for (int level = 1; level <= Trait.maxLevel(); level++) {
                levels.append(level == 1 ? "" : " ").append(String.format(Locale.ROOT, "%.2f", Trait.multiplier(level)));
                if (level == 5) {
                    lines.add(Component.literal("1-5: " + levels));
                    levels.setLength(0);
                }
            }
            lines.add(Component.literal("6-" + Trait.maxLevel() + ": " + levels.toString().trim()));
            list.add(new AntRecipe(AntColonies.id("trait/" + trait.getSerializedName()), List.of(List.of(new ItemStack(ModItems.QUEEN_TEST_TUBE.get()))),
                    List.of(), lines));
        }
        return list;
    }

    public List<AntRecipe> colonyUpgrades() {
        List<AntRecipe> list = new ArrayList<>();
        for (var type : UpgradeType.values()) {
            List<AntRecipe.Output> places = UpgradeEffects.placements(type).stream()
                    .map(place -> AntRecipe.Output.of(place, line("goes_in").withStyle(ChatFormatting.GRAY))).toList();
            for (int tier = 1; tier <= UpgradeType.MAX_TIER; tier++) {
                list.add(new AntRecipe(AntColonies.id("colony_upgrade/" + type.getSerializedName() + "/" + tier),
                        List.of(List.of(new ItemStack(ModItems.upgrade(type, tier)))), places,
                        UpgradeEffects.lines(type, tier)));
            }
        }
        return list;
    }

    public List<AntRecipe> speciesUpgrades() {
        List<AntRecipe> list = new ArrayList<>();
        UpgradeStationBlockEntity.withSignatures(registries).forEach((id, data) -> {
            ItemStack signature = new ItemStack(data.signature().get());
            for (SpeciesUpgradeKind kind : SpeciesUpgradeKind.values()) {
                for (int tier = 1; tier <= 3; tier++) {
                    ItemStack output = new ItemStack(ModItems.SPECIES_UPGRADE.get());
                    ItemData.set(output, ModDataComponents.SPECIES_UPGRADE.get(), new SpeciesUpgrade(id, kind, tier));
                    ItemStack base;
                    if (tier == 1) {
                        base = new ItemStack(ModItems.UPGRADE_BASE.get());
                    } else {
                        base = new ItemStack(ModItems.SPECIES_UPGRADE.get());
                        ItemData.set(base, ModDataComponents.SPECIES_UPGRADE.get(), new SpeciesUpgrade(id, kind, tier - 1));
                    }
                    list.add(new AntRecipe(id("species_upgrade", id.withSuffix("/" + kind.getSerializedName() + "/" + tier)),
                            List.of(List.of(base), List.of(signature.copyWithCount(UpgradeStationBlockEntity.materialFor(tier)))),
                            List.of(AntRecipe.Output.of(output)),
                            List.of(Tooltips.species(id), line("material_count", UpgradeStationBlockEntity.materialFor(tier)))));
                }
            }
        });
        return list;
    }

    /** The client's level, apart: Forge 47 refuses to load ClientLevel on a server, and checking this class would load it. */
    private static final class ClientLevelAccess {
        static Level level() {
            return Minecraft.getInstance().level;
        }
    }
}
