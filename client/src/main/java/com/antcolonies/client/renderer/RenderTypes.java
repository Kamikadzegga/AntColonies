package com.antcolonies.client.renderer;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The newer game's entity render types by their 1.20.1 names: its cutout types draw both faces, as 1.20.1's "no cull" ones do. */
public final class RenderTypes {
    private static final Map<ResourceLocation, RenderType> EYES = new HashMap<>();

    public static RenderType entityCutout(ResourceLocation texture) {
        return RenderType.entityCutoutNoCull(texture);
    }

    public static RenderType entityCutoutZOffset(ResourceLocation texture) {
        return RenderType.entityCutoutNoCullZOffset(texture);
    }

    public static RenderType entityTranslucent(ResourceLocation texture) {
        return RenderType.entityTranslucent(texture);
    }

    /** The newer game's eyes: full bright and unshaded as 1.20.1's, but blended translucent, not added (1.20.1's washes colours pale). */
    public static RenderType eyes(ResourceLocation texture) {
        return EYES.computeIfAbsent(texture, Shards::translucentEyes);
    }

    /** Reaches RenderType's protected shards. */
    private abstract static class Shards extends RenderType {
        private Shards() {
            super("", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 0, false, false, () -> { }, () -> { });
        }

        static RenderType translucentEyes(ResourceLocation texture) {
            return create("antcolonies_eyes", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
                    CompositeState.builder()
                            .setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private RenderTypes() {}
}
