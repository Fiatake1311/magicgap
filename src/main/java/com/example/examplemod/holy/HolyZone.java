package com.example.examplemod.holy;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * An active containment zone: a convex quadrilateral defined by 4 ordered anchor {@link BlockPos}
 * corners (1→2→3→4→1). Identified by a stable {@link UUID} so it can be synced and removed.
 *
 * <p>Containment is a pure 2D (XZ) point-in-polygon test on the block centres — the barrier is a
 * vertical wall along each edge, infinite in height.</p>
 */
public record HolyZone(UUID id, UUID owner, List<BlockPos> corners) {

    public static final StreamCodec<ByteBuf, HolyZone> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, HolyZone::id,
            UUIDUtil.STREAM_CODEC, HolyZone::owner,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), HolyZone::corners,
            HolyZone::new);

    /** Ray-casting point-in-polygon test on the XZ plane, using corner block centres. */
    public boolean contains(double px, double pz) {
        boolean inside = false;
        int n = corners.size();
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double xi = corners.get(i).getX() + 0.5D, zi = corners.get(i).getZ() + 0.5D;
            double xj = corners.get(j).getX() + 0.5D, zj = corners.get(j).getZ() + 0.5D;
            boolean crosses = (zi > pz) != (zj > pz)
                    && px < (xj - xi) * (pz - zi) / (zj - zi) + xi;
            if (crosses) {
                inside = !inside;
            }
        }
        return inside;
    }

    public boolean hasAnchor(BlockPos pos) {
        return corners.contains(pos);
    }

    // ---- validation --------------------------------------------------------

    /**
     * True when the 4 ordered points form a simple, strictly convex quadrilateral: all distinct in
     * XZ, and every turn (cross product of consecutive edges) shares the same sign — which also
     * rejects self-intersecting "bowtie" orderings.
     */
    public static boolean isConvexQuad(List<BlockPos> pts) {
        if (pts.size() != 4) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            for (int k = i + 1; k < 4; k++) {
                if (pts.get(i).getX() == pts.get(k).getX() && pts.get(i).getZ() == pts.get(k).getZ()) {
                    return false; // two corners share a column
                }
            }
        }
        int sign = 0;
        for (int i = 0; i < 4; i++) {
            BlockPos a = pts.get(i), b = pts.get((i + 1) % 4), c = pts.get((i + 2) % 4);
            long abx = b.getX() - a.getX(), abz = b.getZ() - a.getZ();
            long bcx = c.getX() - b.getX(), bcz = c.getZ() - b.getZ();
            long cross = abx * bcz - abz * bcx;
            if (cross != 0) {
                int s = cross > 0 ? 1 : -1;
                if (sign == 0) {
                    sign = s;
                } else if (s != sign) {
                    return false; // reflex/self-intersecting turn
                }
            }
        }
        return sign != 0;
    }

    // ---- NBT (for SavedData) ----------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putUUID("owner", owner);
        long[] packed = new long[corners.size()];
        for (int i = 0; i < corners.size(); i++) {
            packed[i] = corners.get(i).asLong();
        }
        tag.putLongArray("corners", packed);
        return tag;
    }

    public static HolyZone load(CompoundTag tag) {
        List<BlockPos> corners = new ArrayList<>(4);
        for (long packed : tag.getLongArray("corners")) {
            corners.add(BlockPos.of(packed));
        }
        UUID owner = tag.hasUUID("owner") ? tag.getUUID("owner") : new UUID(0L, 0L);
        return new HolyZone(tag.getUUID("id"), owner, corners);
    }
}
