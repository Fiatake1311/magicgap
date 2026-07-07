package com.example.examplemod.holy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-dimension persistent store of active {@link HolyZone}s. Zones live until an anchor block is
 * broken, so they must survive restarts — hence {@link SavedData}, one file per level.
 */
public class HolyZonesData extends SavedData {
    private static final String FILE = "magic_bottle_holy_zones";

    private final List<HolyZone> zones = new ArrayList<>();

    public static HolyZonesData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(HolyZonesData::new, HolyZonesData::load, DataFixTypes.SAVED_DATA_MAP_DATA),
                FILE);
    }

    public List<HolyZone> zones() {
        return zones;
    }

    public boolean isEmpty() {
        return zones.isEmpty();
    }

    public void add(HolyZone zone) {
        zones.add(zone);
        setDirty();
    }

    /** Removes any zone anchored on {@code pos}. Returns true if a zone was removed. */
    public boolean removeByAnchor(BlockPos pos) {
        if (zones.removeIf(z -> z.hasAnchor(pos))) {
            setDirty();
            return true;
        }
        return false;
    }

    /** The active zone anchored on {@code pos}, or null. */
    public HolyZone findByAnchor(BlockPos pos) {
        for (HolyZone zone : zones) {
            if (zone.hasAnchor(pos)) {
                return zone;
            }
        }
        return null;
    }

    public void remove(HolyZone zone) {
        if (zones.remove(zone)) {
            setDirty();
        }
    }

    // ---- persistence -------------------------------------------------------

    public static HolyZonesData load(CompoundTag tag, HolderLookup.Provider registries) {
        HolyZonesData data = new HolyZonesData();
        ListTag list = tag.getList("zones", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            data.zones.add(HolyZone.load(list.getCompound(i)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (HolyZone zone : zones) {
            list.add(zone.save());
        }
        tag.put("zones", list);
        return tag;
    }
}
