package com.antcolonies.client;

import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.SpeciesUpgrade;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.colony.species.AntLook;
import com.mojang.serialization.Codec;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import com.antcolonies.port.ARGB;
import com.antcolonies.port.ItemData;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import org.jspecify.annotations.Nullable;

/** The newer game's item tint {@code antcolonies:species}: the color of the species an item holds, on tint index 1 of its model. */
public record SpeciesTint(Part part, int fallback) {
    /** The tint index of the species-coloured layer in the item models; the others stay white. */
    private static final int LAYER = 1;

    public enum Part implements StringRepresentable {
        BODY("body"), GASTER("gaster"), ACCENT("accent"), CRYSTAL("crystal");

        public static final Codec<Part> CODEC = StringRepresentable.fromEnum(Part::values);
        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /** Each species item's tint, as their item model definitions give it on the newer game. */
    public static void register(RegisterColorHandlersEvent.Item event) {
        register(event, new SpeciesTint(Part.BODY, -1), ModItems.ANT_EGG.get(), ModItems.ANT_LARVA.get());
        register(event, new SpeciesTint(Part.GASTER, -1), ModItems.ANT_TEST_TUBE.get(), ModItems.QUEEN_TEST_TUBE.get());
        register(event, new SpeciesTint(Part.CRYSTAL, -1), ModItems.GENETIC_SAMPLE.get());
        register(event, new SpeciesTint(Part.CRYSTAL, 0xFFA0A0A0), ModItems.SPECIES_UPGRADE.get());
    }

    private static void register(RegisterColorHandlersEvent.Item event, SpeciesTint tint, ItemLike... items) {
        event.register((stack, index) -> index == LAYER ? tint.calculate(stack, null, null) : -1, items);
    }

    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
        ResourceLocation species = species(stack);
        if (species == null) {
            return fallback;
        }
        AntLook look = ClientSpecies.look(species);
        int rgb = switch (part) {
            case BODY -> look.body();
            case GASTER -> look.gaster();
            case ACCENT -> look.accent();
            case CRYSTAL -> look.crystal().orElse(look.gaster());
        };
        return ARGB.opaque(rgb);
    }

    private static @Nullable ResourceLocation species(ItemStack stack) {
        QueenData queen = ItemData.get(stack, ModDataComponents.QUEEN.get());
        if (queen != null) {
            return queen.species();
        }
        AntSample ants = ItemData.get(stack, ModDataComponents.ANTS.get());
        if (ants != null) {
            return ants.species();
        }
        SpeciesUpgrade upgrade = ItemData.get(stack, ModDataComponents.SPECIES_UPGRADE.get());
        if (upgrade != null) {
            return upgrade.species();
        }
        return ItemData.get(stack, ModDataComponents.SPECIES.get());
    }
}
