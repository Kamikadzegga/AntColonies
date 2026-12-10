package com.antcolonies.client;

import com.antcolonies.AntColonies;
import com.antcolonies.client.companion.CompanionLook;
import com.antcolonies.client.model.AntModel;
import com.antcolonies.client.model.CarryModel;
import com.antcolonies.client.model.CartModel;
import com.antcolonies.client.model.ChitinHelmetModel;
import com.antcolonies.client.model.JawsModel;
import com.antcolonies.client.model.LaserModel;
import com.antcolonies.client.model.WingsModel;
import com.antcolonies.client.renderer.CentrifugeRenderer;
import com.antcolonies.client.renderer.DecorRenderer;
import com.antcolonies.client.renderer.GeneticLabRenderer;
import com.antcolonies.client.renderer.KeptPerBlock;
import com.antcolonies.client.renderer.StructureRenderer;
import com.antcolonies.client.renderer.TerrariumRenderer;
import com.antcolonies.client.renderer.WildAntRenderer;
import com.antcolonies.client.screen.CentrifugeScreen;
import com.antcolonies.client.screen.CompanionCartScreen;
import com.antcolonies.client.screen.CompanionRosterScreen;
import com.antcolonies.client.screen.CompanionScreen;
import com.antcolonies.client.screen.GeneratorScreen;
import com.antcolonies.client.screen.GeneticLabScreen;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.content.menu.StructureMenu;
import com.antcolonies.client.screen.AntScreen;
import com.antcolonies.client.screen.ConnectorScreen;
import com.antcolonies.client.screen.StructureScreen;
import com.antcolonies.client.screen.TerrariumScreen;
import com.antcolonies.client.screen.UpgradeStationScreen;
import com.antcolonies.client.terrarium.HuntVisuals;
import com.antcolonies.content.entity.GuardAnt;
import com.antcolonies.content.entity.WildAnt;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.content.recipe.CentrifugingRecipe;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModEntities;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModMenus;
import com.antcolonies.core.registry.ModParticles;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.core.registry.ModRecipes;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client setup: renderers, model layers, screens, particles and the species tint. Never loaded on a dedicated server.
 * Its subscribers are public: Forge 47 finds no others.
 */
@Mod.EventBusSubscriber(modid = AntColonies.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AntColoniesClient {
    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AntModel.WORKER, () -> AntModel.create(Caste.WORKER));
        event.registerLayerDefinition(AntModel.SOLDIER, () -> AntModel.create(Caste.SOLDIER));
        event.registerLayerDefinition(AntModel.QUEEN, () -> AntModel.create(Caste.QUEEN));
        event.registerLayerDefinition(CarryModel.LAYER, CarryModel::create);
        event.registerLayerDefinition(CartModel.LAYER, CartModel::create);
        event.registerLayerDefinition(WingsModel.LAYER, WingsModel::create);
        event.registerLayerDefinition(LaserModel.LAYER, LaserModel::create);
        event.registerLayerDefinition(JawsModel.LAYER, JawsModel::create);
        event.registerLayerDefinition(ChitinHelmetModel.LAYER, ChitinHelmetModel::create);
        event.registerLayerDefinition(ChitinHelmetModel.SPINES, ChitinHelmetModel::createSpines);
        event.registerLayerDefinition(ChitinHelmetModel.WINGS, ChitinHelmetModel::createWings);
    }

    /** Fires on every resource reload, after the model layers are baked. */
    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        ChitinHelmetModel.bake(event.getEntityModels());
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.WILD_ANT.get(), WildAntRenderer<WildAnt>::new);
        event.registerEntityRenderer(ModEntities.GUARD_ANT.get(), WildAntRenderer<GuardAnt>::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TERRARIUM.get(), TerrariumRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STRUCTURE.get(), StructureRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DECOR.get(), DecorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.GENETIC_LAB.get(), GeneticLabRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CENTRIFUGE.get(), CentrifugeRenderer::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            registerScreens();
            registerItemProperties();
            registerGameEvents();
        });
    }

    private static void registerScreens() {
        MenuScreens.register(ModMenus.TERRARIUM.get(), TerrariumScreen::new);
        // A Colony Connector has a screen of its own.
        MenuScreens.<StructureMenu, AntScreen<StructureMenu>>register(ModMenus.STRUCTURE.get(), (menu, inventory, title) ->
                menu.structure().kind() == StructureKind.COLONY_CONNECTOR ? new ConnectorScreen(menu, inventory, title)
                        : new StructureScreen(menu, inventory, title));
        MenuScreens.register(ModMenus.GENETIC_LAB.get(), GeneticLabScreen::new);
        MenuScreens.register(ModMenus.UPGRADE_STATION.get(), UpgradeStationScreen::new);
        MenuScreens.register(ModMenus.GENERATOR.get(), GeneratorScreen::new);
        MenuScreens.register(ModMenus.CENTRIFUGE.get(), CentrifugeScreen::new);
        MenuScreens.register(ModMenus.COMPANION.get(), CompanionScreen::new);
        MenuScreens.register(ModMenus.COMPANION_CART.get(), CompanionCartScreen::new);
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.SOIL.get(), sprites -> new AntParticle.Provider(sprites, AntParticle.Kind.SOIL));
        event.registerSpriteSet(ModParticles.CRUMB.get(), sprites -> new AntParticle.Provider(sprites, AntParticle.Kind.CRUMB));
        event.registerSpriteSet(ModParticles.SPARKLE.get(), sprites -> new AntParticle.Provider(sprites, AntParticle.Kind.SPARKLE));
        event.registerSpriteSet(ModParticles.GENE.get(), sprites -> new AntParticle.Provider(sprites, AntParticle.Kind.GENE));
        event.registerSpriteSet(ModParticles.EVOLUTION.get(), sprites -> new AntParticle.Provider(sprites, AntParticle.Kind.EVOLUTION));
    }

    /** The species items take their species' colours; the colony blocks' items their glass dye. */
    @SubscribeEvent
    public static void registerItemTints(RegisterColorHandlersEvent.Item event) {
        SpeciesTint.register(event);
        event.register(new GlassTint.ForItem(-1), glassed().stream().map(Block::asItem).toArray(Item[]::new));
    }

    /** Item models can tell the wood of a colony block's frame and whether its glass is dyed; the Chitin Shield is held up. */
    private static void registerItemProperties() {
        FrameWoodProperty frameWood = new FrameWoodProperty();
        for (Block block : glassed()) {
            ItemProperties.register(block.asItem(), FrameWoodProperty.ID, frameWood);
            ItemProperties.register(block.asItem(), GlassTint.DYED_PROPERTY, (stack, level, owner, seed) -> GlassDye.ofItem(stack) == null ? 0 : 1);
        }
        ItemProperties.register(ModItems.CHITIN_SHIELD.get(), new ResourceLocation("blocking"),
                (stack, level, owner, seed) -> owner != null && owner.isUsingItem() && owner.getUseItem() == stack ? 1 : 0);
    }

    /** The colony blocks' glass takes its dye colour. */
    @SubscribeEvent
    public static void registerBlockTints(RegisterColorHandlersEvent.Block event) {
        event.register(GlassTint.INSTANCE, glassed().toArray(Block[]::new));
    }

    /** The colony blocks: the Formicarium, its chambers and sites, and the decorations. */
    private static List<Block> glassed() {
        List<Block> glassed = new ArrayList<>();
        glassed.add(ModBlocks.TERRARIUM.get());
        ModBlocks.STRUCTURES.values().forEach(block -> glassed.add(block.get()));
        ModBlocks.DECOR.values().forEach(block -> glassed.add(block.get()));
        return glassed;
    }

    /** The stain models of dyed glass, which no blockstate file of a real block names. */
    @SubscribeEvent
    public static void registerStainModels(ModelEvent.RegisterAdditional event) {
        DyedGlassModel.readLayouts(glassed()).forEach(event::register);
    }

    /** The stain of dyed glass (drawn only while a block is dyed) and the frame wood (the plank texture of the block's frame). */
    @SubscribeEvent
    public static void wrapColonyModels(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, BakedModel> models = event.getModels();
        FrameWoodModel.clearCache();
        for (Block block : glassed()) {
            Map<BakedModel, BakedModel> wrapped = new IdentityHashMap<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation id = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = models.get(id);
                if (model != null) {
                    models.put(id, wrapped.computeIfAbsent(model, original -> DyedGlassModel.wrap(new FrameWoodModel(original), block, models)));
                }
            }
        }
    }

    /** Game events of the client; Forge 47 has no config screen of its own, so the mod has no Config button. */
    private static void registerGameEvents() {
        // The Droplet Centrifuge's recipes, as the server sends them; dropped on leaving the world.
        MinecraftForge.EVENT_BUS.addListener((RecipesUpdatedEvent event) -> {
            List<CentrifugingRecipe> recipes = new ArrayList<>(event.getRecipeManager().getAllRecipesFor(ModRecipes.CENTRIFUGING.get()));
            CentrifugingRecipe.setClientRecipes(recipes);
            ClientSpecies.dataChanged();
        });
        MinecraftForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> {
            if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
                ClientSpecies.dataChanged();
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event)
                -> CentrifugingRecipe.setClientRecipes(List.of()));
        // Client caches of what the world's data and the companions' gear look like.
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            FluidLook.clearCache();
            CompanionLook.clearCache();
            ClientSpecies.dataChanged();
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ClientResearch.clear());
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> CompanionRosterScreen.clearCalls());
        // The Hunting Grounds' stand-in mobs belong to the world being left (the server's own levels unload on its thread: not those).
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> HuntVisuals.clear());
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel().isClientSide()) {
                HuntVisuals.clear();
                KeptPerBlock.clearAll();
            }
        });
        // What the colony renderers keep per block entity belongs to the world being left.
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> KeptPerBlock.clearAll());
    }
}
