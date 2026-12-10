package com.antcolonies.companion;

import com.antcolonies.AntColonies;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRecipes;
import com.antcolonies.port.ItemData;
import com.mojang.serialization.MapCodec;

import com.antcolonies.port.RegistryFriendlyByteBuf;
import com.antcolonies.port.StreamCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** A Guard Ant's tube and a name tag: the same tube with no owner, for whoever opens it next. */
public class FreeGuardAntRecipe extends CustomRecipe {
    public static final FreeGuardAntRecipe INSTANCE = new FreeGuardAntRecipe(AntColonies.id("free_guard_ant"));
    public static final MapCodec<FreeGuardAntRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, FreeGuardAntRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    public FreeGuardAntRecipe(ResourceLocation id) {
        super(id, CraftingBookCategory.MISC);
    }

    public FreeGuardAntRecipe withId(ResourceLocation id) {
        return new FreeGuardAntRecipe(id);
    }

    /** The owned tube among the ingredients, if it and one name tag are all there is. */
    private static ItemStack tube(CraftingContainer input) {
        ItemStack tube = ItemStack.EMPTY;
        int tags = 0;
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.is(Items.NAME_TAG)) {
                tags++;
            } else if (!stack.isEmpty()) {
                if (!tube.isEmpty() || !owned(stack)) {
                    return ItemStack.EMPTY;
                }
                tube = stack;
            }
        }
        return tags == 1 ? tube : ItemStack.EMPTY;
    }

    private static boolean owned(ItemStack stack) {
        CompanionTube tube = ItemData.get(stack, ModDataComponents.COMPANION.get());
        return stack.is(ModItems.GUARD_ANT.get()) && tube != null && tube.data().owner().isPresent();
    }

    /**
     * Whether the tube lies in its owner's own crafting grid (crafting table or inventory). Recipes are not told who
     * crafts, so the owner's open grid must hold it: nobody else frees a tube.
     */
    private static boolean inOwnersGrid(ItemStack tube, Level level) {
        CompanionTube data = ItemData.get(tube, ModDataComponents.COMPANION.get());
        Player owner = data == null ? null : data.data().owner().map(id -> level.getPlayerByUUID(id.id())).orElse(null);
        if (owner == null || !(owner.containerMenu instanceof CraftingMenu || owner.containerMenu instanceof InventoryMenu)) {
            return false;
        }
        for (Slot slot : owner.containerMenu.slots) {
            if (slot.container instanceof CraftingContainer && ItemStack.matches(slot.getItem(), tube)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean matches(CraftingContainer input, Level level) {
        ItemStack tube = tube(input);
        return !tube.isEmpty() && inOwnersGrid(tube, level);
    }

    @Override
    public ItemStack assemble(CraftingContainer input, RegistryAccess registries) {
        ItemStack tube = tube(input);
        if (tube.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack freed = tube.copyWithCount(1);
        ItemData.update(freed, ModDataComponents.COMPANION.get(), ItemData.get(tube, ModDataComponents.COMPANION.get()), CompanionTube::freed);
        return freed;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return ModRecipes.FREE_GUARD_ANT.get();
    }
}
