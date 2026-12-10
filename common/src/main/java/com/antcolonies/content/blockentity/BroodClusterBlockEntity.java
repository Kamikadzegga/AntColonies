package com.antcolonies.content.blockentity;

import com.antcolonies.colony.species.RetiredSpecies;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.port.ItemData;
import com.antcolonies.port.PortBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;
import org.jspecify.annotations.Nullable;

/** An Egg or Larva Cluster's species and the anthill its ants will belong to; the species travels with the item. */
public class BroodClusterBlockEntity extends PortBlockEntity implements ItemComponents {
    private @Nullable ResourceLocation species;
    private @Nullable BlockPos anthill;

    public BroodClusterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BROOD_CLUSTER.get(), pos, state);
    }

    public @Nullable ResourceLocation species() {
        return species;
    }

    public @Nullable BlockPos anthill() {
        return anthill;
    }

    public void set(@Nullable ResourceLocation species, @Nullable BlockPos anthill) {
        this.species = species;
        this.anthill = anthill == null ? null : anthill.immutable();
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (species != null) {
            output.putString("species", species.toString());
        }
        if (anthill != null) {
            output.putLong("anthill", anthill.asLong());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // A retired species hatches as the one that replaced it.
        species = input.getString("species").map(ResourceLocation::tryParse).map(RetiredSpecies::current).orElse(null);
        anthill = input.getLong("anthill").map(BlockPos::of).orElse(null);
    }

    @Override
    public void collectImplicitComponents(ItemStack components) {
        if (species != null) {
            ItemData.set(components, ModDataComponents.SPECIES.get(), species);
        }
    }

    @Override
    public void applyImplicitComponents(ItemStack components) {
        species = ItemData.get(components, ModDataComponents.SPECIES.get());
    }
}
