package com.antcolonies.colony.model;

import net.minecraft.util.StringRepresentable;

/**
 * The colony decorations: blocks that join a colony as chambers do and pass the join on, so its ants walk through them,
 * and do nothing else. Nothing the simulation reads counts them (see {@link ColonyLayout#decor}).
 */
public enum DecorKind implements StringRepresentable {
    /** Plain tunnels. */
    TUNNEL_GALLERY("tunnel_gallery"),
    /** Moss and small mushrooms. */
    FUNGUS_GARDEN("fungus_garden"),
    /** Heaps of seeds. */
    SEED_LARDER("seed_larder"),
    /** Amethyst crystals. */
    CRYSTAL_GROTTO("crystal_grotto");

    private final String name;

    DecorKind(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
