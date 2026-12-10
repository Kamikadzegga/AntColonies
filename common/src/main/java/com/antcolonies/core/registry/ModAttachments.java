package com.antcolonies.core.registry;

import java.util.List;
import java.util.function.Supplier;

import com.antcolonies.AntColonies;
import com.antcolonies.companion.CompanionCart;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.port.AttachmentType;
import com.antcolonies.port.Attachments;
import com.antcolonies.port.RegisterPayloadHandlersEvent;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;

public final class ModAttachments {
    /** On a player: the species whose wild nests they have caught from. The first catch from each kind of nest is always a Queen. */
    public static final Supplier<AttachmentType<List<ResourceLocation>>> NESTS_CAUGHT = add(
            AttachmentType.<List<ResourceLocation>>builder(AntColonies.id("nests_caught"), () -> List.of())
                    .serialize(ResourceLocation.CODEC.listOf().fieldOf("species")).copyOnDeath().build());

    public static final ResourceLocation COMPANION_ID = AntColonies.id("companion");
    /** On an ant that was recruited: all that makes it this one companion. Every client that sees it knows it too. */
    public static final Supplier<AttachmentType<CompanionData>> COMPANION = add(
            AttachmentType.<CompanionData>builder(COMPANION_ID, () -> {
                throw new IllegalStateException("A mob only becomes a companion by being recruited");
            }).serialize(CompanionData.MAP_CODEC).sync(CompanionData.STREAM_CODEC).build());

    /** On a Cart Ant: what its cart holds. */
    public static final Supplier<AttachmentType<CompanionCart>> COMPANION_CART = add(
            AttachmentType.serializable(AntColonies.id("companion_cart"), CompanionCart::new).build());

    public static void register(IEventBus modBus, IEventBus gameBus) {
        Attachments.register(modBus, gameBus);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        Attachments.register(event);
    }

    private static <T> Supplier<AttachmentType<T>> add(AttachmentType<T> type) {
        Attachments.add(type);
        return () -> type;
    }

    private ModAttachments() {}
}
