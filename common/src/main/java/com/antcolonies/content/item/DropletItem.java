package com.antcolonies.content.item;

import java.util.function.Consumer;

import com.antcolonies.colony.liquid.LiquidKind;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/** A droplet of one fluid, as Liquid Ants give it; one item per fluid, registered only while the fluid exists. */
public class DropletItem extends Item {
    private final LiquidKind kind;

    public DropletItem(LiquidKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public LiquidKind kind() {
        return kind;
    }

    public Fluid fluid() {
        return BuiltInRegistries.FLUID.get(kind.fluid());
    }

    /** Named after the fluid as its own mod names it: one kind can be the fluid of any of several mods. */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.antcolonies.droplet", fluid().getFluidType().getDescription());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        tooltip.accept(Component.translatable("tooltip.antcolonies.droplet", fluid().getFluidType().getDescription()).withStyle(ChatFormatting.GRAY));
    }
}
