package com.example.examplemod.holy.client;

import com.example.examplemod.holy.HolyZone;

import java.util.List;

/**
 * Client-side mirror of the active zones for the current dimension, populated by
 * {@link com.example.examplemod.holy.network.HolyZoneSyncPayload} and drawn by {@link HolyThreadRenderer}.
 */
public final class HolyZoneClient {
    private HolyZoneClient() {}

    private static volatile List<HolyZone> zones = List.of();

    public static void accept(List<HolyZone> incoming) {
        zones = List.copyOf(incoming);
    }

    public static List<HolyZone> zones() {
        return zones;
    }

    public static void clear() {
        zones = List.of();
    }
}
