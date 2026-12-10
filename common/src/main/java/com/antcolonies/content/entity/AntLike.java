package com.antcolonies.content.entity;

import com.antcolonies.colony.species.Caste;

import net.minecraft.resources.ResourceLocation;

/** An ant entity the ant renderer can draw: wild ants and Guard Ants. */
public interface AntLike {
    ResourceLocation species();

    Caste caste();

    /** How much bigger than a normal ant of its caste it is drawn. */
    default float renderScale() {
        return 1.0F;
    }

    /** Sets a Guard's growth over its own body (the SCALE attribute of newer versions); says whether it changed. */
    default boolean setGrowth(float growth) {
        return false;
    }

    /** Ant Wings on or off (a Guard Ant's equipment): with them it fights from the air and walks when it has no fight. */
    default void setWinged(boolean winged) {}

    default boolean winged() {
        return false;
    }

    /** Sitting (a Guard Ant told to stay): drawn crouched and still. */
    default boolean sitting() {
        return false;
    }
}
