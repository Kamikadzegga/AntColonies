package com.antcolonies.core.registry;

import java.util.function.Supplier;

import com.antcolonies.AntColonies;
import com.antcolonies.content.blockentity.BroodClusterBlockEntity;
import com.antcolonies.content.blockentity.CentrifugeBlockEntity;
import com.antcolonies.content.blockentity.DecorBlockEntity;
import com.antcolonies.content.blockentity.GeneratorBlockEntity;
import com.antcolonies.content.blockentity.GeneticLabBlockEntity;
import com.antcolonies.content.blockentity.HomeNestBlockEntity;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.content.blockentity.UpgradeStationBlockEntity;
import com.antcolonies.content.blockentity.WildNestBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import com.antcolonies.port.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AntColonies.MODID);

    public static final Supplier<BlockEntityType<TerrariumBlockEntity>> TERRARIUM = BLOCK_ENTITY_TYPES.register("terrarium",
            () -> BlockEntityType.Builder.of(TerrariumBlockEntity::new, ModBlocks.TERRARIUM.get()).build(null));
    public static final Supplier<BlockEntityType<StructureBlockEntity>> STRUCTURE = BLOCK_ENTITY_TYPES.register("structure",
            () -> BlockEntityType.Builder.of(StructureBlockEntity::new,
                    ModBlocks.STRUCTURES.values().stream().map(b -> (Block) b.get()).toArray(Block[]::new)).build(null));
    /** The colony decorations: only their link to a colony, for their look. */
    public static final Supplier<BlockEntityType<DecorBlockEntity>> DECOR = BLOCK_ENTITY_TYPES.register("colony_decor",
            () -> BlockEntityType.Builder.of(DecorBlockEntity::new,
                    ModBlocks.DECOR.values().stream().map(b -> (Block) b.get()).toArray(Block[]::new)).build(null));
    public static final Supplier<BlockEntityType<GeneticLabBlockEntity>> GENETIC_LAB = BLOCK_ENTITY_TYPES.register("genetic_lab",
            () -> BlockEntityType.Builder.of(GeneticLabBlockEntity::new, ModBlocks.GENETIC_LAB.get()).build(null));
    public static final Supplier<BlockEntityType<GeneratorBlockEntity>> GENERATOR =
            BLOCK_ENTITY_TYPES.register("generator",
                    () -> BlockEntityType.Builder.of(GeneratorBlockEntity::new, ModBlocks.GENERATOR.get()).build(null));
    public static final Supplier<BlockEntityType<UpgradeStationBlockEntity>> UPGRADE_STATION = BLOCK_ENTITY_TYPES.register("upgrade_station",
            () -> BlockEntityType.Builder.of(UpgradeStationBlockEntity::new, ModBlocks.UPGRADE_STATION.get()).build(null));

    public static final Supplier<BlockEntityType<CentrifugeBlockEntity>> CENTRIFUGE =
            BLOCK_ENTITY_TYPES.register("centrifuge",
                    () -> BlockEntityType.Builder.of(CentrifugeBlockEntity::new, ModBlocks.CENTRIFUGE.get()).build(null));

    /** Nests a player placed (see WildNestBlock.HOME). */
    public static final Supplier<BlockEntityType<HomeNestBlockEntity>> HOME_NEST =
            BLOCK_ENTITY_TYPES.register("home_nest",
                    () -> BlockEntityType.Builder.of(HomeNestBlockEntity::new,
                            ModBlocks.NESTS.values().stream().map(b -> (Block) b.get()).toArray(Block[]::new)).build(null));

    /** Every other nest: the ones the world generates. */
    public static final Supplier<BlockEntityType<WildNestBlockEntity>> WILD_NEST =
            BLOCK_ENTITY_TYPES.register("wild_nest",
                    () -> BlockEntityType.Builder.of(WildNestBlockEntity::new,
                            ModBlocks.NESTS.values().stream().map(b -> (Block) b.get()).toArray(Block[]::new)).build(null));

    public static final Supplier<BlockEntityType<BroodClusterBlockEntity>> BROOD_CLUSTER =
            BLOCK_ENTITY_TYPES.register("brood_cluster",
                    () -> BlockEntityType.Builder.of(BroodClusterBlockEntity::new,
                            ModDecor.ANT_EGG_CLUSTER.get(), ModDecor.LARVA_CLUSTER.get()).build(null));

    private ModBlockEntities() {}
}
