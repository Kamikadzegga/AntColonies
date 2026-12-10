package com.antcolonies.core.registry;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.colony.species.RetiredSpecies;
import com.antcolonies.companion.CompanionTube;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.GuardData;
import com.antcolonies.content.item.SpeciesUpgrade;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, AntColonies.MODID);

    /** The Queen in a Queen Test Tube, or the genes in a Genetic Sample. Synced for tooltips and the tube's color. */
    public static final Supplier<DataComponentType<QueenData>> QUEEN = DATA_COMPONENTS.registerComponentType("queen",
            builder -> builder.persistent(QueenData.CODEC).networkSynchronized(QueenData.STREAM_CODEC));

    public static final Supplier<DataComponentType<AntSample>> ANTS = DATA_COMPONENTS.registerComponentType("ants",
            builder -> builder.persistent(AntSample.CODEC).networkSynchronized(AntSample.STREAM_CODEC));

    /** The species of Ant Eggs, Ant Larvae and brood clusters; a retired species reads as the one that replaced it. */
    public static final Supplier<DataComponentType<Identifier>> SPECIES = DATA_COMPONENTS.registerComponentType("species",
            builder -> builder.persistent(RetiredSpecies.CODEC).networkSynchronized(Identifier.STREAM_CODEC));

    public static final Supplier<DataComponentType<SpeciesUpgrade>> SPECIES_UPGRADE = DATA_COMPONENTS.registerComponentType("species_upgrade",
            builder -> builder.persistent(SpeciesUpgrade.CODEC).networkSynchronized(SpeciesUpgrade.STREAM_CODEC));

    /** A whole colony (Queen, population, food) kept in a broken Terrarium, put back when it is placed again. */
    public static final Supplier<DataComponentType<CustomData>> COLONY = DATA_COMPONENTS.registerComponentType("colony",
            builder -> builder.persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC));

    /** A Guard Ant's tube: the whole companion. */
    public static final Supplier<DataComponentType<CompanionTube>> COMPANION = DATA_COMPONENTS.registerComponentType("companion",
            builder -> builder.persistent(CompanionTube.CODEC).networkSynchronized(CompanionTube.STREAM_CODEC));

    /** A Guard Ant's tube from before the companions. */
    public static final Supplier<DataComponentType<GuardData>> GUARD = DATA_COMPONENTS.registerComponentType("guard",
            builder -> builder.persistent(GuardData.CODEC).networkSynchronized(GuardData.STREAM_CODEC));

    /** A raided nest picked up with Silk Touch: the game time its ants are back, so placing it again keeps its recovery. */
    public static final Supplier<DataComponentType<Long>> RECOVERED_AT = DATA_COMPONENTS.registerComponentType("recovered_at",
            builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** The colour of a colony block's dyed glass, kept on its item; a clear block's item has none. */
    public static final Supplier<DataComponentType<DyeColor>> GLASS_DYE = DATA_COMPONENTS.registerComponentType("glass_dye",
            builder -> builder.persistent(DyeColor.CODEC).networkSynchronized(DyeColor.STREAM_CODEC));

    /** The wood of a colony block's frame, kept on its item; an oak frame (today's) has none. */
    public static final Supplier<DataComponentType<FrameWood>> FRAME_WOOD = DATA_COMPONENTS.registerComponentType("frame_wood",
            builder -> builder.persistent(FrameWood.CODEC).networkSynchronized(FrameWood.STREAM_CODEC));

    private ModDataComponents() {}
}
