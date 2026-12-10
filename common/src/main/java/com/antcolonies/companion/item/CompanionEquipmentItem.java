package com.antcolonies.companion.item;

import java.util.Locale;
import java.util.function.Consumer;

import com.antcolonies.companion.CompanionCart;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.CompanionStats;
import com.antcolonies.companion.Equipment;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** One thing for a companion's equipment slot: a cart, wings, a laser or jaws. It wears one at a time. */
public class CompanionEquipmentItem extends Item implements CompanionGear {
    private final Equipment kind;

    public CompanionEquipmentItem(Equipment kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public int slot() {
        return CompanionData.SLOT_EQUIPMENT;
    }

    public Equipment kind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        String key = "tooltip.antcolonies.equipment." + kind.name().toLowerCase(Locale.ROOT);
        Component effect = switch (kind) {
            case CART -> Component.translatable(key, CompanionCart.SIZE);
            case LASER -> Component.translatable(key, CompanionStats.laserSeconds());
            case JAWS -> Component.translatable(key, CompanionStats.jawsPercent());
            case WINGS -> Component.translatable(key);
        };
        tooltip.accept(effect.copy().withStyle(ChatFormatting.BLUE));
        tooltip.accept(Component.translatable("tooltip.antcolonies.equipment.one").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.antcolonies.companion_gear").withStyle(ChatFormatting.GRAY));
    }
}
