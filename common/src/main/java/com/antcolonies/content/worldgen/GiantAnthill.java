package com.antcolonies.content.worldgen;

import java.util.Optional;

import com.antcolonies.core.registry.ModStructures;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** A giant anthill: a mound of earth over a nest dug deep into the ground. Only on dry, fairly flat ground. */
public class GiantAnthill extends Structure {
    public static final Codec<GiantAnthill> CODEC = simpleCodec(GiantAnthill::new);

    private static final int MAX_SLOPE = 3;
    /** The least thickness of land, in another mod's world, that a nest is dug into. */
    private static final int MIN_LAND = 24;

    public GiantAnthill(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int cx = chunk.getMinBlockX() + 8;
        int cz = chunk.getMinBlockZ() + 8;
        ChunkGenerator generator = context.chunkGenerator();
        int[][] samples = {{0, 0}, {-6, 0}, {6, 0}, {0, -6}, {0, 6}};
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        int middle = 0;
        for (int[] sample : samples) {
            int x = cx + sample[0];
            int z = cz + sample[1];
            int surface = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            int ground = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            if (surface != ground) {
                return Optional.empty(); // water
            }
            lowest = Math.min(lowest, ground);
            highest = Math.max(highest, ground);
            if (sample[0] == 0 && sample[1] == 0) {
                middle = ground;
            }
        }
        if (highest - lowest > MAX_SLOPE || middle - AnthillPiece.DEPTH - 2 <= context.heightAccessor().getMinBuildHeight()) {
            return Optional.empty();
        }
        // The ground's top block is one below the first free one.
        BlockPos center = new BlockPos(cx, middle - 1, cz);
        int lowestY = context.heightAccessor().getMinBuildHeight() + 4;
        NoiseColumn column = generator.getBaseColumn(cx, cz, context.heightAccessor(), context.randomState());
        Block rock = AnthillPiece.foreignRock(column, middle - 2, Math.max(context.heightAccessor().getMinBuildHeight(), middle - 12));
        AnthillTheme theme;
        if (rock != null) {
            // Another mod's world: built of its own ground, and no deeper than its land is thick (it may be a floating island).
            int bottom = middle - 2;
            while (bottom > context.heightAccessor().getMinBuildHeight() && !column.getBlock(bottom - 1).isAir()) {
                bottom--;
            }
            if (middle - bottom < MIN_LAND) {
                return Optional.empty();
            }
            lowestY = Math.max(lowestY, bottom + 4);
            theme = AnthillTheme.LOCAL;
        } else {
            // Its look comes from the biome at its center.
            theme = AnthillTheme.of(context.biomeSource().getNoiseBiome(QuartPos.fromBlock(cx), QuartPos.fromBlock(middle), QuartPos.fromBlock(cz),
                context.randomState().sampler()));
        }
        // A layout planned from the world seed and the spot: the same anthill whichever chunk asks.
        AnthillPiece piece = AnthillPiece.plan(center, AnthillPiece.Kind.OVERWORLD, context.seed() ^ center.asLong() * 0x9E3779B97F4A7C15L, lowestY,
                theme, rock);
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(piece)));
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.GIANT_ANTHILL.get();
    }
}
