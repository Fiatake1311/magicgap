package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Per-entity persistent state used by the Ghost system.
 *
 * <p>Attachment Types replace the old capability system. Each value is stored directly on the
 * player entity, serialized to disk (so it survives relog) and, where relevant, copied across death.</p>
 */
public final class ModAttachments {
    private ModAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ExampleMod.MODID);

    /** True when the player belongs to the Ghost class instead of the Human class. */
    public static final Supplier<AttachmentType<Boolean>> GHOST = ATTACHMENT_TYPES.register(
            "ghost",
            () -> AttachmentType.builder(() -> Boolean.FALSE)
                    .serialize(Codec.BOOL)
                    .copyOnDeath()
                    .build());

    /** Remaining ticks of the Immobilized (near-death) state. 0 means not immobilized. */
    public static final Supplier<AttachmentType<Integer>> IMMOBILIZE_TICKS = ATTACHMENT_TYPES.register(
            "immobilize_ticks",
            () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT)
                    .copyOnDeath()
                    .build());

    /**
     * Remaining ticks before a paralysed 1 HP monster dissolves. 0 = not counting (default). Lives
     * on the monster entity and is deliberately <em>not</em> serialized: if the chunk unloads or the
     * server stops mid-countdown the timer simply restarts when the mob is seen paralysed again, so
     * there is nothing to leak.
     */
    public static final Supplier<AttachmentType<Integer>> DESPAWN_TICKS = ATTACHMENT_TYPES.register(
            "despawn_ticks",
            () -> AttachmentType.builder(() -> 0).build());

    /** True while the ghost player is stored inside a Magic Bottle. */
    public static final Supplier<AttachmentType<Boolean>> TRAPPED = ATTACHMENT_TYPES.register(
            "trapped",
            () -> AttachmentType.builder(() -> Boolean.FALSE)
                    .serialize(Codec.BOOL)
                    .build());

    /**
     * Anchor position the player is frozen to while immobilized or trapped. Doubles as the
     * bottle position they re-appear at when ejected.
     */
    public static final Supplier<AttachmentType<BlockPos>> ANCHOR_POS = ATTACHMENT_TYPES.register(
            "anchor_pos",
            () -> AttachmentType.builder(() -> BlockPos.ZERO)
                    .serialize(BlockPos.CODEC)
                    .build());

    public static void register(net.neoforged.bus.api.IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
