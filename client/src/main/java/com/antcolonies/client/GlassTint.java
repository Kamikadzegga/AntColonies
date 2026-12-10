package com.antcolonies.client;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.GlassDye;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The colour of a colony block's dyed glass: the tint of its stain (DyedGlassModel, tint index 0), white for clear glass. */
public final class GlassTint implements BlockTintSource {
    public static final GlassTint INSTANCE = new GlassTint();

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

    @Override
    public int color(BlockState state) {
        return -1;
    }

    /** Read from the block entity while the chunk is built: a change of colour rebuilds it (GlassDye.loaded). */
    @Override
    public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof GlassDye.Holder holder ? tint(holder.glassDye()) : -1;
    }

    /** Breaking specks keep the block's own colours. */
    @Override
    public int colorAsTerrainParticle(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return -1;
    }

    /** Item model tint {@code antcolonies:glass_dye}: the glass colour a colony block's item keeps. */
    public record ForItem(int fallback) implements ItemTintSource {
        public static final Identifier ID = AntColonies.id("glass_dye");
        public static final MapCodec<ForItem> MAP_CODEC = Codec.INT.optionalFieldOf("default", -1)
                .xmap(ForItem::new, ForItem::fallback);

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            DyeColor dye = GlassDye.ofItem(stack);
            return dye == null ? fallback : tint(dye);
        }

        @Override
        public MapCodec<ForItem> type() {
            return MAP_CODEC;
        }
    }
}
