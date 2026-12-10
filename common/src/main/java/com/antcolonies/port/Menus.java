package com.antcolonies.port;

import java.util.function.Consumer;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;

/** The newer game's {@code player.openMenu(provider)}, as {@code Menus.open(player, provider)}. */
@Mod.EventBusSubscriber(modid = "antcolonies")
public final class Menus {
    /**
     * A spectator's click opens a block's screen with no extra data on 1.20.1 (the client menu would get none): our
     * blocks open it here with their place, as the newer game asks the provider for it.
     */
    @SubscribeEvent
    public static void openForSpectator(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isSpectator()
                && event.getLevel().getBlockState(event.getPos()).getMenuProvider(event.getLevel(), event.getPos()) instanceof ClientSideData data
                && data instanceof MenuProvider provider) {
            open(player, provider);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
    /** A menu provider that sends its client what the client menu needs (NeoForge's writeClientSideData). */
    public interface ClientSideData {
        void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer);
    }

    public static void open(Player player, MenuProvider provider) {
        open(player, provider, buffer -> {
            if (provider instanceof ClientSideData data) {
                data.writeClientSideData(null, buffer);
            }
        });
    }

    public static void open(Player player, MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extraData) {
        if (player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, provider,
                    buffer -> extraData.accept(new RegistryFriendlyByteBuf(buffer, serverPlayer.level().registryAccess())));
        }
    }

    private Menus() {}
}
