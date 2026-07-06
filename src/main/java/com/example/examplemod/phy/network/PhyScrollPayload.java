package com.example.examplemod.phy.network;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.phy.TelekinesisHandler;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client → server: the player scrolled the mouse wheel while levitating an entity. Sent only on an
 * actual scroll notch — never per tick. Carries just the scroll direction; the server owns the
 * distance value and clamps it.
 */
public record PhyScrollPayload(float scrollDeltaY) implements CustomPacketPayload {

    public static final Type<PhyScrollPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "phy_scroll"));

    public static final StreamCodec<ByteBuf, PhyScrollPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, PhyScrollPayload::scrollDeltaY,
            PhyScrollPayload::new);

    @Override
    public Type<PhyScrollPayload> type() {
        return TYPE;
    }

    public static void handle(PhyScrollPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                TelekinesisHandler.adjustDistance(serverPlayer, payload.scrollDeltaY());
            }
        });
    }
}
