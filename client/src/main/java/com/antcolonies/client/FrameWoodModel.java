package com.antcolonies.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.FrameWood;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.multipart.Selector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jspecify.annotations.Nullable;

/**
 * Block model type {@code antcolonies:frame_wood}: a colony block's frame-bearing parts, drawn with the plank texture of
 * the block entity's frame wood in place of the oak one. The quads are the oak parts' own, only their sprite and UVs are
 * swapped (made once per part and wood), so a chunk build costs nothing new and oak is the plain model.
 */
public final class FrameWoodModel implements DynamicBlockStateModel {
    public static final Identifier ID = AntColonies.id("frame_wood");
    /** The oak frame texture every colony block's models use. */
    private static final Identifier OAK_TEXTURE = AntColonies.id("block/terrarium_wood");

    private record Part(Selector selector, BlockStateModel model) {}

    private record GeometryKey(FrameWoodModel model, @Nullable BlockState state, FrameWood wood) {}

    private final List<Part> parts;
    private final TextureAtlasSprite oak;
    private final Map<FrameWood, TextureAtlasSprite> woods;
    private final Map<BlockState, List<BlockStateModel>> byState = new ConcurrentHashMap<>();
    private final Map<FrameWood, Map<BlockStateModelPart, BlockStateModelPart>> swapped = new EnumMap<>(FrameWood.class);
    @BakedQuad.MaterialFlags
    private final int materialFlags;

    private FrameWoodModel(List<Part> parts, TextureAtlasSprite oak, Map<FrameWood, TextureAtlasSprite> woods) {
        this.parts = parts;
        this.oak = oak;
        this.woods = woods;
        int flags = 0;
        for (Part part : parts) {
            flags |= part.model().materialFlags();
        }
        this.materialFlags = flags;
        for (FrameWood wood : woods.keySet()) {
            swapped.put(wood, new ConcurrentHashMap<>());
        }
    }

    /** Read from the block entity while the chunk is built, as the glass tint is. */
    private static FrameWood woodAt(BlockAndTintGetter level, BlockPos pos) {
        return FrameWood.effective(level.getBlockEntity(pos) instanceof FrameWood.Holder holder ? holder.frameWood() : null);
    }

    private List<BlockStateModel> select(BlockState state) {
        StateDefinition<Block, BlockState> definition = state.getBlock().getStateDefinition();
        return parts.stream().filter(part -> part.selector().instantiate(definition).test(state)).map(Part::model).toList();
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> output) {
        FrameWood wood = woodAt(level, pos);
        long seed = random.nextLong();
        List<BlockStateModelPart> oakParts = wood == FrameWood.OAK ? output : new ArrayList<>();
        for (BlockStateModel model : byState.computeIfAbsent(state, this::select)) {
            random.setSeed(seed);
            model.collectParts(level, pos, state, random, oakParts);
        }
        if (wood != FrameWood.OAK) {
            Map<BlockStateModelPart, BlockStateModelPart> kept = swapped.get(wood);
            for (BlockStateModelPart part : oakParts) {
                output.add(kept.computeIfAbsent(part, source -> new Swapped(source, oak, woods.get(wood))));
            }
        }
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return new GeometryKey(this, state, woodAt(level, pos));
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

    // --- The part with the swapped texture ---

    /** A part whose quads of the oak frame texture show another plank texture, at the same place of it. */
    private static final class Swapped implements BlockStateModelPart {
        private static final int SIDES = Direction.values().length + 1;

        private final BlockStateModelPart source;
        private final List<List<BakedQuad>> quads = new ArrayList<>(SIDES);

        private Swapped(BlockStateModelPart source, TextureAtlasSprite from, TextureAtlasSprite to) {
            this.source = source;
            for (int side = 0; side < SIDES; side++) {
                List<BakedQuad> swapped = new ArrayList<>();
                for (BakedQuad quad : source.getQuads(side == SIDES - 1 ? null : Direction.values()[side])) {
                    swapped.add(quad.materialInfo().sprite() == from ? swap(quad, from, to) : quad);
                }
                quads.add(List.copyOf(swapped));
            }
        }

        private static BakedQuad swap(BakedQuad quad, TextureAtlasSprite from, TextureAtlasSprite to) {
            BakedQuad.MaterialInfo info = quad.materialInfo();
            BakedQuad.MaterialInfo made = BakedQuad.MaterialInfo.of(new Material.Baked(to, false), to.transparency(), info.tintIndex(),
                    info.shadeDirectionOverride(), info.lightEmission());
            return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), move(quad.packedUV0(), from, to),
                    move(quad.packedUV1(), from, to), move(quad.packedUV2(), from, to), move(quad.packedUV3(), from, to), quad.direction(), made);
        }

        /** The same spot of the other sprite. */
        private static long move(long uv, TextureAtlasSprite from, TextureAtlasSprite to) {
            float across = (UVPair.unpackU(uv) - from.getU0()) / (from.getU1() - from.getU0());
            float down = (UVPair.unpackV(uv) - from.getV0()) / (from.getV1() - from.getV0());
            return UVPair.pack(to.getU0() + across * (to.getU1() - to.getU0()), to.getV0() + down * (to.getV1() - to.getV0()));
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable Direction side) {
            return quads.get(side == null ? SIDES - 1 : side.ordinal());
        }

        @Override
        public boolean useAmbientOcclusion() {
            return source.useAmbientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return source.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return source.materialFlags();
        }
    }

    // --- The model as a blockstate file gives it ---

    /** {@code parts}, each a multipart entry ({@code when}, {@code apply}): the colony block's frame, floor and glass. */
    public record Unbaked(List<Selector> parts) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> MAP_CODEC = Selector.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("parts")
                .xmap(Unbaked::new, Unbaked::parts);

        private static TextureAtlasSprite sprite(ModelBaker baker, Identifier texture) {
            return baker.materials().get(new Material(texture), () -> ID.toString()).sprite();
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            Map<FrameWood, TextureAtlasSprite> woods = new EnumMap<>(FrameWood.class);
            for (FrameWood wood : FrameWood.values()) {
                if (wood != FrameWood.OAK) {
                    woods.put(wood, sprite(baker, AntColonies.id(OAK_TEXTURE.getPath() + "_" + wood.getSerializedName())));
                }
            }
            return new FrameWoodModel(parts.stream().map(selector -> new Part(selector, selector.variant().bake(baker))).toList(),
                    sprite(baker, OAK_TEXTURE), woods);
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
