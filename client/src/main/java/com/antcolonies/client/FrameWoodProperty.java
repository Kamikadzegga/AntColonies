package com.antcolonies.client;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.FrameWood;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Item model select property {@code antcolonies:frame_wood}: the wood of a colony block item's frame, oak when it has none. */
public record FrameWoodProperty() implements SelectItemModelProperty<FrameWood> {
    public static final Identifier ID = AntColonies.id("frame_wood");
    public static final MapCodec<FrameWoodProperty> MAP_CODEC = MapCodec.unit(new FrameWoodProperty());
    public static final Type<FrameWoodProperty, FrameWood> TYPE = Type.create(MAP_CODEC, FrameWood.CODEC);

    @Override
    public FrameWood get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed, ItemDisplayContext context) {
        return FrameWood.effective(FrameWood.ofItem(stack));
    }

    @Override
    public Codec<FrameWood> valueCodec() {
        return FrameWood.CODEC;
    }

    @Override
    public Type<FrameWoodProperty, FrameWood> type() {
        return TYPE;
    }
}
