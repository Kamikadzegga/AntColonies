package com.antcolonies.content.menu;

import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ColonyAccess;
import com.antcolonies.content.item.TweezersItem;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The colony overview: the Terrarium's slots and upgrades. What it shows comes from the client's synced copy of the Terrarium. */
public class TerrariumMenu extends BaseMenu {
    public static final int BUTTON_TAKE_WORKERS = 3;
    public static final int INVENTORY_X = 66;
    public static final int INVENTORY_Y = 154;

    private final TerrariumBlockEntity terrarium;

    public TerrariumMenu(int containerId, Inventory inventory, TerrariumBlockEntity terrarium) {
        super(ModMenus.TERRARIUM.get(), containerId);
        this.terrarium = terrarium;
        addSlot(new FilteredSlot(terrarium, TerrariumBlockEntity.SLOT_QUEEN, 8, 20,
                stack -> stack.is(ModItems.QUEEN_TEST_TUBE.get()) || stack.is(ModItems.TEST_TUBE.get()), 1));
        addSlot(new FilteredSlot(terrarium, TerrariumBlockEntity.SLOT_FOOD, 26, 44, TerrariumBlockEntity::isFood, 64));
        addSlot(new FilteredSlot(terrarium, TerrariumBlockEntity.SLOT_FEED, 8, 44, terrarium::isFeed, 64));
        addSlot(new FilteredSlot(terrarium, TerrariumBlockEntity.SLOT_OUTPUT, 8, 68, stack -> false, 64));
        for (int i = 0; i < TerrariumBlockEntity.UPGRADE_SLOTS; i++) {
            addUpgradeSlot(new FilteredSlot(terrarium.upgrades(), i, 8 + (i % 2) * 18, 94 + (i / 2) * 18, TerrariumBlockEntity::acceptsUpgrade, 1));
        }
        addPlayerInventory(inventory, INVENTORY_X, INVENTORY_Y);
    }

    /** An empty Test Tube in the Queen slot takes the Queen out, so shift-clicked tubes go to the feed slot instead. */
    @Override
    protected boolean quickMovesInto(int slot, ItemStack stack) {
        return !(slot == 0 && stack.is(ModItems.TEST_TUBE.get()));
    }

    public static TerrariumMenu fromNetwork(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        if (inventory.player.level().getBlockEntity(pos) instanceof TerrariumBlockEntity terrarium) {
            return new TerrariumMenu(containerId, inventory, terrarium);
        }
        return new TerrariumMenu(containerId, inventory,
                new TerrariumBlockEntity(pos, ModBlocks.TERRARIUM.get().defaultBlockState()));
    }

    public TerrariumBlockEntity terrarium() {
        return terrarium;
    }

    public Colony colony() {
        return terrarium.colony();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return id == BUTTON_TAKE_WORKERS && TweezersItem.takeFromColony(player, terrarium);
    }

    /**
     * A Jobs page button ({@link AdjustSitePayload}): the site is named by its place, so a list re-sorted meanwhile can't send
     * the click to another site. Only this colony's loaded job sites, and only the ant, mode, on/off and priority actions.
     */
    public boolean adjustSite(Player player, BlockPos pos, int action) {
        if (action < 0 || action > StructureMenu.CYCLE_PRIORITY || !player.level().isLoaded(pos)
                || !(player.level().getBlockEntity(pos) instanceof StructureBlockEntity site) || !site.kind().job().any()
                || !terrarium.getBlockPos().equals(site.terrarium())) {
            return false;
        }
        StructureMenu.adjust(site, action);
        // The Jobs page reads the colony's list: the site's new settings go in now, and out with the next coalesced sync.
        ColonyAccess.refreshAssignment(terrarium.colony(), pos, site.requested(), site.mode().ordinal(), site.priority(), site.enabled());
        terrarium.setChanged();
        terrarium.syncSoon();
        return true;
    }

    /** A Jobs page click as it comes from a screen: refused from a spectator and from a screen that is no longer valid. */
    public boolean siteButton(Player player, BlockPos pos, int action) {
        return !player.isSpectator() && stillValid(player) && adjustSite(player, pos, action);
    }

    @Override
    public boolean stillValid(Player player) {
        return terrarium.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return super.quickMoveStack(player, index);
    }

    public @Nullable ItemStack queenSlot() {
        return terrarium.getItem(TerrariumBlockEntity.SLOT_QUEEN);
    }
}
