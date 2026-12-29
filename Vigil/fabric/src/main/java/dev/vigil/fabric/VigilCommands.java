package dev.vigil.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.vigil.core.Engine;
import dev.vigil.core.check.CheckType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

import java.io.IOException;
import java.util.UUID;

/** /vigil and /logs. */
final class VigilCommands {
    private final VigilMod mod;
    private final Engine engine;

    VigilCommands(VigilMod mod, Engine engine) {
        this.mod = mod;
        this.engine = engine;
    }

    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("logs").requires(VigilCommands::isStaff).then(logs()));
        dispatcher.register(Commands.literal("vigil").requires(VigilCommands::isStaff)
                .then(Commands.literal("alerts").executes(c -> {
                    UUID uuid = c.getSource().getPlayerOrException().getUUID();
                    return reply(c.getSource(), "Alerts " + (mod.toggleAlerts(uuid) ? "off" : "on"));
                }))
                .then(Commands.literal("info").then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> {
                            String name = StringArgumentType.getString(c, "player");
                            ServerPlayer target = c.getSource().getServer().getPlayerList().getPlayerByName(name);
                            return reply(c.getSource(), target == null ? "No such player online"
                                    : name + ": " + engine.describe(target.getUUID()));
                        })))
                .then(Commands.literal("logs").then(logs()))
                .then(Commands.literal("checks").executes(c -> {
                    for (CheckType type : CheckType.values()) {
                        reply(c.getSource(), (engine.settings().enabled(type) ? "[on] " : "[off] ")
                                + type.id + " - " + type.description);
                    }
                    return 1;
                }))
                .then(Commands.literal("reload").executes(c -> {
                    try {
                        engine.settings(mod.loadSettings());
                        return reply(c.getSource(), "Reloaded");
                    } catch (IOException e) {
                        return reply(c.getSource(), "Reload failed: " + e.getMessage());
                    }
                })));
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> logs() {
        return Commands.argument("player", StringArgumentType.word())
                .suggests((c, builder) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), builder))
                .executes(c -> {
                    String name = StringArgumentType.getString(c, "player");
                    if (c.getSource().getEntity() instanceof ServerPlayer viewer && LogScreen.open(viewer, engine, name)) {
                        return 1;
                    }
                    for (String line : engine.logs(name)) {
                        // The console would print the color codes.
                        reply(c.getSource(), c.getSource().isPlayer() ? line : line.replaceAll("\u00a7.", ""));
                    }
                    return 1;
                });
    }

    static boolean isStaff(CommandSourceStack source) {
        return source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR);
    }

    private static int reply(CommandSourceStack to, String message) {
        to.sendSuccess(() -> Component.literal("Vigil > " + message), false);
        return 1;
    }
}
