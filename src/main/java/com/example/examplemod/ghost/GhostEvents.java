package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Game-bus event handlers that drive the Ghost system:
 * <ol>
 *     <li>{@link LivingDamageEvent.Pre} – Ghosts cannot die; a lethal hit is negated and locks them
 *         into the Immobilized State instead.</li>
 *     <li>{@link LivingChangeTargetEvent} – hostile Ghost mobs never target Ghost-class players.</li>
 *     <li>{@link PlayerTickEvent.Post} – ticks down the immobilize timer and keeps frozen/trapped
 *         players pinned in place.</li>
 *     <li>Interaction events – a restricted (immobilized or trapped) player cannot attack, use items
 *         or interact with blocks/entities.</li>
 * </ol>
 */
@EventBusSubscriber(modid = ExampleMod.MODID)
public final class GhostEvents {
    private GhostEvents() {}

    // ---- 1. death lock -> Immobilized State -------------------------------

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }

        if (entity instanceof ServerPlayer player && GhostClass.isGhost(player)) {
            handlePlayerDamage(event, player);
        }
    }

    /** Ghost players never die: a hit that would leave them at &le;1 HP freezes them at 1 HP instead. */
    private static void handlePlayerDamage(LivingDamageEvent.Pre event, ServerPlayer player) {
        // Already frozen or bottled: immune to everything.
        if (GhostClass.isImmobilized(player) || GhostClass.isTrapped(player)) {
            event.setNewDamage(0.0F);
            return;
        }
        if (player.getHealth() - event.getNewDamage() <= 1.0F) {
            event.setNewDamage(0.0F);
            GhostClass.startImmobilized(player);
        }
    }

    // ---- 2. monsters ignore Ghost players ---------------------------------

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target instanceof Player targetPlayer
                && GhostClass.isGhost(targetPlayer)
                && GhostClass.isGhostEntity(event.getEntity())) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    // ---- 3. per-tick upkeep for frozen / trapped players ------------------

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        if (GhostClass.isImmobilized(player)) {
            int remaining = player.getData(ModAttachments.IMMOBILIZE_TICKS.get()) - 1;
            player.setData(ModAttachments.IMMOBILIZE_TICKS.get(), remaining);
            if (remaining <= 0) {
                GhostClass.endImmobilized(player);
            } else {
                if (player.getHealth() < 1.0F) {
                    player.setHealth(1.0F);
                }
                GhostClass.enforceAnchor(player);
            }
        } else if (GhostClass.isTrapped(player)) {
            GhostClass.enforceAnchor(player);
        }
    }

    // ---- 4. block actions while restricted --------------------------------

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (GhostClass.isRestricted(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (GhostClass.isRestricted(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (GhostClass.isRestricted(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (GhostClass.isRestricted(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (GhostClass.isRestricted(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
