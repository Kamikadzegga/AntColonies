package com.antcolonies.port;

import net.minecraft.client.renderer.LightTexture;

/** 1.20.1 stand-in for the newer game's LightCoordsUtil (packed block and sky light). */
public final class LightCoordsUtil {
    public static final int FULL_BRIGHT = LightTexture.FULL_BRIGHT;

    public static int pack(int block, int sky) {
        return LightTexture.pack(block, sky);
    }

    public static int block(int packed) {
        return LightTexture.block(packed);
    }

    public static int sky(int packed) {
        return LightTexture.sky(packed);
    }

    /** At least the given light, as glowing parts are drawn. */
    public static int lightCoordsWithEmission(int packed, int emission) {
        return emission == 0 ? packed : pack(Math.max(block(packed), emission), Math.max(sky(packed), emission));
    }

    private LightCoordsUtil() {}
}
