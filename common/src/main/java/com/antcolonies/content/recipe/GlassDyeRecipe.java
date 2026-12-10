package com.antcolonies.content.recipe;

import com.antcolonies.AntColonies;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.content.block.GlassDye;
import com.antcolonies.core.registry.ModRecipes;
import com.mojang.serialization.MapCodec;

import com.antcolonies.port.RegistryFriendlyByteBuf;
import com.antcolonies.port.StreamCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A colony block's item and one dye: the same block with glass of that colour. */
public class GlassDyeRecipe extends CustomRecipe {
    public static final GlassDyeRecipe INSTANCE = new GlassDyeRecipe(AntColonies.id("glass_dye"));
    public static final MapCodec<GlassDyeRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, GlassDyeRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    public GlassDyeRecipe(ResourceLocation id) {
        super(id, CraftingBookCategory.MISC);
    }

    public GlassDyeRecipe withId(ResourceLocation id) {
        return new GlassDyeRecipe(id);
    }

    /** The dyed block, or empty unless the grid holds one colony block and one dye of another colour than its glass. */
    private static ItemStack dyed(CraftingContainer input) {
        ItemStack block = ItemStack.EMPTY;
        DyeColor dye = null;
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
    public boolean matches(CraftingContainer input, Level level) {
        return !dyed(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer input, RegistryAccess registries) {
        return dyed(input);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return ModRecipes.GLASS_DYE.get();
    }
}
