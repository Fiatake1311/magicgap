package com.example.examplemod.phy.network;

import com.example.examplemod.ExampleMod;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server → client: the authoritative telekinesis state changed. The client mirrors {@code active}
 * to know when to hijack scroll/attack input, and {@code activationFailed} distinguishes "your
 * toggle press found nothing" (failure sound) from an ordinary release.
 *
 * <p>Sent only on state transitions — toggle on, toggle off, launch, and fail-safe releases —
 * never per tick.</p>
 */
public record TelekinesisStatePayload(boolean active, boolean activationFailed) implements CustomPacketPayload {

    public static final Type<TelekinesisStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "phy_state"));

    public static final StreamCodec<ByteBuf, TelekinesisStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TelekinesisStatePayload::active,
            ByteBufCodecs.BOOL, TelekinesisStatePayload::activationFailed,
            TelekinesisStatePayload::new);

    @Override
    public Type<TelekinesisStatePayload> type() {
        return TYPE;
    }

    /**
     * Registered play-to-client only, so this body executes exclusively on the client — the
     * client-only class is loaded lazily inside the lambda, keeping dedicated servers safe.
     */
    public static void handle(TelekinesisStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.example.examplemod.phy.client.PhyClientState.accept(payload));
    }
}
