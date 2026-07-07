package com.example.examplemod.holy.network;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.holy.HolyZone;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Server → client: the complete set of active zones for the player's current dimension. Sent as a
 * full snapshot whenever the set changes (create/remove) and on login / respawn / dimension change,
 * never per tick. The client replaces its rendered set with this.
 */
public record HolyZoneSyncPayload(List<HolyZone> zones) implements CustomPacketPayload {

    public static final Type<HolyZoneSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "holy_zone_sync"));

    public static final StreamCodec<ByteBuf, HolyZoneSyncPayload> STREAM_CODEC = StreamCodec.composite(
            HolyZone.STREAM_CODEC.apply(ByteBufCodecs.list()), HolyZoneSyncPayload::zones,
            HolyZoneSyncPayload::new);

    @Override
    public Type<HolyZoneSyncPayload> type() {
        return TYPE;
    }

    /** Registered play-to-client only, so this body runs solely on the client. */
    public static void handle(HolyZoneSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.example.examplemod.holy.client.HolyZoneClient.accept(payload.zones()));
    }
}
