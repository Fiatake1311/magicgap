package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Registers {@code /ghost join} and {@code /ghost leave}, letting an operator flip a player between
 * the Human and Ghost classes for testing.
 */
@EventBusSubscriber(modid = ExampleMod.MODID)
public final class GhostCommand {
    private GhostCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ghost")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("join").executes(ctx -> setClass(ctx.getSource(), true)))
                .then(Commands.literal("leave").executes(ctx -> setClass(ctx.getSource(), false))));
    }

    private static int setClass(CommandSourceStack source, boolean ghost) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();

        if (GhostClass.isGhost(player) == ghost) {
            source.sendFailure(Component.translatable(ghost
                    ? "commands.examplemod.ghost.already_ghost"
                    : "commands.examplemod.ghost.already_human"));
            return 0;
        }

        // Demoting to Human must not leave the player stuck in a ghost-only state.
        if (!ghost) {
            if (GhostClass.isTrapped(player)) {
                GhostTrapHandler.eject(player);
            }
            if (GhostClass.isImmobilized(player)) {
                GhostClass.endImmobilized(player);
            }
        }

        GhostClass.setGhost(player, ghost);
        source.sendSuccess(() -> Component.translatable(ghost
                ? "commands.examplemod.ghost.join"
                : "commands.examplemod.ghost.leave"), true);
        return 1;
    }
}
