package com.example.examplemod.holy;

import com.example.examplemod.ghost.ModDataComponents;
import com.example.examplemod.holy.network.HolyNetworking;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Holy Thread. Right-click 4 distinct block corners in order to mark out a convex quadrilateral;
 * the 4th valid click consumes one thread and activates a containment {@link HolyZone}.
 *
 * <p>The in-progress corners live in the {@link ModDataComponents#HOLY_CORNERS} component on the
 * stack, so a marking session is per-stack and resets cleanly on completion or a bad shape.</p>
 */
public class HolyThreadItem extends Item {
    public static final int CORNERS = 4;

    public HolyThreadItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide) {
            return InteractionResult.SUCCESS; // swing on the client; the server does the work
        }

        ItemStack stack = context.getItemInHand();
        BlockPos clicked = context.getClickedPos();
        List<BlockPos> marks = new ArrayList<>(stack.getOrDefault(ModDataComponents.HOLY_CORNERS.get(), List.of()));

        if (marks.contains(clicked)) {
            player.displayClientMessage(Component.translatable("message.examplemod.holy.duplicate"), true);
            return InteractionResult.CONSUME;
        }

        marks.add(clicked);
        if (marks.size() < CORNERS) {
            stack.set(ModDataComponents.HOLY_CORNERS.get(), List.copyOf(marks));
            player.displayClientMessage(Component.translatable(
                    "message.examplemod.holy.corner", marks.size(), CORNERS), true);
            return InteractionResult.CONSUME;
        }

        // 4th corner placed — validate the quadrilateral.
        if (!HolyZone.isConvexQuad(marks)) {
            stack.remove(ModDataComponents.HOLY_CORNERS.get()); // reset the session
            player.displayClientMessage(Component.translatable("message.examplemod.holy.invalid"), true);
            context.getLevel().playSound(null, clicked, SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.8F, 1.0F);
            return InteractionResult.CONSUME;
        }

        // Valid: activate the zone, consume one thread, clear the session.
        ServerLevel level = (ServerLevel) context.getLevel();
        HolyZonesData data = HolyZonesData.get(level);
        data.add(new HolyZone(UUID.randomUUID(), player.getUUID(), List.copyOf(marks)));
        HolyNetworking.syncToLevel(level);

        stack.remove(ModDataComponents.HOLY_CORNERS.get());
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.getAbilities().instabuild) {
            stack.shrink(1);
        }
        player.displayClientMessage(Component.translatable("message.examplemod.holy.active")
                .withStyle(ChatFormatting.AQUA), true);
        level.playSound(null, clicked, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6F, 1.4F);
        return InteractionResult.CONSUME;
    }
}
