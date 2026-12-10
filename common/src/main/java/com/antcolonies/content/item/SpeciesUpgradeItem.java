package com.antcolonies.content.item;

import java.util.function.Consumer;

import com.antcolonies.colony.simulation.ProductionMath;
import com.antcolonies.colony.upgrade.SpeciesUpgradeKind;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.port.ItemData;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A species-specific upgrade ("Diamond Extraction II"): only works in Foraging Sites of its species' colonies. */
public class SpeciesUpgradeItem extends Item {
    private static final String[] NUMERALS = {"I", "II", "III"};

    public SpeciesUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        SpeciesUpgrade upgrade = ItemData.get(stack, ModDataComponents.SPECIES_UPGRADE.get());
        if (upgrade == null) {
            return super.getName(stack);
        }
        return Component.translatable("item.antcolonies.species_upgrade.named", Component.translatable(upgrade.translationKey()),
                NUMERALS[Mth.clamp(upgrade.tier() - 1, 0, 2)]);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        SpeciesUpgrade upgrade = ItemData.get(stack, ModDataComponents.SPECIES_UPGRADE.get());
        if (upgrade == null) {
            tooltip.accept(Component.translatable("tooltip.antcolonies.species_upgrade.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        double bonus = AntConfig.get(AntConfig.SPECIES_UPGRADE_BONUS) * upgrade.tier();
        // Processing stands alone and is softened by itself, so its tooltip gives what it really adds.
        int percent = (int) Math.round((upgrade.kind() == SpeciesUpgradeKind.PROCESSING ? ProductionMath.bonus(1 + bonus) - 1 : bonus) * 100);
        tooltip.accept(Component.translatable("tooltip.antcolonies.species_upgrade.for",
                Tooltips.species(upgrade.species())).withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("tooltip.antcolonies.species_upgrade." + upgrade.kind().getSerializedName(), percent)
                .withStyle(ChatFormatting.GRAY));
    }
}
