package com.antcolonies.compat.emi;

import java.util.ArrayList;
import java.util.List;

import com.antcolonies.AntColonies;
import com.antcolonies.compat.recipes.AntRecipe;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/** One entry, laid out like the JEI categories: inputs on the left, an arrow, outputs on the right, text underneath. */
class AntEmiRecipe extends BasicEmiRecipe {
    static final int WIDTH = 172;
    private static final int INPUT_COLUMNS = 3;
    private static final int OUTPUT_COLUMNS = 4;
    /** Slots are 18 px with a 2 px gap between them. */
    private static final int STEP = 20;
    private static final int ARROW_X = 64;
    private static final int OUTPUT_X = 92;
    private static final int TEXT_COLOR = 0xFF404040;

    private final AntRecipe recipe;
    private final int rows;
    private final int textLines;

    AntEmiRecipe(EmiRecipeCategory category, AntRecipe recipe, int rows, int textLines) {
        // A leading "/" marks an id that is not a data pack recipe, as EMI asks.
        super(category, AntColonies.id("/" + recipe.id().getPath()), WIDTH, rowsFor(recipe, rows) * STEP + 4 + textLines * 10);
        this.recipe = recipe;
        this.rows = rowsFor(recipe, rows);
        this.textLines = textLines;
        for (List<ItemStack> slot : recipe.inputs()) {
            inputs.add(ingredient(slot));
        }
        for (AntRecipe.Output output : recipe.outputs()) {
            if (output.fluid() != null) {
                outputs.add(EmiStack.of(output.fluid().getFluid(), output.fluid().getAmount()));
            }
            for (ItemStack stack : output.stacks()) {
                outputs.add(EmiStack.of(stack));
            }
        }
    }

    /** EMI entries can each be their own height: one with more slots than the category's rows grows to fit them. */
    private static int rowsFor(AntRecipe recipe, int rows) {
        int inputs = (recipe.inputs().size() + INPUT_COLUMNS - 1) / INPUT_COLUMNS;
        int outputs = (recipe.outputs().size() + OUTPUT_COLUMNS - 1) / OUTPUT_COLUMNS;
        return Math.max(rows, Math.max(inputs, outputs));
    }

    private static EmiIngredient ingredient(List<ItemStack> alternatives) {
        return EmiIngredient.of(alternatives.stream().map(EmiStack::of).toList());
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        for (int i = 0; i < recipe.inputs().size(); i++) {
            widgets.addSlot(inputs.get(i), i % INPUT_COLUMNS * STEP, i / INPUT_COLUMNS * STEP);
        }
        widgets.addTexture(EmiTexture.EMPTY_ARROW, ARROW_X, 1);
        for (int i = 0; i < recipe.outputs().size(); i++) {
            AntRecipe.Output output = recipe.outputs().get(i);
            EmiIngredient shown = output.fluid() != null ? EmiStack.of(output.fluid().getFluid(), output.fluid().getAmount())
                    : ingredient(output.stacks());
            SlotWidget slot = widgets.addSlot(shown, OUTPUT_X + i % OUTPUT_COLUMNS * STEP, i / OUTPUT_COLUMNS * STEP)
                    .recipeContext(this);
            for (Component line : output.tooltip()) {
                slot.appendTooltip(line);
            }
        }
        // Text starts under the category's slot rows, so entries line up. What does not fit is cut; a tooltip has the whole text.
        int y = rows * STEP + 4;
        var font = Minecraft.getInstance().font;
        List<FormattedText> wrapped = new ArrayList<>();
        for (Component line : recipe.lines()) {
            wrapped.addAll(font.getSplitter().splitLines(line, WIDTH, Style.EMPTY));
        }
        for (int i = 0; i < Math.min(textLines, wrapped.size()); i++) {
            // The last line that fits ends in "..." when more follows.
            FormattedText line = i == textLines - 1 && wrapped.size() > textLines
                    ? FormattedText.composite(font.substrByWidth(wrapped.get(i), WIDTH - font.width("...")), FormattedText.of("..."))
                    : wrapped.get(i);
            widgets.addText(Language.getInstance().getVisualOrder(line), 0, y + i * 10, TEXT_COLOR, false);
        }
        if (wrapped.size() > textLines) {
            widgets.addTooltipText(recipe.lines(), 0, y + (textLines - 1) * 10, WIDTH, 10);
        }
    }
}
