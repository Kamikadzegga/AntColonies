package com.antcolonies.client;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.GlassDye;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.multipart.AndCondition;
import net.minecraft.client.renderer.block.model.multipart.Condition;
import net.minecraft.client.renderer.block.model.multipart.KeyValueCondition;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jspecify.annotations.Nullable;

/**
 * A colony block's model with the stain of dyed glass over it while its glass is dyed. The stain parts are those of
 * {@code blockstates/<block>_dyed.json} (multipart {@code when} + {@code apply}); their tinted quads take {@link GlassTint#STAIN}
 * as tint index, so breaking specks keep the block's colours.
 */
public final class DyedGlassModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> DYED = new ModelProperty<>();
    /** The stain models' own tint index of the stain (their rims have none). */
    private static final int STAIN_IN_MODEL = 0;

    /** One stain part: the block states it is drawn for and its model. */
    public record Part(Predicate<BlockState> when, BakedModel model) {}

    /** One stain part as its blockstate file gives it. */
    private record Unbaked(Predicate<BlockState> when, ResourceLocation model) {}

    /** The stain parts per block, read with the models (a reload reads them again). */
    private static final Map<Block, List<Unbaked>> LAYOUTS = new ConcurrentHashMap<>();
    /** The stain's quads with the stain tint index, made once per quad. */
    private static final Map<BakedQuad, BakedQuad> STAINS = new ConcurrentHashMap<>();

    private final List<Part> parts;
    private final Map<BlockState, List<Part>> byState = new ConcurrentHashMap<>();

    private DyedGlassModel(BakedModel original, List<Part> parts) {
        super(original);
        this.parts = parts;
    }

    /** Reads the stain layout of each block and returns the stain models to load with the others. */
    public static List<ResourceLocation> readLayouts(List<Block> blocks) {
        LAYOUTS.clear();
        STAINS.clear();
        List<ResourceLocation> models = new ArrayList<>();
        for (Block block : blocks) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            ResourceLocation file = new ResourceLocation(id.getNamespace(), "blockstates/" + id.getPath() + "_dyed.json");
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
            if (resource.isEmpty()) {
                continue;
            }
            List<Unbaked> layout = new ArrayList<>();
            try (Reader reader = resource.get().openAsReader()) {
                for (JsonElement entry : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("multipart")) {
                    JsonObject part = entry.getAsJsonObject();
                    List<Condition> conditions = new ArrayList<>();
                    if (part.has("when")) {
                        part.getAsJsonObject("when").entrySet().forEach(when -> conditions.add(new KeyValueCondition(when.getKey(),
                                when.getValue().getAsString())));
                    }
                    ResourceLocation model = new ResourceLocation(part.getAsJsonObject("apply").get("model").getAsString());
                    layout.add(new Unbaked(new AndCondition(conditions).getPredicate(block.getStateDefinition()), model));
                    models.add(model);
                }
            } catch (Exception e) {
                // A broken file leaves that block's glass unstained, not the game unable to load.
                AntColonies.LOGGER.error("Could not read the dyed glass layout {}", file, e);
                continue;
            }
            LAYOUTS.put(block, layout);
        }
        return models;
    }

    /** The block's model with its stain parts, baked from the models loaded for them. */
    public static BakedModel wrap(BakedModel original, Block block, Map<ResourceLocation, BakedModel> models) {
        List<Part> parts = new ArrayList<>();
        Map<ResourceLocation, BakedModel> found = new HashMap<>();
        for (Unbaked part : LAYOUTS.getOrDefault(block, List.of())) {
            BakedModel model = found.computeIfAbsent(part.model(), models::get);
            if (model != null) {
                parts.add(new Part(part.when(), model));
            }
        }
        return new DyedGlassModel(original, parts);
    }

    /** Read from the block entity while the chunk is built, as the tint is (GlassTint). */
    private static boolean dyed(BlockAndTintGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof GlassDye.Holder holder && holder.glassDye() != null;
    }

    private List<Part> select(BlockState state) {
        return parts.stream().filter(part -> part.when().test(state)).toList();
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return super.getModelData(level, pos, state, data).derive().with(DYED, dyed(level, pos)).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        ChunkRenderTypeSet own = super.getRenderTypes(state, random, data);
        if (!Boolean.TRUE.equals(data.get(DYED))) {
            return own;
        }
        List<ChunkRenderTypeSet> sets = new ArrayList<>();
        sets.add(own);
        for (Part part : byState.computeIfAbsent(state, this::select)) {
            sets.add(part.model().getRenderTypes(state, random, ModelData.EMPTY));
        }
        return ChunkRenderTypeSet.union(sets);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                                    @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, renderType);
        if (state == null || !Boolean.TRUE.equals(data.get(DYED))) {
            return quads;
        }
        List<BakedQuad> out = null;
        long seed = random.nextLong();
        for (Part part : byState.computeIfAbsent(state, this::select)) {
            if (renderType != null && !part.model().getRenderTypes(state, random, ModelData.EMPTY).contains(renderType)) {
                continue;
            }
            random.setSeed(seed);
            for (BakedQuad quad : part.model().getQuads(state, side, random, ModelData.EMPTY, renderType)) {
                if (out == null) {
                    out = new ArrayList<>(quads);
                }
                out.add(quad.getTintIndex() != STAIN_IN_MODEL ? quad : STAINS.computeIfAbsent(quad, source -> new BakedQuad(source.getVertices(),
                        GlassTint.STAIN, source.getDirection(), source.getSprite(), source.isShade(), source.hasAmbientOcclusion())));
            }
        }
        return out == null ? quads : out;
    }
}
