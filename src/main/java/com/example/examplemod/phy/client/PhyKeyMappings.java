package com.example.examplemod.phy.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ghost.client.GhostKeyMappings;
import com.example.examplemod.phy.network.TelekinesisTogglePayload;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;

/**
 * The "Toggle Telekinesis" keybind (default {@code V}). Pressing it sends a
 * {@link TelekinesisTogglePayload}; the server decides whether that activates (crosshair raytrace
 * hit), fails (nothing found — client plays a fail sound), or releases the held entity.
 */
public final class PhyKeyMappings {
    private PhyKeyMappings() {}

    public static final KeyMapping TOGGLE_TELEKINESIS = new KeyMapping(
            "key.examplemod.telekinesis",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            GhostKeyMappings.CATEGORY);

    /** Mod-bus registration of the key mapping. */
    @EventBusSubscriber(modid = ExampleMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(TOGGLE_TELEKINESIS);
        }
    }

    /** Game-bus polling of the key mapping each client tick. */
    @EventBusSubscriber(modid = ExampleMod.MODID, value = Dist.CLIENT)
    public static final class GameBus {
        private GameBus() {}

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            while (TOGGLE_TELEKINESIS.consumeClick()) {
                if (Minecraft.getInstance().player != null) {
                    PacketDistributor.sendToServer(new TelekinesisTogglePayload());
                }
            }
        }
    }
}
