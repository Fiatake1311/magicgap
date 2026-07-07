package com.example.examplemod.holy.network;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.holy.HolyZonesData;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the Holy Thread zone-sync payload and provides the send helpers.
 */
@EventBusSubscriber(modid = ExampleMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class HolyNetworking {
    private HolyNetworking() {}

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(HolyZoneSyncPayload.TYPE, HolyZoneSyncPayload.STREAM_CODEC, HolyZoneSyncPayload::handle);
    }

    /** Pushes the given level's current zone set to one player (login / respawn / dimension change). */
    public static void syncTo(ServerPlayer player, ServerLevel level) {
        PacketDistributor.sendToPlayer(player, new HolyZoneSyncPayload(HolyZonesData.get(level).zones()));
    }

    /** Pushes a level's current zone set to everyone in it (after a create/remove). */
    public static void syncToLevel(ServerLevel level) {
        HolyZoneSyncPayload payload = new HolyZoneSyncPayload(HolyZonesData.get(level).zones());
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
