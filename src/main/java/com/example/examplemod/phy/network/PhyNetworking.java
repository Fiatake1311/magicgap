package com.example.examplemod.phy.network;

import com.example.examplemod.ExampleMod;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the telekinesis payloads. Custom packets exist ONLY for discrete input events — the
 * keybind toggle, scroll notches, the launch click — and the server's state acks. Entity motion
 * itself rides the vanilla entity move/velocity packets; nothing is sent per tick.
 */
@EventBusSubscriber(modid = ExampleMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class PhyNetworking {
    private PhyNetworking() {}

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(TelekinesisTogglePayload.TYPE, TelekinesisTogglePayload.STREAM_CODEC, TelekinesisTogglePayload::handle);
        registrar.playToServer(PhyScrollPayload.TYPE, PhyScrollPayload.STREAM_CODEC, PhyScrollPayload::handle);
        registrar.playToServer(PhyLaunchPayload.TYPE, PhyLaunchPayload.STREAM_CODEC, PhyLaunchPayload::handle);
        registrar.playToClient(TelekinesisStatePayload.TYPE, TelekinesisStatePayload.STREAM_CODEC, TelekinesisStatePayload::handle);
    }
}
