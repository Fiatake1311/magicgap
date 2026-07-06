package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Central helper for the Human / Ghost class distinction and the near-death "Immobilized" state.
 *
 * <p>All state lives in {@link ModAttachments}; this class is just behaviour on top of it.</p>
 */
public final class GhostClass {
    private GhostClass() {}

    /** 5 minutes, in ticks. */
    public static final int IMMOBILIZE_DURATION_TICKS = 5 * 60 * 20;

    /** Attribute modifier that pins movement speed to 0 while frozen. */
    private static final ResourceLocation FREEZE_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "immobilized_freeze");
    private static final AttributeModifier FREEZE_MODIFIER = new AttributeModifier(
            FREEZE_MODIFIER_ID, -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    // ---- class membership -------------------------------------------------

    public static boolean isGhost(Player player) {
        return player.getData(ModAttachments.GHOST.get());
    }

    public static void setGhost(Player player, boolean ghost) {
        player.setData(ModAttachments.GHOST.get(), ghost);
    }

    /**
     * Whether an entity counts as a member of the Ghost class.
     * Players use their attachment; hostile monsters ({@link Enemy}) and anything in the
     * {@link ModTags#GHOST} tag are ghosts automatically.
     */
    public static boolean isGhostEntity(Entity entity) {
        if (entity instanceof Player player) {
            return isGhost(player);
        }
        if (entity.getType().is(ModTags.GHOST)) {
            return true;
        }
        return entity instanceof Enemy;
    }

    // ---- immobilized / trapped queries -----------------------------------

    public static boolean isImmobilized(Player player) {
        return player.getData(ModAttachments.IMMOBILIZE_TICKS.get()) > 0;
    }

    public static boolean isTrapped(Player player) {
        return player.getData(ModAttachments.TRAPPED.get());
    }

    /** True when the player must not attack, use items or interact (immobilized or bottled). */
    public static boolean isRestricted(Player player) {
        return isImmobilized(player) || isTrapped(player);
    }

    // ---- immobilized state -----------------------------------------------

    /**
     * Puts a ghost player into the Immobilized State: health locked at 1 HP, frozen in place,
     * unable to act, for {@link #IMMOBILIZE_DURATION_TICKS} ticks.
     */
    public static void startImmobilized(ServerPlayer player) {
        player.setData(ModAttachments.IMMOBILIZE_TICKS.get(), IMMOBILIZE_DURATION_TICKS);
        player.setData(ModAttachments.ANCHOR_POS.get(), player.blockPosition());
        player.setHealth(1.0F);
        applyFreeze(player);
        // High-amplitude slowness as a visual cue; the real freeze is the anchor rubber-band.
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                IMMOBILIZE_DURATION_TICKS, 255, false, false));
        player.displayClientMessage(
                Component.translatable("message.examplemod.immobilized_start"), false);
    }

    /** Ends the Immobilized State and fully resets the player. Called after the timer expires. */
    public static void endImmobilized(ServerPlayer player) {
        player.setData(ModAttachments.IMMOBILIZE_TICKS.get(), 0);
        removeFreeze(player);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.setHealth(player.getMaxHealth());
        player.displayClientMessage(
                Component.translatable("message.examplemod.immobilized_end"), false);
    }

    // ---- freeze helpers ---------------------------------------------------

    public static void applyFreeze(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(FREEZE_MODIFIER_ID)) {
            speed.addTransientModifier(FREEZE_MODIFIER);
        }
    }

    public static void removeFreeze(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(FREEZE_MODIFIER_ID);
        }
    }

    /**
     * Keeps a frozen player pinned to their anchor. Attribute speed = 0 stops server-side motion;
     * this rubber-bands the client so it cannot mispredict its way out of the freeze.
     */
    public static void enforceAnchor(ServerPlayer player) {
        BlockPos anchor = player.getData(ModAttachments.ANCHOR_POS.get());
        double x = anchor.getX() + 0.5D;
        double y = anchor.getY();
        double z = anchor.getZ() + 0.5D;
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        if (player.distanceToSqr(x, y, z) > 0.02D) {
            player.connection.teleport(x, y, z, player.getYRot(), player.getXRot());
        }
    }
}
