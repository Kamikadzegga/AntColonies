package com.antcolonies.compat.jei;

import java.util.ArrayList;
import java.util.List;
import com.antcolonies.compat.recipes.AntRecipe;

import com.antcolonies.AntColonies;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.placement.IPlaceable;
import mezz.jei.api.gui.widgets.ITextWidget;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/** The layout all of the mod's JEI categories share: inputs on the left, an arrow, outputs on the right, text underneath. */
public class AntCategory extends AbstractRecipeCategory<AntRecipe> {
    public static final int WIDTH = 172;
    private static final int INPUT_COLUMNS = 3;
    private static final int OUTPUT_COLUMNS = 4;
    /** Slots are 18 px with a 2 px gap between them. */
    private static final int STEP = 20;
    private static final int ARROW_X = 64;
    private static final int OUTPUT_X = 92;
    private static final int TEXT_COLOR = 0xFF404040;
    private final int textLines;
    private final int rows;

    public AntCategory(RecipeType<AntRecipe> type, String key, ItemLike icon, IGuiHelper guiHelper, int rows, int textLines) {
        super(type, Component.translatable("jei.antcolonies." + key), guiHelper.createDrawableItemLike(icon), WIDTH,
                rows * STEP + 4 + textLines * 10);
        this.textLines = textLines;
        this.rows = rows;
    }

    public static RecipeType<AntRecipe> type(String name) {
        return new RecipeType<>(AntColonies.id(name), AntRecipe.class);
    }

    /** The slot rows a category needs: its usual rows, or more when an entry has more inputs than they hold (a JEI category is one height). */
    public static int rowsFor(List<AntRecipe> recipes, int rows) {
        int needed = rows;
        for (AntRecipe recipe : recipes) {
            needed = Math.max(needed, (recipe.inputs().size() + INPUT_COLUMNS - 1) / INPUT_COLUMNS);
        }
        return needed;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AntRecipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.inputs().size(); i++) {
            builder.addInputSlot(1 + i % INPUT_COLUMNS * STEP, 1 + i / INPUT_COLUMNS * STEP)
                    .setStandardSlotBackground()
                    .addItemStacks(recipe.inputs().get(i));
        }
        // More outputs than slots: the last slot shows the rest in turn, each with its own tooltip, so none spill over the text.
        int room = rows * OUTPUT_COLUMNS;
        int shown = recipe.outputs().size() > room ? room - 1 : recipe.outputs().size();
        if (shown < recipe.outputs().size()) {
            List<AntRecipe.Output> rest = recipe.outputs().subList(shown, recipe.outputs().size());
            List<ItemStack> stacks = rest.stream().flatMap(o -> o.stacks().stream()).toList();
            builder.addOutputSlot(OUTPUT_X + 1 + shown % OUTPUT_COLUMNS * STEP, 1 + shown / OUTPUT_COLUMNS * STEP)
                    .setStandardSlotBackground()
                    .addItemStacks(stacks)
                    .addRichTooltipCallback((view, tooltip) -> view.getDisplayedItemStack().ifPresent(item -> rest.stream()
                            .filter(o -> o.stacks().stream().anyMatch(s -> ItemStack.isSameItemSameTags(s, item)))
                            .findFirst().ifPresent(o -> o.tooltip().forEach(tooltip::add))));
        }
        for (int i = 0; i < shown; i++) {
            AntRecipe.Output output = recipe.outputs().get(i);
            IRecipeSlotBuilder slot = builder.addOutputSlot(OUTPUT_X + 1 + i % OUTPUT_COLUMNS * STEP, 1 + i / OUTPUT_COLUMNS * STEP)
                    .setStandardSlotBackground();
            if (output.fluid() != null) {
                // A fluid (the Droplet Centrifuge's result): shown as the fluid itself.
                slot.setFluidRenderer(output.fluid().getAmount(), false, 16, 16);
                // Through the parent interface: JEI 15.20 has no covariant override on IRecipeSlotBuilder.
                ((IIngredientAcceptor<?>) slot).addFluidStack(output.fluid().getFluid(), output.fluid().getAmount());
            } else {
                slot.addItemStacks(output.stacks());
            }
            if (!output.tooltip().isEmpty()) {
                slot.addRichTooltipCallback((view, tooltip) -> output.tooltip().forEach(tooltip::add));
            }
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, AntRecipe recipe, IFocusGroup focuses) {
        builder.addRecipeArrow().setPosition(ARROW_X, 1); // IPlaceable's own method, as in JEI 15.20
        // Text starts under the category's slot rows, so entries line up. What does not fit is cut; a tooltip has the whole text.
        int y = rows * STEP + 4;
        var font = Minecraft.getInstance().font;
        List<FormattedText> wrapped = new ArrayList<>();
        for (Component line : recipe.lines()) {
            wrapped.addAll(font.getSplitter().splitLines(line, WIDTH, Style.EMPTY));
        }
        for (int i = 0; i < Math.min(textLines, wrapped.size()); i++) {
            boolean more = i == textLines - 1 && wrapped.size() > textLines;
            // The last line that fits ends in "..." when more follows.
            FormattedText line = more ? FormattedText.composite(font.substrByWidth(wrapped.get(i), WIDTH - font.width("...")), FormattedText.of("..."))
                    : wrapped.get(i);
            ITextWidget text = builder.addText(line, WIDTH, 10);
            ((IPlaceable<?>) text).setPosition(0, y + i * 10);
            text.setColor(TEXT_COLOR);
            if (more) {
                setTooltip(text, recipe.lines());
            }
        }
    }

    /** ITextWidget.setTooltip exists only in newer JEI; older ones (ATM9 ships 15.20) show the cut text without it. */
    private static void setTooltip(ITextWidget text, List<Component> lines) {
        try {
            ITextWidget.class.getMethod("setTooltip", java.util.Collection.class).invoke(text, lines);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    @Override
    public @Nullable ResourceLocation getRegistryName(AntRecipe recipe) {
        return recipe.id();
    }
}
