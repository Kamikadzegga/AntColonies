package com.antcolonies.content.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The Chitin Shield: a lighter {@link ShieldItem} that is knocked down for less long and lasts longer. */
public class ChitinShieldItem extends ShieldItem {
    public static final int DURABILITY = 450;
    public static final float BLOCK_DELAY = 0.15F;
    public static final float DISABLE_SCALE = 0.75F;
    /** Ticks an axe knocks a vanilla 1.20.1 shield down for. */
    private static final int VANILLA_DISABLE_TICKS = 100;
    /** A cooldown this fresh is the axe's 100 ticks, not the shortened one set the tick before. */
    private static final float FRESH_COOLDOWN = 0.988F;

    public ChitinShieldItem(Properties properties) {
        super(properties);
    }

    public static Properties properties(Properties properties) {
        return properties.durability(DURABILITY);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(ChitinGear.REPAIRS);
    }

    /** Shortens an axe's knock-down to the scaled time (1.20.1 always sets the vanilla 100 ticks). */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide() && entity instanceof Player player) {
            ItemCooldowns cooldowns = player.getCooldowns();
            if (cooldowns.getCooldownPercent(this, 0.0F) > FRESH_COOLDOWN) {
                cooldowns.addCooldown(this, Math.round(VANILLA_DISABLE_TICKS * DISABLE_SCALE));
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        tooltip.accept(Component.translatable("tooltip.antcolonies.chitin_shield").withStyle(ChatFormatting.GRAY));
    }
}
