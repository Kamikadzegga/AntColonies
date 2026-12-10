package com.antcolonies.core.registry;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.CentrifugeBlock;
import com.antcolonies.content.block.DecorBlock;
import com.antcolonies.content.block.ExpeditionSiteBlock;
import com.antcolonies.content.block.GeneratorBlock;
import com.antcolonies.content.block.GeneticLabBlock;
import com.antcolonies.content.block.StructureBlock;
import com.antcolonies.content.block.TerrariumBlock;
import com.antcolonies.content.block.UpgradeStationBlock;
import com.antcolonies.content.block.WildNestBlock;
import com.antcolonies.colony.model.DecorKind;
import com.antcolonies.colony.model.StructureKind;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AntColonies.MODID);

    public static final DeferredBlock<TerrariumBlock> TERRARIUM = BLOCKS.registerBlock("terrarium", TerrariumBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.GLASS).noOcclusion()
                    .isViewBlocking((state, level, pos, near) -> false).isSuffocating((state, level, pos) -> false)
                    .isRedstoneConductor((state, level, pos) -> false));

    public static final Map<StructureKind, DeferredBlock<StructureBlock>> STRUCTURES = new EnumMap<>(StructureKind.class);

    static {
        for (StructureKind kind : StructureKind.values()) {
            STRUCTURES.put(kind, BLOCKS.registerBlock(kind.getSerializedName(),
                    p -> kind.expedition() ? new ExpeditionSiteBlock(kind, p) : new StructureBlock(kind, p),
                    p -> structureProperties(kind, p)));
        }
    }

    private static BlockBehaviour.Properties structureProperties(StructureKind kind, BlockBehaviour.Properties p) {
        return switch (kind) {
            case STORAGE -> p.mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion();
            case HARVESTING_SITE -> p.mapColor(MapColor.COLOR_GREEN).strength(0.8F).sound(SoundType.ROOTED_DIRT).noOcclusion();
            case FORAGING_SITE -> p.mapColor(MapColor.DIRT).strength(0.8F).sound(SoundType.ROOTED_DIRT).noOcclusion();
            // Their little portals glow while ants are out on expeditions.
            case NETHER_FORAGING_SITE -> p.mapColor(MapColor.NETHER).strength(1.5F, 6.0F).sound(SoundType.NETHERRACK).noOcclusion()
                    .lightLevel(state -> state.hasProperty(ExpeditionSiteBlock.ACTIVE)
                            && state.getValue(ExpeditionSiteBlock.ACTIVE) ? 9 : 0);
            case END_FORAGING_SITE -> p.mapColor(MapColor.SAND).strength(1.5F, 6.0F).sound(SoundType.STONE).noOcclusion()
                    .lightLevel(state -> state.hasProperty(ExpeditionSiteBlock.ACTIVE)
                            && state.getValue(ExpeditionSiteBlock.ACTIVE) ? 9 : 0);
            case COLONY_CONNECTOR -> p.mapColor(MapColor.WOOD).strength(1.2F).sound(SoundType.WOOD).noOcclusion();
            case LIQUID_CHAMBER -> p.mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.0F).sound(SoundType.HONEY_BLOCK).noOcclusion();
            default -> p.mapColor(MapColor.DIRT).strength(1.2F).sound(SoundType.PACKED_MUD).noOcclusion();
        };
    }

    /** The colony decorations, one block each (see {@link DecorKind}). */
    public static final Map<DecorKind, DeferredBlock<DecorBlock>> DECOR = new EnumMap<>(DecorKind.class);

    static {
        for (DecorKind kind : DecorKind.values()) {
            DECOR.put(kind, BLOCKS.registerBlock(kind.getSerializedName(), p -> new DecorBlock(kind, p), p -> decorProperties(kind, p)));
        }
    }

    private static BlockBehaviour.Properties decorProperties(DecorKind kind, BlockBehaviour.Properties p) {
        return switch (kind) {
            case FUNGUS_GARDEN -> p.mapColor(MapColor.COLOR_GREEN).strength(0.8F).sound(SoundType.MOSS).noOcclusion();
            case SEED_LARDER -> p.mapColor(MapColor.COLOR_YELLOW).strength(0.8F).sound(SoundType.ROOTED_DIRT).noOcclusion();
            case CRYSTAL_GROTTO -> p.mapColor(MapColor.COLOR_PURPLE).strength(1.0F).sound(SoundType.AMETHYST).noOcclusion();
            default -> p.mapColor(MapColor.DIRT).strength(0.8F).sound(SoundType.ROOTED_DIRT).noOcclusion();
        };
    }

    public static final DeferredBlock<UpgradeStationBlock> UPGRADE_STATION = BLOCKS.registerBlock("upgrade_station", UpgradeStationBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion());

    public static final DeferredBlock<GeneratorBlock> GENERATOR = BLOCKS.registerBlock("generator",
            GeneratorBlock::new,
            // Not a full cube to the renderer: its firebox shows through the glass between its casing and its lid.
            p -> p.mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> state.getValue(GeneratorBlock.LIT) ? 10 : 0));

    public static final DeferredBlock<CentrifugeBlock> CENTRIFUGE = BLOCKS.registerBlock("centrifuge",
            CentrifugeBlock::new,
            p -> p.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.COPPER).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(CentrifugeBlock.WORKING) ? 7 : 0));

    public static final DeferredBlock<GeneticLabBlock> GENETIC_LAB = BLOCKS.registerBlock("genetic_laboratory",
            GeneticLabBlock::new, p -> labProperties(p));

    private static BlockBehaviour.Properties labProperties(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.COPPER).noOcclusion().requiresCorrectToolForDrops()
                .lightLevel(state -> state.getValue(GeneticLabBlock.WORKING) ? 10 : 3);
    }

    /** One wild nest per species that lives in the wild, by species path. */
    public static final Map<String, DeferredBlock<WildNestBlock>> NESTS = new LinkedHashMap<>();

    static {
        for (String species : new String[] {"common", "wood", "stone", "snow", "desert", "farmer", "jungle", "swamp", "savanna", "shore", "blossom",
                "pale", "badlands", "army", "warped", "chorus"}) {
            NESTS.put(species, BLOCKS.registerBlock(species + "_ant_nest", p -> new WildNestBlock(species, p),
                    p -> p.mapColor(MapColor.DIRT).strength(0.5F).sound(SoundType.ROOTED_DIRT).randomTicks()));
        }
    }

    static {
        // The nest-building palette registers with the other blocks.
        ModDecor.init();
    }

    private ModBlocks() {}
}
