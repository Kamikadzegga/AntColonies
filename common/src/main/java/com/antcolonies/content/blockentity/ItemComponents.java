package com.antcolonies.content.blockentity;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * A block entity that keeps some data on its item (the newer game's implicit components): placing the item gives it to
 * the block entity, and the block's own drop gets it back.
 */
public interface ItemComponents {
    void applyImplicitComponents(ItemStack stack);

    void collectImplicitComponents(ItemStack stack);

    /** From the block's setPlacedBy: the placed item's data goes to the new block entity. */
    static void placed(Level level, BlockPos pos, ItemStack stack) {
        if (level.getBlockEntity(pos) instanceof ItemComponents holder) {
            holder.applyImplicitComponents(stack);
            ((BlockEntity) holder).setChanged();
        }
    }

    /** From the block's getDrops: its own item among the drops gets the block entity's data (the loot tables' copy_components). */
    static List<ItemStack> drops(List<ItemStack> drops, BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ItemComponents holder) {
            for (ItemStack drop : drops) {
                if (drop.is(state.getBlock().asItem())) {
                    holder.collectImplicitComponents(drop);
                }
            }
        }
        return drops;
    }
}
