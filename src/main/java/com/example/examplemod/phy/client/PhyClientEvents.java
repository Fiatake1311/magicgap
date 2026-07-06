package com.example.examplemod.phy.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.phy.network.PhyLaunchPayload;
import com.example.examplemod.phy.network.PhyScrollPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client input while telekinesis is active (per the server-acked {@link PhyClientState}):
 *
 * <ul>
 *     <li>Mouse wheel — cancelled (so the hotbar doesn't switch) and forwarded as a
 *         {@link PhyScrollPayload}. Sent only on actual scroll notches, never per tick.</li>
 *     <li>Attack click — cancelled (no block breaking / entity attack underneath) and forwarded as
 *         a {@link PhyLaunchPayload}: release + hurl along the look vector.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ExampleMod.MODID, value = Dist.CLIENT)
public final class PhyClientEvents {
    private PhyClientEvents() {}

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (PhyClientState.isActive() && event.getScrollDeltaY() != 0.0D) {
            PacketDistributor.sendToServer(new PhyScrollPayload((float) event.getScrollDeltaY()));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClickInput(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && PhyClientState.isActive()) {
            PacketDistributor.sendToServer(new PhyLaunchPayload());
            event.setSwingHand(true);
            event.setCanceled(true);
            // Optimistic local clear for crisp feel; the server's state ack is authoritative.
            PhyClientState.clear();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PhyClientState.clear();
    }
}
