package com.antcolonies.companion.item;

import java.util.function.Consumer;

import com.antcolonies.companion.CompanionData;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A hat or the backpack for a companion. The client draws it by its hat id. */
public class CompanionHatItem extends Item implements CompanionGear {
    private final Identifier hat;

    public CompanionHatItem(Identifier hat, Properties properties) {
        super(properties);
        this.hat = hat;
    }

    @Override
    public int slot() {
        return CompanionData.SLOT_HAT;
    }

    public Identifier hat() {
        return hat;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.antcolonies.companion_hat").withStyle(ChatFormatting.GRAY));
    }
}
