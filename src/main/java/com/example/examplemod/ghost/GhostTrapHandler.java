package com.example.examplemod.ghost;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Server-side logic for the "Player Ghost Trapping" feature (section 4).
 *
 * <p>A Ghost-class player presses the trap keybind (default {@code G}); the request arrives here via
 * {@link com.example.examplemod.ghost.network.ToggleTrapPayload}. If a nearby empty Magic Bottle is
 * found the player's body vanishes and is bound to that bottle; pressing again ejects them.</p>
 */
public final class GhostTrapHandler {
    private GhostTrapHandler() {}

    /** How far the ghost may be from a bottle to enter it. */
    private static final double SEARCH_RADIUS = 4.0D;

    public static void toggle(ServerPlayer player) {
        if (!GhostClass.isGhost(player)) {
            player.displayClientMessage(Component.translatable("message.examplemod.trap.not_ghost"), true);
            return;
        }
        // A Ghost may bottle themselves even while health-locked at 1 HP (section 4), so no immobilize
        // guard here — entering a bottle is how a downed Ghost tucks itself away.

        if (GhostClass.isTrapped(player)) {
            eject(player);
        } else {
            tryTrap(player);
        }
    }

    private static void tryTrap(ServerPlayer player) {
        BlockPos bottlePos = findNearbyEmptyBottle(player);
        if (bottlePos == null) {
            player.displayClientMessage(Component.translatable("message.examplemod.trap.no_bottle"), true);
            return;
        }

        player.setData(ModAttachments.TRAPPED.get(), true);
        player.setData(ModAttachments.ANCHOR_POS.get(), bottlePos);

        // Vanish the body and freeze it at the bottle.
        player.setInvisible(true);
        player.setInvulnerable(true);
        player.setSilent(true);
        GhostClass.applyFreeze(player);
        player.connection.teleport(bottlePos.getX() + 0.5D, bottlePos.getY(), bottlePos.getZ() + 0.5D,
                player.getYRot(), player.getXRot());

        player.displayClientMessage(Component.translatable("message.examplemod.trap.enter"), true);
    }

    /** Reappear at the bottle. Also called when a trapped player uses {@code /ghost leave}. */
    public static void eject(ServerPlayer player) {
        BlockPos anchor = player.getData(ModAttachments.ANCHOR_POS.get());
        player.setData(ModAttachments.TRAPPED.get(), false);

        player.setInvisible(false);
        player.setInvulnerable(false);
        player.setSilent(false);
        GhostClass.removeFreeze(player);
        player.connection.teleport(anchor.getX() + 0.5D, anchor.getY(), anchor.getZ() + 0.5D,
                player.getYRot(), player.getXRot());

        player.displayClientMessage(Component.translatable("message.examplemod.trap.exit"), true);
    }

    /**
     * Finds the closest empty Magic Bottle near the player: first a dropped bottle item on the
     * ground, otherwise one held by another nearby player. Returns the bottle's block position, or
     * {@code null} if none is in range.
     */
    private static BlockPos findNearbyEmptyBottle(ServerPlayer player) {
        AABB box = player.getBoundingBox().inflate(SEARCH_RADIUS);

        ItemEntity closest = null;
        double best = Double.MAX_VALUE;
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, box,
                e -> isEmptyBottle(e.getItem()))) {
            double d = item.distanceToSqr(player);
            if (d < best) {
                best = d;
                closest = item;
            }
        }
        if (closest != null) {
            return closest.blockPosition();
        }

        for (Player other : player.level().getEntitiesOfClass(Player.class, box)) {
            if (other == player) {
                continue;
            }
            if (isEmptyBottle(other.getMainHandItem()) || isEmptyBottle(other.getOffhandItem())) {
                return other.blockPosition();
            }
        }
        return null;
    }

    private static boolean isEmptyBottle(ItemStack stack) {
        return stack.getItem() instanceof MagicBottleItem && MagicBottleItem.count(stack) == 0;
    }
}
