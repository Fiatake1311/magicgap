package com.example.examplemod.phy;

import com.example.examplemod.ExampleMod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Kinetic-force physics: impact damage, sound and particles for entities travelling at speed —
 * whether launched by left-click, hurled by a swing-release, or still held and swung into things.
 *
 * <p>Cost discipline: the tick handler's first check is {@code hasData} — a plain map lookup that
 * is false for every entity except the handful currently in flight, so it is effectively free for
 * the rest of the world.</p>
 */
@EventBusSubscriber(modid = ExampleMod.MODID)
public final class PhyEvents {
    private PhyEvents() {}

    /** Below this speed (blocks/tick) a bump is a graze, not an impact. */
    public static final double MIN_IMPACT_SPEED = 1.0D;
    /** Damage = impact speed × this (Elytra-crash style, linear in velocity). */
    public static final double KINETIC_MULTIPLIER = 6.0D;

    // ---- active holds (drives the physics + fail-safes) --------------------

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !TelekinesisHandler.isActive(player)) {
            return;
        }
        // Fail-safes: sleeping or dying force-releases; target death/unload is caught inside serverTick.
        if (player.isSleeping() || !player.isAlive()) {
            TelekinesisHandler.release(player);
            return;
        }
        TelekinesisHandler.serverTick(player);
    }

    /** Fail-safe: taking a real hit breaks concentration and drops the hold. */
    @SubscribeEvent
    public static void onPlayerDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getNewDamage() > 0.0F
                && TelekinesisHandler.isActive(player)) {
            TelekinesisHandler.release(player);
        }
    }

    // ---- flying entities (launched or swing-tossed) ------------------------

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide()
                || !entity.hasData(PhyAttachments.KINETIC)
                || !(entity instanceof LivingEntity living)) {
            return;
        }

        PhyAttachments.KineticState state = living.getData(PhyAttachments.KINETIC);
        double speed = state.lastVelocity.length();

        // Mid-air collision with another living entity: wrecking-ball hit on the bystander,
        // half-force recoil on the projectile-mob, flight over.
        if (speed >= MIN_IMPACT_SPEED) {
            LivingEntity struck = findStruckEntity(living, null);
            if (struck != null) {
                applyImpact(struck, speed, state.lastVelocity);
                struck.setDeltaMovement(state.lastVelocity.scale(0.6D));
                struck.hurtMarked = true;
                applyImpact(living, speed * 0.5D, state.lastVelocity);
                living.removeData(PhyAttachments.KINETIC.get());
                return;
            }
        }

        // Wall / ceiling slam. Floor landings are excluded here: sliding along the ground keeps
        // verticalCollision true and would false-positive, and vanilla fall damage already covers
        // hard downward landings (fallDistance accrues normally after launch).
        boolean slammed = living.horizontalCollision
                || (living.verticalCollision && state.lastVelocity.y > 0.1D);

        if (slammed) {
            if (speed >= MIN_IMPACT_SPEED) {
                applyImpact(living, speed, state.lastVelocity);
            }
            living.removeData(PhyAttachments.KINETIC.get());
        } else if (--state.ticksLeft <= 0 || living.onGround()) {
            living.removeData(PhyAttachments.KINETIC.get()); // flight over, no slam
        } else {
            // Record this tick's velocity: on the collision tick the engine has already zeroed the
            // colliding axis, so damage must be based on the speed just before impact.
            state.lastVelocity = living.getDeltaMovement();
        }
    }

    // ---- shared impact machinery -------------------------------------------

    /**
     * The kinetic impact itself: {@code Damage = speed × KINETIC_MULTIPLIER}, a heavy crunch sound,
     * and a crit burst at the point of impact (count scales with speed).
     */
    public static void applyImpact(LivingEntity victim, double speed, Vec3 travelDirection) {
        victim.hurt(victim.damageSources().flyIntoWall(), (float) (speed * KINETIC_MULTIPLIER));

        if (victim.level() instanceof ServerLevel level) {
            level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.GENERIC_BIG_FALL, SoundSource.NEUTRAL,
                    1.0F, 0.8F + level.random.nextFloat() * 0.3F);

            // Burst on the leading face of the entity — where it actually hit.
            Vec3 impactPoint = victim.position()
                    .add(0.0D, victim.getBbHeight() * 0.5D, 0.0D)
                    .add(travelDirection.lengthSqr() > 1.0E-4D
                            ? travelDirection.normalize().scale(victim.getBbWidth() * 0.6D)
                            : Vec3.ZERO);
            int count = Mth.clamp((int) (speed * 10.0D), 8, 40);
            level.sendParticles(ParticleTypes.CRIT,
                    impactPoint.x, impactPoint.y, impactPoint.z,
                    count, 0.25D, 0.25D, 0.25D, 0.3D);
        }
    }

    /** A living entity overlapping the mover's (slightly inflated) hitbox, or null. */
    @Nullable
    public static LivingEntity findStruckEntity(LivingEntity mover, @Nullable Entity exclude) {
        List<Entity> hits = mover.level().getEntities(mover,
                mover.getBoundingBox().inflate(0.25D),
                e -> e != exclude && e instanceof LivingEntity l && l.isAlive() && !e.isSpectator());
        return hits.isEmpty() ? null : (LivingEntity) hits.get(0);
    }
}
