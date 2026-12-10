package com.antcolonies.client;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.GlassDye;

import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import com.antcolonies.port.ARGB;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The colour of a colony block's dyed glass: the tint of its stain (DyedGlassModel, tint index {@link #STAIN}), white for clear glass. */
public final class GlassTint implements BlockColor {
    public static final GlassTint INSTANCE = new GlassTint();
    /** The tint index of drawn stain quads: breaking specks ask for index 0 and keep the block's own colours. */
    public static final int STAIN = 1;
    /** Item model property {@code antcolonies:glass_dye}: 1 when a colony block's item keeps a glass colour. */
    public static final ResourceLocation DYED_PROPERTY = AntColonies.id("glass_dye");

    /**
     * The stain's colour by dye id (white to black): RGB multiplied into the white stain textures. The dyes' own
     * colours, but brown darker and redder to stand off the oak frame, and green a truer green.
     */
    private static final int[] TINTS = {
            0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x6E3A1E, 0x4B8322, 0xB02E26, 0x1D1D21};

    private GlassTint() {}

    public static int tint(@Nullable DyeColor dye) {
        return dye == null ? -1 : ARGB.opaque(TINTS[dye.getId()]);
    }

    /** Read from the block entity while the chunk is built: a change of colour rebuilds it (GlassDye.loaded). */
    @Override
    public int getColor(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (tintIndex != STAIN || level == null || pos == null) {
            return -1;
        }
        return level.getBlockEntity(pos) instanceof GlassDye.Holder holder ? tint(holder.glassDye()) : -1;
    }

    /** The glass colour a colony block's item keeps, on its models' stain (tint index 0). */
    public record ForItem(int fallback) implements ItemColor {
        @Override
        public int getColor(ItemStack stack, int tintIndex) {
            if (tintIndex != 0) {
                return -1;
            }
            DyeColor dye = GlassDye.ofItem(stack);
            return dye == null ? fallback : tint(dye);
        }
    }
}
