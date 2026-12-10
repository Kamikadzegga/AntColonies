package com.antcolonies.companion;

import com.antcolonies.core.registry.ModAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;
import com.antcolonies.port.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.StreamCodec;
import com.antcolonies.port.CustomData;
import com.antcolonies.port.Attachments;
import net.minecraft.util.ExtraCodecs;

/**
 * A whole companion in a tube.
 *
 * @param entity the saved mob, exactly as a chunk would save it
 * @param data   its companion data, for the tooltip
 * @param name   its name as a Guard
 */
public record CompanionTube(CustomData entity, CompanionData data, Component name, float health, float maxHealth) {
    public static final Codec<CompanionTube> CODEC = RecordCodecBuilder.create(i -> i.group(
            CustomData.CODEC.fieldOf("entity").forGetter(CompanionTube::entity),
            CompanionData.CODEC.fieldOf("data").forGetter(CompanionTube::data),
            ExtraCodecs.COMPONENT.fieldOf("name").forGetter(CompanionTube::name),
            Codec.FLOAT.optionalFieldOf("health", 0F).forGetter(CompanionTube::health),
            Codec.FLOAT.optionalFieldOf("max_health", 0F).forGetter(CompanionTube::maxHealth)
    ).apply(i, CompanionTube::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, CompanionTube> STREAM_CODEC = StreamCodec.composite(
            CustomData.STREAM_CODEC, CompanionTube::entity,
            CompanionData.STREAM_CODEC, CompanionTube::data,
            ByteBufCodecs.COMPONENT, CompanionTube::name,
            ByteBufCodecs.FLOAT, CompanionTube::health,
            ByteBufCodecs.FLOAT, CompanionTube::maxHealth,
            CompanionTube::new);

    /** The same companion without its owner: gone from its data and from the saved mob. */
    public CompanionTube freed() {
        CompoundTag tag = entity.copyTag();
        Attachments.saved(tag, ModAttachments.COMPANION_ID).ifPresent(companion -> companion.remove("owner"));
        return new CompanionTube(CustomData.of(tag), data.withoutOwner(), name, health, maxHealth);
    }
}
