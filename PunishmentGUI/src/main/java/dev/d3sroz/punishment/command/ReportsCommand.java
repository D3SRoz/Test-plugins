package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.gui.Menus;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** /reports */
public final class ReportsCommand implements CommandExecutor {

    private final Menus menus;
    private final Messages messages;

    public ReportsCommand(Menus menus, Messages messages) {
        this.menus = menus;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (sender instanceof Player player) {
            menus.openReports(player);
        } else {
            messages.send(sender, "error.players-only");
        }
        return true;
    }
}
