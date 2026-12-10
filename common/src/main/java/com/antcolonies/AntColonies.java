package com.antcolonies;

import org.slf4j.Logger;

import com.antcolonies.colony.liquid.LiquidKinds;
import com.antcolonies.colony.model.ColonyNetwork;
import com.antcolonies.colony.network.ConnectorNetwork;
import com.antcolonies.colony.research.KnowledgePayload;
import com.antcolonies.colony.research.ResearchSync;
import com.antcolonies.colony.research.Teams;
import com.antcolonies.colony.resource.MobLoot;
import com.antcolonies.companion.CompanionEvents;
import com.antcolonies.companion.menu.CallCompanionPayload;
import com.antcolonies.companion.menu.RenameCompanionPayload;
import com.antcolonies.content.menu.AdjustSitePayload;
import com.antcolonies.content.menu.RenameConnectorPayload;
import com.antcolonies.companion.menu.RosterPayload;
import com.antcolonies.compat.ftbteams.FtbTeamsResearch;
import com.antcolonies.compat.liquid.LiquidIntegrations;
import com.antcolonies.content.item.ChitinGear;
import com.antcolonies.content.worldgen.AnthillAlarm;
import com.antcolonies.core.advancement.ModTriggers;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.content.entity.WildAnt;
import com.antcolonies.core.registry.ModAttachments;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModCreativeTabs;
import com.antcolonies.core.registry.ModDataMaps;
import com.antcolonies.core.registry.ModEntities;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModMenus;
import com.antcolonies.core.registry.ModParticles;
import com.antcolonies.core.registry.ModRecipes;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.core.registry.ModSounds;
import com.antcolonies.core.registry.ModStructures;
import com.antcolonies.port.Network;
import com.antcolonies.port.RegisterPayloadHandlersEvent;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(AntColonies.MODID)
public class AntColonies {
    public static final String MODID = "antcolonies";
    /** The network protocol version; a client and a server with different ones refuse each other. */
    public static final String NETWORK_VERSION = "2";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AntColonies(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();
        AntConfig.register(context);
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModAttachments.register(modEventBus, MinecraftForge.EVENT_BUS);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModSounds.SOUND_EVENTS.register(modEventBus);
        ModParticles.PARTICLE_TYPES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModTriggers.register();
        ModStructures.STRUCTURE_TYPES.register(modEventBus);
        ModStructures.STRUCTURE_PIECES.register(modEventBus);
        ModStructures.PLACEMENT_MODIFIERS.register(modEventBus);
        ModRegistries.registerConditions();
        ModRecipes.RECIPE_TYPES.register(modEventBus);
        ModRecipes.RECIPE_SERIALIZERS.register(modEventBus);
        // Liquid Ants: fluids are offered now; droplet items wait until every mod's fluids are registered.
        // Milk as a fluid, for the Cow Ants' droplets: Forge has it and registers it only when a mod asks.
        ForgeMod.enableMilkFluid();
        LiquidIntegrations.offerAll();
        modEventBus.addListener(LiquidKinds::registerItems);
        // Species, evolutions, hybrids and mutations are datapack registries, synced to clients (JEI, rendering).
        modEventBus.addListener(ModRegistries::register);
        MinecraftForge.EVENT_BUS.addListener(ModDataMaps::onAddReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(ModDataMaps::onDatapackSync);
        modEventBus.addListener(ModEntities::registerAttributes);
        modEventBus.addListener(WildAnt::registerSpawnPlacement);
        modEventBus.addListener(AntConfig::onConfigLoading);
        modEventBus.addListener(AntConfig::onConfigReloading);
        // Forge has no payload registration event: each payload adds itself to the mod's channel here.
        RegisterPayloadHandlersEvent payloads = new RegisterPayloadHandlersEvent();
        KnowledgePayload.register(payloads);
        RenameCompanionPayload.register(payloads);
        RenameConnectorPayload.register(payloads);
        AdjustSitePayload.register(payloads);
        RosterPayload.register(payloads);
        CallCompanionPayload.register(payloads);
        ModDataMaps.register(payloads);
        ModAttachments.register(payloads);
        Network.register();
        CompanionEvents.register(MinecraftForge.EVENT_BUS);
        MinecraftForge.EVENT_BUS.addListener(ColonyNetwork::onLevelUnload);
        MinecraftForge.EVENT_BUS.addListener(MobLoot::onLevelUnload);
        MinecraftForge.EVENT_BUS.addListener(ChitinGear::onPlayerTick);
        // Opening or breaking an anthill's chests raises its alarm.
        MinecraftForge.EVENT_BUS.addListener(AnthillAlarm::onRightClickBlock);
        MinecraftForge.EVENT_BUS.addListener(AnthillAlarm::onBreakBlock);
        // Colony Connectors move food and items between the colonies on their channels.
        MinecraftForge.EVENT_BUS.addListener(ConnectorNetwork::onLevelTick);
        // Genetic research: each player's client is told what they and their team know.
        MinecraftForge.EVENT_BUS.addListener(ResearchSync::onLogin);
        MinecraftForge.EVENT_BUS.addListener(ResearchSync::onLogout);
        MinecraftForge.EVENT_BUS.addListener(ResearchSync::onServerTick);
        // With FTB Teams, the players of a party share their research.
        if (ModList.get().isLoaded(FtbTeamsResearch.MOD_ID)) {
            try {
                FtbTeamsResearch.register();
            } catch (RuntimeException | LinkageError e) {
                // An FTB Teams whose API changed under us must not stop the game: research stays personal.
                Teams.clearProvider();
                LOGGER.error("The FTB Teams integration could not start; research stays personal", e);
            }
        }
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
