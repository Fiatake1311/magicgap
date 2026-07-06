package com.example.examplemod.ghost.network;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ghost.GhostTrapHandler;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent from client to server when the Ghost player presses the "trap" keybind (default: G).
 * The packet carries no data – it is a pure "toggle" request. All decisions are made server-side.
 */
public record ToggleTrapPayload() implements CustomPacketPayload {

    public static final Type<ToggleTrapPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "toggle_trap"));

    public static final StreamCodec<ByteBuf, ToggleTrapPayload> STREAM_CODEC =
            StreamCodec.unit(new ToggleTrapPayload());

    @Override
    public Type<ToggleTrapPayload> type() {
        return TYPE;
    }

    /** Runs on the server's main thread thanks to {@link IPayloadContext#enqueueWork}. */
    public static void handle(ToggleTrapPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                GhostTrapHandler.toggle(serverPlayer);
            }
        });
    }
}
