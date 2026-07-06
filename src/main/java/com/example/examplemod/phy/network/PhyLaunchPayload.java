package com.example.examplemod.phy.network;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.phy.TelekinesisHandler;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client → server: the player left-clicked while levitating an entity — launch it. Pure trigger,
 * no data; the server validates that a controlled entity actually exists.
 */
public record PhyLaunchPayload() implements CustomPacketPayload {

    public static final Type<PhyLaunchPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "phy_launch"));

    public static final StreamCodec<ByteBuf, PhyLaunchPayload> STREAM_CODEC =
            StreamCodec.unit(new PhyLaunchPayload());

    @Override
    public Type<PhyLaunchPayload> type() {
        return TYPE;
    }

    public static void handle(PhyLaunchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                TelekinesisHandler.launch(serverPlayer);
            }
        });
    }
}
