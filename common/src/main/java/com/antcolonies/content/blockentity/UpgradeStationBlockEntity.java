package com.antcolonies.content.blockentity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.antcolonies.content.item.SpeciesUpgrade;
import com.antcolonies.content.menu.UpgradeStationMenu;
import com.antcolonies.core.registry.ModBlockEntities;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.upgrade.SpeciesUpgradeKind;
import com.antcolonies.port.Menus;
import com.antcolonies.port.ItemData;
import com.antcolonies.port.PortBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import com.antcolonies.port.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.antcolonies.port.ValueInput;
import com.antcolonies.port.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Makes a species upgrade from an Upgrade Base and the species' signature material, or raises one a tier. */
public class UpgradeStationBlockEntity extends PortBlockEntity implements Menus.ClientSideData, WorldlyContainer, MenuProvider {
    public static final int SLOT_BASE = 0;
    public static final int SLOT_MATERIAL = 1;
    /** The highest tier a species upgrade is raised to. */
    public static final int MAX_TIER = 3;

    private NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    private SpeciesUpgradeKind selected = SpeciesUpgradeKind.EXTRACTION;

    public UpgradeStationBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.UPGRADE_STATION.get(), pos, state);
    }

    public SpeciesUpgradeKind selected() {
        return selected;
    }

    public void select(SpeciesUpgradeKind kind) {
        selected = kind;
        setChanged();
    }

    /** What the inputs make, and how much material it takes. */
    public record Result(ItemStack output, int materialCount) {}

    public static int materialFor(int tier) {
        return 4 << (tier - 1);
    }

    public static Optional<Result> result(HolderLookup.@Nullable Provider registries, ItemStack base, ItemStack material, SpeciesUpgradeKind kind) {
        if (registries == null || material.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation species = speciesWithSignature(registries, material);
        if (species == null) {
            return Optional.empty();
        }
        SpeciesUpgrade upgrade;
        if (base.is(ModItems.UPGRADE_BASE.get())) {
            upgrade = new SpeciesUpgrade(species, kind, 1);
        } else {
            SpeciesUpgrade existing = ItemData.get(base, ModDataComponents.SPECIES_UPGRADE.get());
            if (existing == null || existing.tier() >= MAX_TIER || !existing.species().equals(species)) {
                return Optional.empty();
            }
            upgrade = new SpeciesUpgrade(species, existing.kind(), existing.tier() + 1);
        }
        int needed = materialFor(upgrade.tier());
        if (material.getCount() < needed) {
            return Optional.empty();
        }
        ItemStack output = new ItemStack(ModItems.SPECIES_UPGRADE.get());
        ItemData.set(output, ModDataComponents.SPECIES_UPGRADE.get(), upgrade);
        return Optional.of(new Result(output, needed));
    }

    public static @Nullable ResourceLocation speciesWithSignature(HolderLookup.Provider registries, ItemStack material) {
        var lookup = registries.lookup(ModRegistries.SPECIES);
        if (lookup.isEmpty()) {
            return null;
        }
        for (var entry : lookup.get().listElements().toList()) {
            AntSpecies species = entry.value();
            if (species.signature().isPresent() && material.is(species.signature().get())) {
                return entry.key().location();
            }
        }
        return null;
    }

    /** Every species with a signature material, for JEI. */
    public static Map<ResourceLocation, AntSpecies> withSignatures(HolderLookup.Provider registries) {
        LinkedHashMap<ResourceLocation, AntSpecies> map = new LinkedHashMap<>();
        registries.lookup(ModRegistries.SPECIES).ifPresent(lookup -> lookup.listElements()
                .filter(entry -> entry.value().signature().isPresent())
                .forEach(entry -> map.put(entry.key().location(), entry.value())));
        return map;
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, count);
        setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    /** The base slot takes an Upgrade Base or a species upgrade to raise; the material slot, a species' signature material. */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == SLOT_BASE) {
            SpeciesUpgrade upgrade = ItemData.get(stack, ModDataComponents.SPECIES_UPGRADE.get());
            return stack.is(ModItems.UPGRADE_BASE.get()) || stack.is(ModItems.SPECIES_UPGRADE.get()) && upgrade != null && upgrade.tier() < MAX_TIER;
        }
        return level == null || speciesWithSignature(level.registryAccess(), stack) != null;
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    private static final int[] NO_SLOTS = {};

    /** Closed to hoppers, as it is to pipes: what it makes is taken by hand, so automation has nothing to do here. */
    @Override
    public int[] getSlotsForFace(Direction side) {
        return NO_SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.antcolonies.upgrade_station");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new UpgradeStationMenu(containerId, inventory, this);
    }

    /** Its place, for the client's screen: written on every opening (a spectator's and a machine's too). */
    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(worldPosition);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null) {
            Containers.dropContents(level, pos, items);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(2, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input.tag(), items);
        selected = SpeciesUpgradeKind.values()[Mth.clamp(input.getIntOr("selected", 0), 0, SpeciesUpgradeKind.values().length - 1)];
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output.tag(), items);
        output.putInt("selected", selected.ordinal());
    }
}
