package com.antcolonies.compat.jei;

import com.antcolonies.colony.upgrade.UpgradeType;
import com.antcolonies.compat.recipes.AntRecipe;
import com.antcolonies.compat.recipes.AntRecipes;
import java.util.Objects;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.SpeciesUpgrade;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModDecor;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.port.ItemData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/** JEI integration: every category's entries are made from the synced data. Only loaded when JEI is installed. */
@JeiPlugin
public class AntColoniesJeiPlugin implements IModPlugin {
    public static final RecipeType<AntRecipe> SPECIES = AntCategory.type("species");
    public static final RecipeType<AntRecipe> BREEDING = AntCategory.type("breeding");
    public static final RecipeType<AntRecipe> EVOLUTION = AntCategory.type("evolution");
    public static final RecipeType<AntRecipe> SPECIES_MUTATION = AntCategory.type("species_mutation");
    public static final RecipeType<AntRecipe> MUTATION = AntCategory.type("mutation");
    public static final RecipeType<AntRecipe> HYBRID = AntCategory.type("hybrid");
    public static final RecipeType<AntRecipe> EGGS = AntCategory.type("eggs");
    public static final RecipeType<AntRecipe> LARVAE = AntCategory.type("larvae");
    public static final RecipeType<AntRecipe> PRODUCTION = AntCategory.type("production");
    public static final RecipeType<AntRecipe> EXPEDITION = AntCategory.type("expedition");
    public static final RecipeType<AntRecipe> FARMING = AntCategory.type("farming");
    public static final RecipeType<AntRecipe> FIGHTING = AntCategory.type("fighting");
    public static final RecipeType<AntRecipe> LIQUID = AntCategory.type("liquid");
    public static final RecipeType<AntRecipe> CENTRIFUGING = AntCategory.type("centrifuging");
    public static final RecipeType<AntRecipe> LAB = AntCategory.type("lab");
    public static final RecipeType<AntRecipe> TRAIT = AntCategory.type("trait");
    public static final RecipeType<AntRecipe> SPECIES_UPGRADE = AntCategory.type("species_upgrade");
    public static final RecipeType<AntRecipe> COLONY_UPGRADE = AntCategory.type("colony_upgrade");

    /** JEI's runtime once it is up (used by the dev showcase to open categories). */
    public static mezz.jei.api.runtime.@Nullable IJeiRuntime runtime;

    /** The entries made when the categories are sized, handed to JEI in the next step of the same start. */
    private @Nullable Map<RecipeType<AntRecipe>, List<AntRecipe>> entries;

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        // The creative tab's icon item is not an ingredient of anything: hide it.
        jeiRuntime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK,
                List.of(new ItemStack(ModItems.ANT_HEAD.get())));
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    @Override
    public ResourceLocation getPluginUid() {
        return AntColonies.id("jei_plugin");
    }

    /** The Formicarium was the Terrarium: a search for the old word still finds it and its glass. */
    @Override
    public void registerIngredientAliases(IIngredientAliasRegistration registration) {
        registration.addAlias(VanillaTypes.ITEM_STACK, new ItemStack(ModItems.TERRARIUM.get()), "alias.antcolonies.terrarium");
        registration.addAlias(VanillaTypes.ITEM_STACK, new ItemStack(ModDecor.TERRARIUM_GLASS.asItem()), "alias.antcolonies.terrarium");
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(ModItems.QUEEN_TEST_TUBE.get(), (stack, context) -> {
            QueenData queen = ItemData.get(stack, ModDataComponents.QUEEN.get());
            return queen == null ? null : queen.species().toString();
        });
        registration.registerSubtypeInterpreter(ModItems.GENETIC_SAMPLE.get(), (stack, context) -> {
            QueenData queen = ItemData.get(stack, ModDataComponents.QUEEN.get());
            return queen == null ? null : queen.species().toString();
        });
        registration.registerSubtypeInterpreter(ModItems.ANT_TEST_TUBE.get(), (stack, context) -> {
            AntSample ants = ItemData.get(stack, ModDataComponents.ANTS.get());
            return ants == null ? null : ants.species() + "/" + ants.caste().getSerializedName();
        });
        for (ItemLike brood : new ItemLike[] {ModItems.ANT_EGG.get(), ModItems.ANT_LARVA.get()}) {
            registration.registerSubtypeInterpreter(brood.asItem(), (stack, context) -> {
                ResourceLocation species = ItemData.get(stack, ModDataComponents.SPECIES.get());
                return species == null ? null : species.toString();
            });
        }
        registration.registerSubtypeInterpreter(ModItems.SPECIES_UPGRADE.get(), (stack, context) -> {
            SpeciesUpgrade upgrade = ItemData.get(stack, ModDataComponents.SPECIES_UPGRADE.get());
            return upgrade == null ? null : upgrade.species() + "/" + upgrade.kind().getSerializedName()
                    + (context == UidContext.Ingredient ? "/" + upgrade.tier() : "");
        });
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        entries = Minecraft.getInstance().level == null ? null : entries();
        registration.addRecipeCategories(
                category(SPECIES, "species", ModItems.ANT_IDENTIFICATION_BOOK.get(), gui, 2, 5),
                category(BREEDING, "breeding", structure(StructureKind.QUEEN_CHAMBER), gui, 2, 2),
                category(EVOLUTION, "evolution", ModItems.TERRARIUM.get(), gui, 1, 3),
                category(SPECIES_MUTATION, "species_mutation", ModItems.EVOLUTION_CATALYST.get(), gui, 2, 4),
                category(MUTATION, "mutation", ModItems.GENETIC_LAB.get(), gui, 1, 4),
                category(HYBRID, "hybrid", ModItems.GENETIC_SAMPLE.get(), gui, 1, 4),
                category(EGGS, "eggs", structure(StructureKind.NEST_CHAMBER), gui, 1, 3),
                category(LARVAE, "larvae", structure(StructureKind.NEST_CHAMBER), gui, 1, 2),
                category(PRODUCTION, "production", structure(StructureKind.FORAGING_SITE), gui, 2, 1),
                category(EXPEDITION, "expedition", structure(StructureKind.NETHER_FORAGING_SITE), gui, 3, 2),
                category(FARMING, "farming", structure(StructureKind.HARVESTING_SITE), gui, 2, 1),
                category(FIGHTING, "fighting", structure(StructureKind.HUNTING_GROUND), gui, 2, 2),
                category(LIQUID, "liquid", structure(StructureKind.LIQUID_CHAMBER), gui, 1, 3),
                category(CENTRIFUGING, "centrifuging", ModItems.CENTRIFUGE.get(), gui, 1, 2),
                category(LAB, "lab", ModItems.GENETIC_LAB.get(), gui, 1, 4),
                category(TRAIT, "trait", ModItems.GENETIC_CIRCUIT.get(), gui, 1, 3),
                category(SPECIES_UPGRADE, "species_upgrade", ModItems.UPGRADE_STATION.get(), gui, 1, 2),
                category(COLONY_UPGRADE, "colony_upgrade", ModItems.upgrade(UpgradeType.SPEED, 1), gui, 2, 9));
    }

    /** A category with room for the most inputs any of its entries has, so no slot is drawn over its text. */
    private AntCategory category(RecipeType<AntRecipe> type, String key, ItemLike icon, IGuiHelper gui, int rows, int textLines) {
        List<AntRecipe> recipes = entries == null ? List.of() : entries.getOrDefault(type, List.of());
        return new AntCategory(type, key, icon, gui, AntCategory.rowsFor(recipes, rows), textLines);
    }

    private static ItemLike structure(StructureKind kind) {
        return ModBlocks.STRUCTURES.get(kind).get();
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Map<RecipeType<AntRecipe>, List<AntRecipe>> made = entries != null ? entries : entries();
        entries = null;
        made.forEach(registration::addRecipes);
    }

    /** Every category's entries, made from the synced data. */
    private static Map<RecipeType<AntRecipe>, List<AntRecipe>> entries() {
        var level = Objects.requireNonNull(Minecraft.getInstance().level, "JEI registers recipes in a world");
        AntRecipes recipes = new AntRecipes(level.registryAccess());
        Map<RecipeType<AntRecipe>, List<AntRecipe>> entries = new LinkedHashMap<>();
        entries.put(SPECIES, recipes.species());
        entries.put(BREEDING, recipes.rearing());
        entries.put(EVOLUTION, recipes.evolution());
        entries.put(SPECIES_MUTATION, recipes.speciesMutations());
        entries.put(MUTATION, recipes.mutations());
        entries.put(HYBRID, recipes.hybrids());
        entries.put(EGGS, recipes.eggs());
        entries.put(LARVAE, recipes.larvae());
        entries.put(PRODUCTION, recipes.production());
        entries.put(EXPEDITION, recipes.expeditions());
        entries.put(FARMING, recipes.farming());
        entries.put(FIGHTING, recipes.fighting());
        entries.put(LIQUID, recipes.liquids());
        entries.put(CENTRIFUGING, recipes.centrifuging());
        entries.put(LAB, recipes.lab());
        entries.put(TRAIT, recipes.traits());
        entries.put(SPECIES_UPGRADE, recipes.speciesUpgrades());
        entries.put(COLONY_UPGRADE, recipes.colonyUpgrades());
        return entries;
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(SPECIES, ModItems.ANT_IDENTIFICATION_BOOK.get(), ModItems.TWEEZERS.get());
        registration.addRecipeCatalysts(BREEDING, structure(StructureKind.QUEEN_CHAMBER));
        registration.addRecipeCatalysts(EVOLUTION, ModItems.TERRARIUM.get(), ModItems.EVOLUTION_CATALYST.get());
        registration.addRecipeCatalysts(SPECIES_MUTATION, ModItems.GENETIC_LAB.get());
        registration.addRecipeCatalysts(MUTATION, ModItems.GENETIC_LAB.get(), structure(StructureKind.QUEEN_CHAMBER));
        registration.addRecipeCatalysts(HYBRID, structure(StructureKind.QUEEN_CHAMBER));
        registration.addRecipeCatalysts(EGGS, ModItems.TERRARIUM.get(), structure(StructureKind.NEST_CHAMBER));
        registration.addRecipeCatalysts(LARVAE, structure(StructureKind.NEST_CHAMBER));
        registration.addRecipeCatalysts(PRODUCTION, structure(StructureKind.FORAGING_SITE), structure(StructureKind.STORAGE));
        registration.addRecipeCatalysts(EXPEDITION, structure(StructureKind.NETHER_FORAGING_SITE), structure(StructureKind.END_FORAGING_SITE));
        registration.addRecipeCatalysts(FARMING, structure(StructureKind.HARVESTING_SITE), structure(StructureKind.STORAGE));
        registration.addRecipeCatalysts(FIGHTING, structure(StructureKind.HUNTING_GROUND));
        registration.addRecipeCatalysts(LIQUID, structure(StructureKind.LIQUID_CHAMBER), structure(StructureKind.STORAGE));
        registration.addRecipeCatalysts(CENTRIFUGING, ModItems.CENTRIFUGE.get());
        registration.addRecipeCatalysts(LAB, ModItems.GENETIC_LAB.get());
        registration.addRecipeCatalysts(TRAIT, ModItems.GENETIC_LAB.get());
        registration.addRecipeCatalysts(SPECIES_UPGRADE, ModItems.UPGRADE_STATION.get());
    }
}
