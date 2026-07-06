package com.example.examplemod.phy.client;

import com.example.examplemod.phy.network.TelekinesisStatePayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Client mirror of the server's authoritative telekinesis state, updated only by
 * {@link TelekinesisStatePayload} acks. While {@code active}, {@link PhyClientEvents} hijacks the
 * scroll wheel (distance) and the attack button (launch).
 */
public final class PhyClientState {
    private PhyClientState() {}

    private static boolean active = false;

    public static boolean isActive() {
        return active;
    }

    /** Local reset — used for optimistic launch feedback and on logout. */
    public static void clear() {
        active = false;
    }

    /** Applies a server ack and plays the matching audio feedback. */
    public static void accept(TelekinesisStatePayload payload) {
        boolean wasActive = active;
        active = payload.active();

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (payload.activationFailed()) {
            player.playSound(SoundEvents.DISPENSER_FAIL, 1.0F, 0.7F);
        } else if (active && !wasActive) {
            player.playSound(SoundEvents.TRIDENT_RETURN, 1.0F, 1.4F);
        }
    }
}
