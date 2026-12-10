package com.antcolonies.content.recipe;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.FrameWood;
import com.antcolonies.core.registry.ModRecipes;
import com.mojang.serialization.MapCodec;

import com.antcolonies.port.RegistryFriendlyByteBuf;
import com.antcolonies.port.StreamCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A colony block's item and one plank: the same block with a frame of that wood (oak planks take the wood off). */
public class FrameWoodRecipe extends CustomRecipe {
    public static final FrameWoodRecipe INSTANCE = new FrameWoodRecipe(AntColonies.id("frame_wood"));
    public static final MapCodec<FrameWoodRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, FrameWoodRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    public FrameWoodRecipe(ResourceLocation id) {
        super(id, CraftingBookCategory.MISC);
    }

    public FrameWoodRecipe withId(ResourceLocation id) {
        return new FrameWoodRecipe(id);
    }

    /** The block with its new wood, or empty unless the grid holds one colony block and one plank of another wood than its frame's. */
    private static ItemStack framed(CraftingContainer input) {
        ItemStack block = ItemStack.EMPTY;
        FrameWood wood = null;
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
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
    public boolean matches(CraftingContainer input, Level level) {
        return !framed(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer input, RegistryAccess registries) {
        return framed(input);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return ModRecipes.FRAME_WOOD.get();
    }
}
