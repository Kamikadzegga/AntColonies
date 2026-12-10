package com.antcolonies.content.block;

import java.util.Locale;

import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Climate;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

/** The soil colony blocks show inside: the eight anthill tones and the End's own, picked by the ants' species. */
public enum ColonySoil implements StringRepresentable {
    EARTH, SAND, RED, FROST, STONE, PALE, DARK, NETHER, END;

    public static final Codec<ColonySoil> CODEC = StringRepresentable.fromEnum(ColonySoil::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The soil of a colony of this species: earth for a block that belongs to none. */
    public static ColonySoil of(@Nullable AntSpecies species) {
        return species == null ? EARTH : species.soilLook();
    }

    /** What a species of this climate shows when its data names no soil. */
    public static ColonySoil ofClimate(Climate climate) {
        return switch (climate) {
            case HOT -> SAND;
            case COLD -> FROST;
            case UNDERGROUND -> STONE;
            case NETHER -> NETHER;
            case END -> END;
            default -> EARTH;
        };
    }
}
