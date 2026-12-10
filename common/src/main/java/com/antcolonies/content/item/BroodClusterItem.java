package com.antcolonies.content.item;

import java.util.function.Consumer;

import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.port.ItemData;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** An Ant Egg Cluster or Larva Cluster taken from an anthill with Silk Touch: it carries the anthill's species. */
public class BroodClusterItem extends BlockItem {
    private final boolean eggs;

    public BroodClusterItem(Block block, boolean eggs, Properties properties) {
        super(block, properties);
        this.eggs = eggs;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        ResourceLocation species = ItemData.get(stack, ModDataComponents.SPECIES.get());
        if (species != null) {
            tooltip.accept(Tooltips.species(species).withStyle(ChatFormatting.AQUA));
        }
        tooltip.accept(Component.translatable("tooltip.antcolonies.brood_cluster.use." + (eggs ? "eggs" : "larvae"),
                        TerrariumBlockEntity.clusterBrood())
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.antcolonies.brood_cluster.placed").withStyle(ChatFormatting.DARK_GRAY));
    }
}
