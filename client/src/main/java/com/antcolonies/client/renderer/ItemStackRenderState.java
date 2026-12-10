package com.antcolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** One item to draw as a fixed (item frame) item, with its model's random seed: the newer game's item render state. */
public final class ItemStackRenderState {
    private ItemStack stack = ItemStack.EMPTY;
    private @Nullable Level level;
    private int seed;

    public void update(ItemStack stack, @Nullable Level level, int seed) {
        this.stack = stack;
        this.level = level;
        this.seed = seed;
    }

    /** Draws it at the pose stack's origin. */
    public void submit(PoseStack poseStack, MultiBufferSource buffers, int light, int overlay, int outline) {
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, poseStack, buffers, level, seed);
    }
}
