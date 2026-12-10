package com.antcolonies.port;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** The vanilla item data the mod uses, bridged to where 1.20.1 keeps it. */
public final class DataComponents {
    public static final DataComponentType<Component> CUSTOM_NAME = DataComponentType.bridge(new ResourceLocation("custom_name"),
            stack -> stack.hasCustomHoverName() ? stack.getHoverName() : null,
            (stack, name) -> {
                if (name == null) {
                    stack.resetHoverName();
                } else {
                    stack.setHoverName(name);
                }
            });

    private DataComponents() {}
}
