package com.antcolonies.companion.item;

import java.util.function.Consumer;

import com.antcolonies.companion.CompanionData;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A hat or the backpack for a companion. The client draws it by its hat id. */
public class CompanionHatItem extends Item implements CompanionGear {
    private final ResourceLocation hat;

    public CompanionHatItem(ResourceLocation hat, Properties properties) {
        super(properties);
        this.hat = hat;
    }

    @Override
    public int slot() {
        return CompanionData.SLOT_HAT;
    }

    public ResourceLocation hat() {
        return hat;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        tooltip.accept(Component.translatable("tooltip.antcolonies.companion_hat").withStyle(ChatFormatting.GRAY));
    }
}
