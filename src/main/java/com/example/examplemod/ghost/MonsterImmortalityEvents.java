package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Global rule: every hostile mob ({@link Enemy}, which every {@code Monster} implements) is immortal
 * and, once beaten down, frozen at exactly 1 HP.
 *
 * <ul>
 *     <li><b>Health lock</b> — a blow that would drop a monster below 1 HP is cancelled and its
 *         health forced to exactly {@code 1.0F}. Monsters take normal damage down to that floor but
 *         can never die, from any source (players/creative, fire, lava, drowning, fall, void, status
 *         effects, {@code /kill}).</li>
 *     <li><b>Paralysis &amp; pacification</b> — at 1 HP a monster is pinned in place (navigation
 *         cleared, velocity zeroed, movement-speed attribute pinned to 0) and pacified (target
 *         cleared each tick, and any blow it lands is cancelled outright — no damage, no knockback).</li>
 * </ul>
 *
 * <p>Everything is derived live from health and type — no stored flag — so a monster healed back
 * above 1 HP instantly un-paralyses with nothing to reset or leak. Capture ({@code discard()}) is
 * unaffected: despawning isn't damage.</p>
 *
 * <p>Note: the 1 HP floor is enforced as "below 1 HP" rather than the literal "0 or below" so that
 * a monster always settles at <em>exactly</em> 1.0 HP — otherwise a hit could leave it at a
 * fractional value in (0, 1), escaping the paralysis check.</p>
 */
@EventBusSubscriber(modid = ExampleMod.MODID)
public final class MonsterImmortalityEvents {
    private MonsterImmortalityEvents() {}

    /** The health at/below which a monster is considered downed and is paralysed. */
    private static final float LOCK_HEALTH = 1.0F;

    /** How long (30 seconds) a paralysed monster survives before dissolving if not captured. */
    private static final int DESPAWN_DURATION_TICKS = 600;

    /** Transient movement-speed modifier that pins a downed monster to 0 speed. */
    private static final ResourceLocation PARALYSIS_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "monster_paralysis");
    private static final AttributeModifier PARALYSIS_MODIFIER = new AttributeModifier(
            PARALYSIS_MODIFIER_ID, -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    // ---- 1. immortal health-lock -------------------------------------------

    /** The modern 1.21.1 replacement for {@code LivingHurtEvent}. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Enemy && entity.getHealth() - event.getAmount() < LOCK_HEALTH) {
            event.setCanceled(true);       // cancel the fatal damage
            entity.setHealth(LOCK_HEALTH); // strictly force exactly 1.0 HP
        }
    }

    /** Post-mitigation safety net, so nothing lethal slips through armor/effect math. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Enemy && entity.getHealth() - event.getNewDamage() < LOCK_HEALTH) {
            event.setNewDamage(0.0F);
            entity.setHealth(LOCK_HEALTH);
        }
    }

    // ---- 2b. pacified: a downed monster's own attacks do nothing -----------

    @SubscribeEvent
    public static void onDownedMonsterAttacks(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Enemy && ((LivingEntity) attacker).getHealth() <= LOCK_HEALTH) {
            event.setCanceled(true); // no damage, no knockback
        }
    }

    // ---- 2a. paralysis upkeep at 1 HP --------------------------------------

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof Enemy)
                || !(event.getEntity() instanceof LivingEntity monster)) {
            return;
        }

        if (monster.getHealth() <= LOCK_HEALTH) {
            // Tick the dissolve countdown (starting it on the first paralysed tick).
            int remaining = monster.getData(ModAttachments.DESPAWN_TICKS.get());
            if (remaining <= 0) {
                remaining = DESPAWN_DURATION_TICKS;
            }
            remaining--;
            if (remaining <= 0) {
                dissolve(monster); // timer expired uncaptured
                return;
            }
            monster.setData(ModAttachments.DESPAWN_TICKS.get(), remaining);

            // Destabilisation ramp: 0 at spawn of the state, →1 as it nears vanishing.
            float instability = 1.0F - (float) remaining / DESPAWN_DURATION_TICKS;
            applyParalysis(monster, instability);
        } else {
            // Healed back above 1 HP: drop paralysis and reset the timer.
            if (hasParalysis(monster)) {
                removeParalysis(monster);
            }
            if (monster.hasData(ModAttachments.DESPAWN_TICKS.get())) {
                monster.removeData(ModAttachments.DESPAWN_TICKS.get());
            }
        }
    }

    private static void applyParalysis(LivingEntity monster, float instability) {
        AttributeInstance speed = monster.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(PARALYSIS_MODIFIER_ID)) {
            speed.addTransientModifier(PARALYSIS_MODIFIER);
        }
        if (monster instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
        }
        monster.setDeltaMovement(Vec3.ZERO);

        applyReadyVisuals(monster, instability);
    }

    /**
     * Timer expired: dissolve the monster cleanly. {@code discard()} removes it without invoking
     * death, so it drops no items and no XP — it evaporated rather than being killed.
     */
    private static void dissolve(LivingEntity monster) {
        if (monster.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.POOF,
                    monster.getX(), monster.getY() + monster.getBbHeight() * 0.5D, monster.getZ(),
                    40, 0.3D, 0.5D, 0.3D, 0.02D);
            level.playSound(null, monster.getX(), monster.getY(), monster.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        monster.removeData(ModAttachments.DESPAWN_TICKS.get());
        monster.discard();
    }

    // ---- "ready to capture" visuals ----------------------------------------

    /**
     * The striking, glanceable indicator that this monster is downed and bottle-ready. Everything
     * here is server-authoritative but renders on clients through vanilla replication:
     * <ul>
     *     <li>a continuous {@code GLOWING} outline — stands out even in a pitch-black cave and
     *         through walls (the spec's accepted alternative to the red damage tint, chosen because
     *         forcing that tint means re-broadcasting the hurt event, which replays the hurt sound);</li>
     *     <li>a rotating vortex of trial-spawner runes, witch sparkles and smoke around the hitbox;</li>
     *     <li>a defeated, slumped head pitch.</li>
     * </ul>
     */
    private static void applyReadyVisuals(LivingEntity monster, float instability) {
        // Glowing outline — refreshed only as it nears expiry to avoid effect-packet spam.
        MobEffectInstance glow = monster.getEffect(MobEffects.GLOWING);
        if (glow == null || glow.getDuration() < 20) {
            monster.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, false));
        }

        // Slumped, defeated head (set previous pitch too so it doesn't visibly lerp).
        monster.setXRot(45.0F);
        monster.xRotO = 45.0F;

        if (monster.level() instanceof ServerLevel level) {
            spawnCaptureVortex(level, monster, instability);
        }
    }

    /**
     * A rotating "capture-ready vortex" around the monster's bounding box. As {@code instability}
     * climbs from 0 → 1 over the despawn timer, the swirl thickens (more runes, more smoke) so the
     * monster visibly destabilises just before it vanishes.
     */
    private static void spawnCaptureVortex(ServerLevel level, LivingEntity monster, float instability) {
        double cx = monster.getX();
        double cz = monster.getZ();
        double baseY = monster.getY();
        double height = monster.getBbHeight();
        double radius = monster.getBbWidth() * 0.9D + 0.2D;
        double spin = monster.tickCount * 0.3D; // rotation speed
        double rise = (monster.tickCount % 20) / 20.0D; // 0..1 vertical sweep

        // Denser arms as it destabilises: 2 at the start, up to 5 near the end.
        int arms = 2 + Math.round(instability * 3.0F);
        for (int i = 0; i < arms; i++) {
            double offset = (Math.PI * 2.0D / arms) * i;

            // Orange/red runes spiralling upward.
            double aUp = spin + offset;
            level.sendParticles(ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER,
                    cx + Math.cos(aUp) * radius, baseY + height * ((i + rise) / arms), cz + Math.sin(aUp) * radius,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);

            // Purple witch sparkles counter-rotating around the middle.
            double aDown = -spin + offset + 0.6D;
            level.sendParticles(ParticleTypes.WITCH,
                    cx + Math.cos(aDown) * radius, baseY + height * 0.5D + Math.sin(spin + i) * 0.3D, cz + Math.sin(aDown) * radius,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }

        // Heavy smoke rising through the core, thickening toward the dissolve.
        int smoke = 2 + Math.round(instability * 10.0F);
        level.sendParticles(ParticleTypes.SMOKE, cx, baseY + height * 0.5D, cz,
                smoke, 0.2D, 0.35D, 0.2D, 0.01D);
    }

    private static void removeParalysis(LivingEntity monster) {
        AttributeInstance speed = monster.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(PARALYSIS_MODIFIER_ID);
        }
        monster.removeEffect(MobEffects.GLOWING); // healed above 1 HP: drop the ready-outline
    }

    private static boolean hasParalysis(LivingEntity monster) {
        AttributeInstance speed = monster.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(PARALYSIS_MODIFIER_ID);
    }
}
