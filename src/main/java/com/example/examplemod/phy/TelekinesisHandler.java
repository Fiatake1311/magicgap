package com.example.examplemod.phy;

import com.example.examplemod.phy.network.TelekinesisStatePayload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/**
 * Server-authoritative telekinesis logic, driven by the "Toggle Telekinesis" keybind.
 *
 * <p>Lifecycle: {@link #toggle} activates (one raytrace; failure is reported so the client can play
 * a fail sound) or releases. While active, {@link #serverTick} — invoked from the player tick —
 * runs the physics. Every state transition is acked to the owning client with a
 * {@link TelekinesisStatePayload} so its input hijacking (scroll/attack) always mirrors the truth.</p>
 *
 * <p>The hold is a proportional velocity controller with <b>swing feed-forward</b>: the corrective
 * pull steers the entity to the crosshair anchor, while the anchor's own tick-to-tick velocity
 * (derived from the player's camera rotation, which vanilla already syncs — no extra packets) is
 * added on top. Flick your view and the entity whips with it, carrying real momentum; toggle off
 * mid-swing and it flies off on that momentum, dealing kinetic impact damage where it lands.</p>
 *
 * <p>Performance contract:</p>
 * <ul>
 *     <li>The entity raytrace runs exactly once, at activation; afterwards the target is resolved
 *         by its cached network ID (an O(1) map lookup).</li>
 *     <li>All motion goes through {@code setDeltaMovement} — never a teleport — so clients see
 *         ordinary, smoothly interpolated entity movement.</li>
 *     <li>No persistent entity state is touched (no NoAI / NoGravity flags), so "cleanup" is just
 *         clearing the player's cached ID; a dead, unloaded or stolen target can never leak.</li>
 * </ul>
 */
public final class TelekinesisHandler {
    private TelekinesisHandler() {}

    public static final double MAX_DISTANCE = 30.0D;
    public static final double MIN_DISTANCE = 3.0D;
    /** Blocks of distance change per scroll-wheel notch. */
    public static final double SCROLL_STEP = 2.0D;

    /** Proportional gain: fraction of the remaining gap covered per tick. */
    private static final double PULL_STRENGTH = 0.35D;
    /** Cap on the corrective pull (blocks/tick) so a fresh capture doesn't slingshot. */
    private static final double MAX_PULL_SPEED = 1.2D;
    /** How much of the crosshair anchor's own velocity transfers into the entity (the swing). */
    private static final double SWING_TRANSFER = 0.85D;
    /** Cap on the swing feed-forward so a 180° snap doesn't teleport-tier the velocity. */
    private static final double SWING_CAP = 2.0D;
    /** Per-tick easing of the hold distance toward the scrolled value (prevents anchor jumps). */
    private static final double DISTANCE_EASE = 0.25D;
    /** Counteracts the gravity applied between our per-tick velocity writes. */
    private static final double GRAVITY_COMPENSATION = 0.08D;
    private static final double LAUNCH_POWER = 3.0D;
    private static final double LAUNCH_UPWARD_BIAS = 0.4D;
    /** Minimum let-go velocity that counts as a deliberate toss (keeps momentum + kinetic damage). */
    private static final double TOSS_MIN_SPEED = 0.6D;
    /** Ticks between impact hits while held, so grinding along a wall isn't a damage hose. */
    private static final int HELD_IMPACT_COOLDOWN = 10;

    // ---- toggle lifecycle ----------------------------------------------------

    public static boolean isActive(ServerPlayer player) {
        return player.getData(PhyAttachments.CONTROLLED_ENTITY.get()) != -1;
    }

    /** Keybind pressed: activate onto whatever the crosshair finds, or release the current hold. */
    public static void toggle(ServerPlayer player) {
        if (isActive(player)) {
            release(player);
        } else {
            tryActivate(player);
        }
    }

    private static void tryActivate(ServerPlayer player) {
        LivingEntity target = findTarget(player);
        if (target == null) {
            sendState(player, false, true); // stays INACTIVE; client plays the failure sound
            return;
        }
        player.setData(PhyAttachments.CONTROLLED_ENTITY.get(), target.getId());
        player.setData(PhyAttachments.HOLD_DISTANCE.get(),
                Mth.clamp(player.distanceTo(target), MIN_DISTANCE, MAX_DISTANCE));
        player.setData(PhyAttachments.HOLD_STATE.get(), new PhyAttachments.HoldState());
        sendState(player, true, false);
    }

    /**
     * Any deactivation except a launch: toggle-off, target death/unload, or a fail-safe (player
     * damaged, asleep). If the entity was mid-swing it keeps its momentum — whip the view sideways
     * and toggle off to hurl the mob with inertia, kinetic damage included. A calm release just
     * drops it, gravity and AI resuming untouched.
     */
    public static void release(ServerPlayer player) {
        LivingEntity target = getControlled(player);
        if (target != null) {
            Vec3 toss = player.getData(PhyAttachments.HOLD_STATE.get()).lastVelocity;
            if (toss.length() >= TOSS_MIN_SPEED) {
                propel(target, toss);
            }
        }
        forget(player);
        sendState(player, false, false);
    }

    /** Left click: release the grip and hurl the entity along the player's look vector. */
    public static void launch(ServerPlayer player) {
        LivingEntity target = getControlled(player);
        forget(player);
        sendState(player, false, false);
        if (target == null) {
            return;
        }
        Vec3 velocity = player.getLookAngle().scale(LAUNCH_POWER).add(0.0D, LAUNCH_UPWARD_BIAS, 0.0D);
        propel(target, velocity);
    }

    /** Every state transition is acked so the client's input hijacking mirrors the server. */
    private static void sendState(ServerPlayer player, boolean active, boolean activationFailed) {
        PacketDistributor.sendToPlayer(player, new TelekinesisStatePayload(active, activationFailed));
    }

    // ---- capture raytrace (runs once, at activation) --------------------------

    /**
     * The single raytrace of the whole feature: blocks first (telekinesis cannot reach through
     * walls), then the closest living entity along the look vector.
     */
    @Nullable
    private static LivingEntity findTarget(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 reach = eye.add(look.scale(MAX_DISTANCE));

        BlockHitResult wall = player.level().clip(new ClipContext(
                eye, reach, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = wall.getType() == HitResult.Type.MISS ? reach : wall.getLocation();

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(MAX_DISTANCE)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, searchBox,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !(e instanceof Player),
                MAX_DISTANCE * MAX_DISTANCE);
        return hit != null && hit.getEntity() instanceof LivingEntity living ? living : null;
    }

    // ---- per-tick hold: pull + swing feed-forward + held impacts ---------------

    /** Runs every server tick while active (driven by the player-tick handler in {@link PhyEvents}). */
    public static void serverTick(ServerPlayer player) {
        LivingEntity target = getControlled(player);
        if (target == null) {
            release(player); // fail-safe: target died or unloaded
            return;
        }

        PhyAttachments.HoldState hold = player.getData(PhyAttachments.HOLD_STATE.get());

        // Ease the distance toward the scrolled value so a scroll notch shifts the anchor smoothly
        // instead of spiking the swing math with a 2-block jump.
        double desired = player.getData(PhyAttachments.HOLD_DISTANCE.get());
        hold.smoothDistance = hold.smoothDistance < 0.0D
                ? desired
                : Mth.lerp(DISTANCE_EASE, hold.smoothDistance, desired);

        // Anchor = Eye + Look * Distance, dropped by half the hitbox so the entity's centre — not
        // its feet — rides the crosshair.
        Vec3 anchor = player.getEyePosition()
                .add(player.getLookAngle().scale(hold.smoothDistance))
                .subtract(0.0D, target.getBbHeight() * 0.5D, 0.0D);

        // Swing feed-forward: the anchor's own velocity this tick. A mouse flick moves the anchor
        // sideways fast; transferring that motion is what makes the entity whip around with real
        // momentum instead of limply chasing a static point.
        Vec3 swing = hold.prevAnchor == null ? Vec3.ZERO : anchor.subtract(hold.prevAnchor);
        if (swing.lengthSqr() > SWING_CAP * SWING_CAP) {
            swing = swing.normalize().scale(SWING_CAP);
        }
        hold.prevAnchor = anchor;

        // Corrective pull: proportional to the gap, capped.
        Vec3 pull = anchor.subtract(target.position()).scale(PULL_STRENGTH);
        if (pull.lengthSqr() > MAX_PULL_SPEED * MAX_PULL_SPEED) {
            pull = pull.normalize().scale(MAX_PULL_SPEED);
        }

        Vec3 velocity = pull
                .add(swing.scale(SWING_TRANSFER))
                .add(0.0D, GRAVITY_COMPENSATION, 0.0D);
        target.setDeltaMovement(velocity);
        target.fallDistance = 0.0F; // no fall damage bill accrues while levitated

        // Suppress AI steering for this tick instead of flipping the persistent NoAI flag.
        if (target instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
        }

        tickHeldImpacts(player, target, hold);
        hold.lastVelocity = velocity;

        if (!target.isAlive()) {
            release(player); // a wall slam this tick finished it off
        }
    }

    /**
     * Kinetic damage while still held: swinging the entity hard into a wall/ceiling/floor or
     * through another living entity hurts, exactly like a thrown impact. Uses last tick's velocity
     * (collision zeroes the current one) and a short cooldown so wall-grinding isn't a damage hose.
     */
    private static void tickHeldImpacts(ServerPlayer player, LivingEntity target, PhyAttachments.HoldState hold) {
        if (hold.impactCooldown > 0) {
            hold.impactCooldown--;
            return;
        }
        double impactSpeed = hold.lastVelocity.length();
        if (impactSpeed < PhyEvents.MIN_IMPACT_SPEED) {
            return;
        }

        if (target.horizontalCollision || target.verticalCollision) {
            PhyEvents.applyImpact(target, impactSpeed, hold.lastVelocity);
            hold.impactCooldown = HELD_IMPACT_COOLDOWN;
            return;
        }

        // Wrecking ball: the held entity ploughs through a bystander. The holder is excluded —
        // orbiting mobs sweeping past the player's own hitbox shouldn't self-bonk.
        LivingEntity struck = PhyEvents.findStruckEntity(target, player);
        if (struck != null) {
            PhyEvents.applyImpact(struck, impactSpeed, hold.lastVelocity);
            struck.setDeltaMovement(hold.lastVelocity.scale(0.6D));
            struck.hurtMarked = true;
            PhyEvents.applyImpact(target, impactSpeed * 0.5D, hold.lastVelocity);
            hold.impactCooldown = HELD_IMPACT_COOLDOWN;
        }
    }

    // ---- scroll (packet-triggered) ---------------------------------------------

    /** Scroll wheel: one notch = {@link #SCROLL_STEP} blocks, clamped to [3, 30]. */
    public static void adjustDistance(ServerPlayer player, double scrollDeltaY) {
        if (!isActive(player)) {
            return;
        }
        double distance = player.getData(PhyAttachments.HOLD_DISTANCE.get())
                + Math.signum(scrollDeltaY) * SCROLL_STEP;
        player.setData(PhyAttachments.HOLD_DISTANCE.get(),
                Mth.clamp(distance, MIN_DISTANCE, MAX_DISTANCE));
    }

    // ---- helpers -----------------------------------------------------------------

    /** Gives the entity its send-off velocity and arms the kinetic flight tracker. */
    private static void propel(LivingEntity target, Vec3 velocity) {
        target.setDeltaMovement(velocity);
        target.hurtMarked = true; // force one velocity packet so the throw starts crisply on clients

        PhyAttachments.KineticState state = new PhyAttachments.KineticState();
        state.lastVelocity = velocity;
        target.setData(PhyAttachments.KINETIC.get(), state);
    }

    /** Forgets the controlled entity. The mob needs no restoration — nothing persistent was set. */
    private static void forget(ServerPlayer player) {
        player.setData(PhyAttachments.CONTROLLED_ENTITY.get(), -1);
        player.removeData(PhyAttachments.HOLD_STATE.get());
    }

    /** Resolves the cached entity ID; null if nothing is held or the target died/unloaded. */
    @Nullable
    private static LivingEntity getControlled(ServerPlayer player) {
        int id = player.getData(PhyAttachments.CONTROLLED_ENTITY.get());
        if (id == -1) {
            return null;
        }
        Entity entity = player.level().getEntity(id);
        return entity instanceof LivingEntity living && living.isAlive() ? living : null;
    }
}
