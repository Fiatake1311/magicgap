package com.example.examplemod.holy;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.holy.network.HolyNetworking;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Server-side behaviour of the containment zones:
 * <ul>
 *     <li>{@link EntityTickEvent.Post} — the barrier: a monster ({@link Enemy}) that crossed a zone
 *         edge this tick is snapped back to where it started the tick, so it can neither leave nor
 *         enter. Passive mobs and players are ignored.</li>
 *     <li>{@link BlockEvent.BreakEvent} — breaking any anchor block dissolves that zone.</li>
 *     <li>Player login / respawn / dimension change — push the current dimension's zones to the client.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ExampleMod.MODID)
public final class HolyThreadEvents {
    private HolyThreadEvents() {}

    // ---- barrier physics ---------------------------------------------------

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Enemy) || !(event.getEntity() instanceof LivingEntity monster)
                || !(monster.level() instanceof ServerLevel level)) {
            return;
        }

        double px = monster.xo, pz = monster.zo;      // position at the start of this tick
        double cx = monster.getX(), cz = monster.getZ(); // position after this tick's move
        if (px == cx && pz == cz) {
            return; // no horizontal movement this tick
        }

        HolyZonesData data = HolyZonesData.get(level);
        if (data.isEmpty()) {
            return;
        }

        for (HolyZone zone : data.zones()) {
            // Crossing an edge flips the inside/outside test between the two positions.
            if (zone.contains(px, pz) != zone.contains(cx, cz)) {
                monster.setPos(px, monster.getY(), pz); // undo the horizontal step — an invisible wall
                monster.setDeltaMovement(0.0D, monster.getDeltaMovement().y, 0.0D);
                monster.hurtMarked = true;             // force a velocity sync so the client agrees
                if (monster instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
                return;
            }
        }
    }

    // ---- anchor break dissolves the zone -----------------------------------

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && HolyZonesData.get(level).removeByAnchor(event.getPos())) {
            HolyNetworking.syncToLevel(level);
        }
    }

    // ---- sneak-right-click an anchor to cancel (owner / OP only) ------------

    @SubscribeEvent
    public static void onAnchorInteract(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        BlockPos pos = event.getPos();
        HolyZonesData data = HolyZonesData.get(level);
        HolyZone zone = data.findByAnchor(pos);
        if (zone == null) {
            return; // not an anchor block — leave normal interaction alone
        }

        // From here on this click belongs to the zone system: consume it either way.
        event.setCanceled(true);

        boolean allowed = player.getUUID().equals(zone.owner()) || player.hasPermissions(2);
        if (!allowed) {
            player.displayClientMessage(Component.translatable("message.examplemod.holy.deny"), false);
            level.playSound(null, pos, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8F, 1.0F);
            return;
        }

        // Deactivate: drop the barrier + client lines, refund one thread, play the unbind sound.
        data.remove(zone);
        HolyNetworking.syncToLevel(level);

        ItemStack refund = new ItemStack(ExampleMod.HOLY_THREAD.get());
        if (!player.getInventory().add(refund)) {
            Block.popResource(level, pos, refund); // inventory full → drop at the anchor
        }
        level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6F, 1.2F);
        player.displayClientMessage(Component.translatable("message.examplemod.holy.cancelled"), true);
    }

    // ---- keep clients in sync ----------------------------------------------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sync(event.getEntity());
    }

    private static void sync(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.level() instanceof ServerLevel level) {
            HolyNetworking.syncTo(serverPlayer, level);
        }
    }
}
