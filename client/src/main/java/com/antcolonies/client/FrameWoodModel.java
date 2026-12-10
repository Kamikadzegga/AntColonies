package com.antcolonies.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.FrameWood;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jspecify.annotations.Nullable;

/**
 * A colony block's model, drawn with the plank texture of the block entity's frame wood in place of the oak one. The
 * quads are the oak model's own, only their sprite and UVs are swapped (made once per quad and wood), so oak is the plain model.
 */
public final class FrameWoodModel extends BakedModelWrapper<BakedModel> {
    /** The oak frame texture every colony block's models use. */
    private static final ResourceLocation OAK_TEXTURE = AntColonies.id("block/terrarium_wood");
    private static final ModelProperty<FrameWood> WOOD = new ModelProperty<>();
    /** Ints per vertex in a block quad, and where its texture coordinates are. */
    private static final int STRIDE = 8;
    private static final int UV = 4;

    /** The swapped quads per wood, shared by every colony block (their parts share quads); cleared on a reload. */
    private static final Map<FrameWood, Map<BakedQuad, BakedQuad>> SWAPPED = new EnumMap<>(FrameWood.class);
    /** Looked up on first use: the atlas is ready only once the models are baked. */
    private static volatile @Nullable Map<FrameWood, TextureAtlasSprite> sprites;

    static {
        for (FrameWood wood : FrameWood.values()) {
            SWAPPED.put(wood, new ConcurrentHashMap<>());
        }
    }

    public FrameWoodModel(BakedModel original) {
        super(original);
    }

    /** Forgets the quads and sprites of the models before a reload. */
    public static void clearCache() {
        SWAPPED.values().forEach(Map::clear);
        sprites = null;
    }

    /** Read from the block entity while the chunk is built, as the glass tint is. */
    private static FrameWood woodAt(BlockAndTintGetter level, BlockPos pos) {
        return FrameWood.effective(level.getBlockEntity(pos) instanceof FrameWood.Holder holder ? holder.frameWood() : null);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return super.getModelData(level, pos, state, data).derive().with(WOOD, woodAt(level, pos)).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                                    @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, renderType);
        FrameWood wood = data.get(WOOD);
        if (wood == null || wood == FrameWood.OAK || quads.isEmpty()) {
            return quads;
        }
        Map<FrameWood, TextureAtlasSprite> woods = sprites();
        TextureAtlasSprite oak = woods.get(FrameWood.OAK);
        TextureAtlasSprite to = woods.get(wood);
        Map<BakedQuad, BakedQuad> kept = SWAPPED.get(wood);
        List<BakedQuad> out = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            out.add(quad.getSprite() == oak ? kept.computeIfAbsent(quad, source -> swap(source, oak, to)) : quad);
        }
        return out;
    }

    private static Map<FrameWood, TextureAtlasSprite> sprites() {
        Map<FrameWood, TextureAtlasSprite> found = sprites;
        if (found == null) {
            found = new EnumMap<>(FrameWood.class);
            var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            for (FrameWood wood : FrameWood.values()) {
                found.put(wood, atlas.apply(wood == FrameWood.OAK ? OAK_TEXTURE
                        : AntColonies.id(OAK_TEXTURE.getPath() + "_" + wood.getSerializedName())));
            }
            sprites = found;
        }
        return found;
    }

    // --- The quad with the swapped texture ---

    private static BakedQuad swap(BakedQuad quad, TextureAtlasSprite from, TextureAtlasSprite to) {
        int[] vertices = quad.getVertices().clone();
        for (int i = 0; i + STRIDE <= vertices.length; i += STRIDE) {
            float u = Float.intBitsToFloat(vertices[i + UV]);
            float v = Float.intBitsToFloat(vertices[i + UV + 1]);
            // The same spot of the other sprite.
            float across = (u - from.getU0()) / (from.getU1() - from.getU0());
            float down = (v - from.getV0()) / (from.getV1() - from.getV0());
            vertices[i + UV] = Float.floatToRawIntBits(to.getU0() + across * (to.getU1() - to.getU0()));
            vertices[i + UV + 1] = Float.floatToRawIntBits(to.getV0() + down * (to.getV1() - to.getV0()));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), to, quad.isShade(), quad.hasAmbientOcclusion());
    }
}
