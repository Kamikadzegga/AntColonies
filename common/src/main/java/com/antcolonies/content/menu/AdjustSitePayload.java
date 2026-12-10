package com.antcolonies.content.menu;

import com.antcolonies.AntColonies;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import com.antcolonies.port.ByteBufCodecs;
import com.antcolonies.port.StreamCodec;
import com.antcolonies.port.CustomPacketPayload;
import com.antcolonies.port.RegisterPayloadHandlersEvent;
import com.antcolonies.port.IPayloadContext;

/** A player to the server: a button on the Formicarium's Jobs page, naming the job site by its place (see {@link StructureMenu#adjust}). */
public record AdjustSitePayload(BlockPos site, int action) implements CustomPacketPayload {
    public static final Type<AdjustSitePayload> TYPE = new Type<>(AntColonies.id("adjust_site"));
    public static final StreamCodec<ByteBuf, AdjustSitePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BLOCK_POS, AdjustSitePayload::site, ByteBufCodecs.VAR_INT, AdjustSitePayload::action, AdjustSitePayload::new);

    @Override
    public Type<AdjustSitePayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(AntColonies.NETWORK_VERSION).playToServer(TYPE, STREAM_CODEC, AdjustSitePayload::handle);
    }

    private static void handle(AdjustSitePayload payload, IPayloadContext context) {
        if (context.player().containerMenu instanceof TerrariumMenu menu) {
            menu.siteButton(context.player(), payload.site(), payload.action());
        }
    }
}
