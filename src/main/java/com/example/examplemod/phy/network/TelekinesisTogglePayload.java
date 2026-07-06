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
 * Client → server: the player pressed the "Toggle Telekinesis" keybind. Pure trigger; the server
 * decides whether this activates (raytrace hit), fails (nothing on the crosshair), or releases the
 * currently held entity, and reports back via {@link TelekinesisStatePayload}.
 */
public record TelekinesisTogglePayload() implements CustomPacketPayload {

    public static final Type<TelekinesisTogglePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "phy_toggle"));

    public static final StreamCodec<ByteBuf, TelekinesisTogglePayload> STREAM_CODEC =
            StreamCodec.unit(new TelekinesisTogglePayload());

    @Override
    public Type<TelekinesisTogglePayload> type() {
        return TYPE;
    }

    public static void handle(TelekinesisTogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                TelekinesisHandler.toggle(serverPlayer);
            }
        });
    }
}
