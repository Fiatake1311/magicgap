package com.example.examplemod.phy;

import com.example.examplemod.ExampleMod;

import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Transient (deliberately non-serialized) attachments backing the telekinesis system.
 *
 * <p>Nothing here is written to NBT: if the server stops, a chunk unloads or a player logs out
 * mid-hold, the state simply evaporates and every entity is back to vanilla behaviour. That is the
 * whole cleanup story — there are no persistent flags (NoAI/NoGravity) to restore.</p>
 */
public final class PhyAttachments {
    private PhyAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ExampleMod.MODID);

    /** Network ID of the entity this player is currently levitating. -1 = not controlling. */
    public static final Supplier<AttachmentType<Integer>> CONTROLLED_ENTITY = ATTACHMENT_TYPES.register(
            "phy_controlled_entity",
            () -> AttachmentType.builder(() -> -1).build());

    /** Current hold distance in blocks, adjusted by the scroll wheel. */
    public static final Supplier<AttachmentType<Double>> HOLD_DISTANCE = ATTACHMENT_TYPES.register(
            "phy_hold_distance",
            () -> AttachmentType.builder(() -> 10.0D).build());

    /** Per-hold physics scratchpad on the controlling player (swing tracking, impact cooldown). */
    public static final Supplier<AttachmentType<HoldState>> HOLD_STATE = ATTACHMENT_TYPES.register(
            "phy_hold_state",
            () -> AttachmentType.builder(HoldState::new).build());

    /** Present on an entity flying under kinetic force (launched or swing-tossed). */
    public static final Supplier<AttachmentType<KineticState>> KINETIC = ATTACHMENT_TYPES.register(
            "phy_kinetic",
            () -> AttachmentType.builder(KineticState::new).build());

    /**
     * Mutable per-tick state of an active hold. Lives on the player, reset whenever a new hold
     * starts, discarded on release.
     */
    public static final class HoldState {
        /** Crosshair anchor position last tick; differencing it yields the swing velocity. */
        @Nullable
        public Vec3 prevAnchor = null;
        /** Distance eased toward the scrolled value so scroll steps don't spike the swing math. */
        public double smoothDistance = -1.0D;
        /** Velocity we gave the entity last tick — impact math and the release toss both use it. */
        public Vec3 lastVelocity = Vec3.ZERO;
        /** Ticks until the held entity may take another impact hit (stops wall-grind multi-hits). */
        public int impactCooldown = 0;
    }

    /** Mutable flight tracker for an entity travelling under kinetic force. */
    public static final class KineticState {
        /** Velocity recorded at the end of the previous tick — collision zeroes the current one. */
        public Vec3 lastVelocity = Vec3.ZERO;
        /** Safety expiry so the tracker never outlives the flight. */
        public int ticksLeft = 100;
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
