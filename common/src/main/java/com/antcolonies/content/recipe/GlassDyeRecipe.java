package com.antcolonies.content.recipe;

import java.util.List;
import java.util.stream.Stream;

import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRecipes;
import com.mojang.serialization.MapCodec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A colony block's item and one dye: the same block with glass of that colour. */
public class GlassDyeRecipe extends CustomRecipe {
    public static final GlassDyeRecipe INSTANCE = new GlassDyeRecipe();
    public static final MapCodec<GlassDyeRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, GlassDyeRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    /** The dyed block, or empty unless the grid holds one colony block and one dye of another colour than its glass. */
    private static ItemStack dyed(CraftingInput input) {
        ItemStack block = ItemStack.EMPTY;
        DyeColor dye = null;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ColonyPartBlock) {
                if (!block.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                block = stack;
                continue;
            }
            @Nullable DyeColor colour = GlassDye.colourOf(stack);
            if (colour == null || dye != null) {
                return ItemStack.EMPTY;
            }
            dye = colour;
        }
        if (block.isEmpty() || dye == null || GlassDye.ofItem(block) == dye) {
            return ItemStack.EMPTY;
        }
        return GlassDye.withColour(block.copyWithCount(1), dye);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !dyed(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        return dyed(input);
    }

    @Override
    public List<RecipeDisplay> display() {
        // 26.1.2 has no dye item by colour (Items.DYE): the sixteen by dye id.
        SlotDisplay dyes = new SlotDisplay.Composite(Stream.of(Items.WHITE_DYE, Items.ORANGE_DYE, Items.MAGENTA_DYE, Items.LIGHT_BLUE_DYE,
                        Items.YELLOW_DYE, Items.LIME_DYE, Items.PINK_DYE, Items.GRAY_DYE, Items.LIGHT_GRAY_DYE, Items.CYAN_DYE, Items.PURPLE_DYE,
                        Items.BLUE_DYE, Items.BROWN_DYE, Items.GREEN_DYE, Items.RED_DYE, Items.BLACK_DYE)
                .map(dye -> (SlotDisplay) new SlotDisplay.ItemSlotDisplay(dye)).toList());
        return List.of(new ShapelessCraftingRecipeDisplay(List.of(new SlotDisplay.ItemSlotDisplay(ModItems.TERRARIUM.get()), dyes),
                new SlotDisplay.ItemSlotDisplay(ModItems.TERRARIUM.get()), new SlotDisplay.ItemSlotDisplay(Items.CRAFTING_TABLE)));
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return ModRecipes.GLASS_DYE.get();
    }
}
