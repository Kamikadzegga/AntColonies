package com.antcolonies.port;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;

/** 1.20.1 stand-in for NeoForge's IMenuTypeExtension.create: menus whose client side reads extra data. */
public final class IMenuTypeExtension {
    @FunctionalInterface
    public interface NetworkFactory<T extends AbstractContainerMenu> {
        T create(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer);
    }

    public static <T extends AbstractContainerMenu> MenuType<T> create(NetworkFactory<T> factory) {
        return IForgeMenuType.create((id, inventory, buffer) ->
                factory.create(id, inventory, new RegistryFriendlyByteBuf(buffer, inventory.player.level().registryAccess())));
    }

    private IMenuTypeExtension() {}
}
