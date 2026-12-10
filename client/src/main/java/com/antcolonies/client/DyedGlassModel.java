package com.antcolonies.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.GlassDye;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.multipart.Selector;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jspecify.annotations.Nullable;

/** Block model type {@code antcolonies:dyed_glass}: the parts of a colony block's model that it draws only while its glass is dyed. */
public final class DyedGlassModel implements DynamicBlockStateModel {
    public static final Identifier ID = AntColonies.id("dyed_glass");

    private record Part(Selector selector, BlockStateModel model) {}

    private record GeometryKey(DyedGlassModel model, @Nullable BlockState state) {}

    private final List<Part> parts;
    private final Map<BlockState, List<BlockStateModel>> byState = new ConcurrentHashMap<>();
    @BakedQuad.MaterialFlags
    private final int materialFlags;

    private DyedGlassModel(List<Part> parts) {
        this.parts = parts;
        int flags = 0;
        for (Part part : parts) {
            flags |= part.model().materialFlags();
        }
        this.materialFlags = flags;
    }

    /** Read from the block entity while the chunk is built, as the tint is (GlassTint). */
    private static boolean dyed(BlockAndTintGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof GlassDye.Holder holder && holder.glassDye() != null;
    }

    private List<BlockStateModel> select(BlockState state) {
        StateDefinition<Block, BlockState> definition = state.getBlock().getStateDefinition();
        return parts.stream().filter(part -> part.selector().instantiate(definition).test(state)).map(Part::model).toList();
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> output) {
        if (!dyed(level, pos)) {
            return;
        }
        long seed = random.nextLong();
        for (BlockStateModel model : byState.computeIfAbsent(state, this::select)) {
            random.setSeed(seed);
            model.collectParts(level, pos, state, random, output);
        }
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return new GeometryKey(this, dyed(level, pos) ? state : null);
    }

    @Override
    public Material.Baked particleMaterial() {
        return parts.getFirst().model().particleMaterial();
    }

    @Override
    @BakedQuad.MaterialFlags
    public int materialFlags() {
        return materialFlags;
    }

    /** As a blockstate file gives it: {@code parts}, each a multipart entry ({@code when}, {@code apply}). */
    public record Unbaked(List<Selector> parts) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> MAP_CODEC = Selector.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("parts")
                .xmap(Unbaked::new, Unbaked::parts);

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            return new DyedGlassModel(parts.stream().map(selector -> new Part(selector, selector.variant().bake(baker))).toList());
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            parts.forEach(selector -> selector.variant().resolveDependencies(resolver));
        }

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return MAP_CODEC;
        }
    }
}
