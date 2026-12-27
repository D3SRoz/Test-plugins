package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.gui.Menus;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** /punisheditor [reload] */
public final class EditorCommand implements TabExecutor {

    private final Menus menus;
    private final Configuration config;

    public EditorCommand(Menus menus, Configuration config) {
        this.menus = menus;
        this.config = config;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            config.reload();
            config.messages().send(sender, "info.reloaded");
            return true;
        }
        if (args.length > 0) {
            return false;
        }
        if (sender instanceof Player player) {
            menus.openEditor(player);
        } else {
            config.messages().send(sender, "error.players-only");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String @NotNull [] args) {
        return args.length == 1 ? List.of("reload") : List.of();
    }
}
