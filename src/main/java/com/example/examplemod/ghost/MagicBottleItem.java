package com.example.examplemod.ghost;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * A one-way, multi-capture mob container holding up to {@link #MAX_STORED} mobs.
 *
 * <ul>
 *     <li>Right-click any (non-player) living entity to capture it: its full NBT is appended to the
 *         bottle's list and the mob is despawned. A full bottle refuses with a fail sound + message.</li>
 *     <li>There is intentionally no {@code useOn}/{@code use} behaviour — right-clicking a block or
 *         the air does nothing. Captured mobs are trapped permanently and can never be released.</li>
 * </ul>
 *
 * Occupants live in the {@link ModDataComponents#STORED_MOBS} list component.
 */
public class MagicBottleItem extends Item {
    /** Maximum number of mobs a single bottle can hold. */
    public static final int MAX_STORED = 128;

    public MagicBottleItem(Properties properties) {
        super(properties);
    }

    // ---- stored-list helpers ----------------------------------------------

    /** The captured-mob list, or an empty immutable list when the bottle is empty. */
    public static List<CompoundTag> getStored(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.STORED_MOBS.get(), List.of());
    }

    public static int count(ItemStack stack) {
        return getStored(stack).size();
    }

    public static boolean isFull(ItemStack stack) {
        return count(stack) >= MAX_STORED;
    }

    // ---- capture (the only interaction) -----------------------------------

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        Level level = player.level();
        if (level.isClientSide) {
            // Client returns SUCCESS so the swing animation plays; the server does the real work.
            return InteractionResult.SUCCESS;
        }
        // Players are never bottled (mobs only).
        if (target instanceof Player) {
            return InteractionResult.PASS;
        }
        if (isFull(stack)) {
            player.displayClientMessage(Component.translatable("message.examplemod.bottle_full"), true);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.8F, 1.0F);
            return InteractionResult.PASS;
        }

        // Snapshot the EXACT entity: "id" (type) + all persisted state (health, attributes, ...).
        CompoundTag entityTag = new CompoundTag();
        if (!target.save(entityTag)) {
            return InteractionResult.PASS; // e.g. currently a passenger and not saveable
        }
        List<CompoundTag> updated = new ArrayList<>(getStored(stack));
        updated.add(entityTag);
        stack.set(ModDataComponents.STORED_MOBS.get(), List.copyOf(updated));
        target.discard();

        player.displayClientMessage(Component.translatable(
                "message.examplemod.captured", target.getName(), updated.size(), MAX_STORED), true);
        return InteractionResult.SUCCESS;
    }

    // NOTE: useOn / use are deliberately NOT overridden — a filled bottle does nothing when
    // right-clicked on a block or in the air. There is no release path anywhere in the codebase.

    // ---- presentation -----------------------------------------------------

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        List<CompoundTag> stored = getStored(stack);

        // Line 1: storage status.
        tooltip.add(Component.translatable("tooltip.examplemod.magic_bottle.count", stored.size(), MAX_STORED));
        if (stored.isEmpty()) {
            return;
        }

        // Sub-lines: first 5 names, then "+ Y more mobs..." for the remainder.
        int shown = Math.min(5, stored.size());
        for (int i = 0; i < shown; i++) {
            tooltip.add(Component.literal(" • ")
                    .append(mobName(stored.get(i)))
                    .withStyle(ChatFormatting.GRAY));
        }
        int remaining = stored.size() - shown;
        if (remaining > 0) {
            tooltip.add(Component.translatable("tooltip.examplemod.magic_bottle.more", remaining)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Readable name for a stored mob: its custom name if present, else its entity-type name. */
    private static Component mobName(CompoundTag mob) {
        return EntityType.byString(mob.getString("id"))
                .<Component>map(EntityType::getDescription)
                .orElse(Component.literal(mob.getString("id")));
    }
}
