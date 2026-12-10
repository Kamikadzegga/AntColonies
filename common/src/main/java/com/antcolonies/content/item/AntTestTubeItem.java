package com.antcolonies.content.item;

import java.util.function.Consumer;

import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.port.ItemData;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The filled tubes: caught ants, a Queen, or a Genetic Sample; named and colored after the species inside. */
public class AntTestTubeItem extends Item {
    public enum Contents {
        ANTS, QUEEN, SAMPLE
    }

    private final Contents contents;

    public AntTestTubeItem(Contents contents, Properties properties) {
        super(properties);
        this.contents = contents;
    }

    @Override
    public Component getName(ItemStack stack) {
        AntSample ants = ItemData.get(stack, ModDataComponents.ANTS.get());
        QueenData queen = ItemData.get(stack, ModDataComponents.QUEEN.get());
        if (contents == Contents.ANTS && ants != null) {
            return Component.translatable("item.antcolonies.ant_test_tube.of", Tooltips.species(ants.species()),
                    Component.translatable("caste.antcolonies." + ants.caste().getSerializedName()));
        }
        if (queen != null) {
            return Component.translatable(getDescriptionId() + ".of", Tooltips.species(queen.species()));
        }
        return super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        QueenData queen = ItemData.get(stack, ModDataComponents.QUEEN.get());
        return queen != null && queen.genome().rarity() >= 4;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> tooltip = lines::add;
        AntSample ants = ItemData.get(stack, ModDataComponents.ANTS.get());
        if (ants != null) {
            tooltip.accept(Component.translatable("tooltip.antcolonies.ant_test_tube.count", ants.count(),
                    Component.translatable("caste.antcolonies." + ants.caste().getSerializedName())).withStyle(ChatFormatting.GRAY));
            Tooltips.speciesFacts(level == null ? null : level.registryAccess(), ants.species(), tooltip, Tooltips.shiftDown());
            tooltip.accept(Component.translatable("tooltip.antcolonies.ant_test_tube.use").withStyle(ChatFormatting.DARK_GRAY));
        }
        QueenData queen = ItemData.get(stack, ModDataComponents.QUEEN.get());
        if (queen != null) {
            Tooltips.queen(queen, tooltip, Tooltips.shiftDown(), level == null ? null : level.registryAccess());
            if (contents == Contents.SAMPLE) {
                tooltip.accept(Component.translatable("tooltip.antcolonies.genetic_sample.use").withStyle(ChatFormatting.DARK_GRAY));
            }
        } else if (contents == Contents.QUEEN) {
            tooltip.accept(Component.translatable("tooltip.antcolonies.queen_test_tube.empty").withStyle(ChatFormatting.RED));
        }
    }
}
