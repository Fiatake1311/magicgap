package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

/**
 * Data Components attached to the Magic Bottle {@link net.minecraft.world.item.ItemStack}.
 *
 * <p>The bottle is a one-way container holding up to {@link MagicBottleItem#MAX_STORED} captured
 * mobs, each entry a full entity NBT snapshot. A {@code List<CompoundTag>} component gives us free
 * equality, hashing, network sync and disk serialization of the whole collection. There is
 * deliberately no code path that reads an entry back into a live entity — capture is permanent.</p>
 */
public final class ModDataComponents {
    private ModDataComponents() {}

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(ExampleMod.MODID);

    /** Ordered list of captured-mob NBT snapshots. Absent/empty = the bottle is empty. */
    public static final Supplier<DataComponentType<List<CompoundTag>>> STORED_MOBS =
            DATA_COMPONENTS.registerComponentType(
                    "stored_mobs",
                    builder -> builder
                            .persistent(CompoundTag.CODEC.listOf())
                            .networkSynchronized(ByteBufCodecs.TRUSTED_COMPOUND_TAG.apply(ByteBufCodecs.list())));

    /** Holy Thread work-in-progress: the corner {@link BlockPos}es marked so far (0–4). */
    public static final Supplier<DataComponentType<List<BlockPos>>> HOLY_CORNERS =
            DATA_COMPONENTS.registerComponentType(
                    "holy_corners",
                    builder -> builder
                            .persistent(BlockPos.CODEC.listOf())
                            .networkSynchronized(BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list())));

    public static void register(IEventBus modEventBus) {
        DATA_COMPONENTS.register(modEventBus);
    }
}
