package com.antcolonies.content.recipe;

import java.util.Arrays;
import java.util.List;

import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRecipes;
import com.mojang.serialization.MapCodec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.BlockItem;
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

/** A colony block's item and one plank: the same block with a frame of that wood (oak planks take the wood off). */
public class FrameWoodRecipe extends CustomRecipe {
    public static final FrameWoodRecipe INSTANCE = new FrameWoodRecipe();
    public static final MapCodec<FrameWoodRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, FrameWoodRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    /** The block with its new wood, or empty unless the grid holds one colony block and one plank of another wood than its frame's. */
    private static ItemStack framed(CraftingInput input) {
        ItemStack block = ItemStack.EMPTY;
        FrameWood wood = null;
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
            @Nullable FrameWood planks = FrameWood.ofPlanks(stack);
            if (planks == null || wood != null) {
                return ItemStack.EMPTY;
            }
            wood = planks;
        }
        if (block.isEmpty() || wood == null || FrameWood.effective(FrameWood.ofItem(block)) == wood) {
            return ItemStack.EMPTY;
        }
        return FrameWood.withWood(block.copyWithCount(1), wood);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !framed(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        return framed(input);
    }

    @Override
    public List<RecipeDisplay> display() {
        SlotDisplay planks = new SlotDisplay.Composite(Arrays.stream(FrameWood.values())
                .map(wood -> (SlotDisplay) new SlotDisplay.ItemSlotDisplay(wood.planks().asItem())).toList());
        return List.of(new ShapelessCraftingRecipeDisplay(List.of(new SlotDisplay.ItemSlotDisplay(ModItems.TERRARIUM.get()), planks),
                new SlotDisplay.ItemSlotDisplay(ModItems.TERRARIUM.get()), new SlotDisplay.ItemSlotDisplay(Items.CRAFTING_TABLE)));
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return ModRecipes.FRAME_WOOD.get();
    }
}
