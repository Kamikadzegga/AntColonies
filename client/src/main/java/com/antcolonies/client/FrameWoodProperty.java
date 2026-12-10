package com.antcolonies.client;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.FrameWood;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ClampedItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Item model property {@code antcolonies:frame_wood}: the wood of a colony block item's frame, oak when it has none, as its
 * place in FrameWood over 16 (oak 0, spruce 1/16, ... warped 11/16; DataGen's item overrides use the same numbers).
 */
public final class FrameWoodProperty implements ClampedItemPropertyFunction {
    public static final ResourceLocation ID = AntColonies.id("frame_wood");
    /** Item properties lie in 0..1: a wood's value is its place over this. */
    public static final float STEP = 16;

    @Override
    public float unclampedCall(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed) {
        return FrameWood.effective(FrameWood.ofItem(stack)).ordinal() / STEP;
    }
}
