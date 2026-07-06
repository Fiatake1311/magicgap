package com.example.examplemod.ghost.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ghost.network.ToggleTrapPayload;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;

/**
 * Client-only "trap" keybind (default {@code G}). Pressing it sends a {@link ToggleTrapPayload} to
 * the server, which decides whether to enter or eject from a Magic Bottle.
 */
public final class GhostKeyMappings {
    private GhostKeyMappings() {}

    public static final String CATEGORY = "key.categories.examplemod";

    public static final KeyMapping TRAP_KEY = new KeyMapping(
            "key.examplemod.trap",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            CATEGORY);

    /** Mod-bus registration of the key mapping. */
    @EventBusSubscriber(modid = ExampleMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(TRAP_KEY);
        }
    }

    /** Game-bus polling of the key mapping each client tick. */
    @EventBusSubscriber(modid = ExampleMod.MODID, value = Dist.CLIENT)
    public static final class GameBus {
        private GameBus() {}

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            while (TRAP_KEY.consumeClick()) {
                PacketDistributor.sendToServer(new ToggleTrapPayload());
            }
        }
    }
}
