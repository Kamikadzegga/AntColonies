package com.antcolonies.core.registry;

import com.antcolonies.colony.model.StructureKind;

import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import org.jspecify.annotations.Nullable;

/** Item, energy and fluid access for hoppers, pipes and other mods; the block entities' {@code WorldlyContainer} rules pick the slots. */
public final class ModCapabilities {
    /** The face asked for when a mod gives none: every block here has the same rules on all its faces. */
    private static final Direction ANY_FACE = Direction.UP;

    public static void register(RegisterCapabilitiesEvent event) {
        // A Colony Connector's slots only name items: it has no items to give or take.
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.STRUCTURE.get(),
                (be, side) -> be.kind() == StructureKind.COLONY_CONNECTOR ? null : items(be, side));
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.TERRARIUM.get(), ModCapabilities::items);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.GENETIC_LAB.get(), ModCapabilities::items);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.GENERATOR.get(), ModCapabilities::items);
        // A home nest's store of harvested crops: taken out on any side, nothing put in.
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.HOME_NEST.get(), ModCapabilities::items);
        // FE: the Generator gives energy out; the Genetic Laboratory takes it in on any side.
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ModBlockEntities.GENERATOR.get(), (be, side) -> be.energyHandler());
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ModBlockEntities.GENETIC_LAB.get(), (be, side) -> be.energyHandler());
        // The Droplet Centrifuge: droplets and FE in on any side; its tank is only taken from.
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.CENTRIFUGE.get(), ModCapabilities::items);
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ModBlockEntities.CENTRIFUGE.get(), (be, side) -> be.energyHandler());
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ModBlockEntities.CENTRIFUGE.get(), (be, side) -> be.fluidOutput());
    }

    /** A block's items through one face; with no face (a mod that gives none) the same rules, not every slot unguarded. */
    private static ResourceHandler<ItemResource> items(WorldlyContainer container, @Nullable Direction side) {
        return new WorldlyContainerWrapper(container, side == null ? ANY_FACE : side);
    }

    private ModCapabilities() {}
}
