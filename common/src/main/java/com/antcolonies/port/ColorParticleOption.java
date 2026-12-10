package com.antcolonies.port;

import java.util.Locale;

import com.mojang.brigadier.StringReader;
import com.mojang.serialization.Codec;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;

/** 1.20.1 stand-in for the newer game's ColorParticleOption: a particle of one ARGB colour. */
public final class ColorParticleOption implements ParticleOptions {
    /** Reads the colour from a command ({@code /particle antcolonies:soil 0xFF6B4A2E}) or the network. */
    public static final Deserializer<ColorParticleOption> DESERIALIZER = new Deserializer<>() {
        @Override
        public ColorParticleOption fromCommand(ParticleType<ColorParticleOption> type, StringReader reader) {
            reader.skipWhitespace();
            String text = reader.canRead() ? reader.readUnquotedString() : "FFFFFFFF";
            return new ColorParticleOption(type, (int) Long.parseLong(text.replaceFirst("^0[xX]", ""), 16));
        }

        @Override
        public ColorParticleOption fromNetwork(ParticleType<ColorParticleOption> type, FriendlyByteBuf buffer) {
            return new ColorParticleOption(type, buffer.readInt());
        }
    };

    private final ParticleType<ColorParticleOption> type;
    private final int color;

    private ColorParticleOption(ParticleType<ColorParticleOption> type, int color) {
        this.type = type;
        this.color = color;
    }

    public static ColorParticleOption create(ParticleType<ColorParticleOption> type, int color) {
        return new ColorParticleOption(type, color);
    }

    public static Codec<ColorParticleOption> codec(ParticleType<ColorParticleOption> type) {
        return Codec.INT.xmap(color -> new ColorParticleOption(type, color), option -> option.color).fieldOf("color").codec();
    }

    @Override
    public ParticleType<ColorParticleOption> getType() {
        return type;
    }

    @Override
    public void writeToNetwork(FriendlyByteBuf buffer) {
        buffer.writeInt(color);
    }

    @Override
    public String writeToString() {
        return BuiltInRegistries.PARTICLE_TYPE.getKey(type) + String.format(Locale.ROOT, " %08X", color);
    }

    public float getRed() {
        return ARGB.red(color) / 255.0F;
    }

    public float getGreen() {
        return ARGB.green(color) / 255.0F;
    }

    public float getBlue() {
        return ARGB.blue(color) / 255.0F;
    }

    public float getAlpha() {
        return ARGB.alpha(color) / 255.0F;
    }
}
