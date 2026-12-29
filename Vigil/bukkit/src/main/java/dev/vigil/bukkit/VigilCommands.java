package dev.vigil.bukkit;

import dev.vigil.core.Engine;
import dev.vigil.core.check.CheckType;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** /vigil and /logs. */
final class VigilCommands {
    private final VigilPlugin plugin;
    private final Engine engine;
    private final LogMenus menus;

    VigilCommands(VigilPlugin plugin, Engine engine, LogMenus menus) {
        this.plugin = plugin;
        this.engine = engine;
        this.menus = menus;
    }

    boolean run(CommandSender sender, Command command, String[] args) {
        if (command.getName().equals("logs")) {
            if (args.length == 0) {
                reply(sender, "/logs <player>");
            } else {
                logs(sender, args[0]);
            }
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase();
        if (action.equals("alerts") && sender instanceof Player) {
            UUID uuid = ((Player) sender).getUniqueId();
            reply(sender, "Alerts " + (plugin.toggleAlerts(uuid) ? "off" : "on"));
        } else if (action.equals("info") && args.length > 1) {
            Player target = Bukkit.getPlayer(args[1]);
            reply(sender, target == null ? "No such player online"
                    : target.getName() + ": " + engine.describe(target.getUniqueId()));
        } else if (action.equals("logs") && args.length > 1) {
            logs(sender, args[1]);
        } else if (action.equals("checks")) {
            for (CheckType type : CheckType.values()) {
                reply(sender, (engine.settings().enabled(type) ? ChatColor.GREEN : ChatColor.RED) + type.id
                        + ChatColor.GRAY + " - " + type.description);
            }
        } else if (action.equals("reload")) {
            try {
                engine.settings(plugin.loadSettings());
                reply(sender, "Reloaded");
            } catch (IOException e) {
                reply(sender, "Reload failed: " + e.getMessage());
            }
        } else {
            reply(sender, "/vigil alerts | info <player> | logs <player> | checks | reload");
        }
        return true;
    }

    /** Null offers the names of online players. */
    List<String> complete(Command command, String[] args) {
        if (args.length != 1 || command.getName().equals("logs")) {
            return null;
        }
        List<String> out = new ArrayList<>();
        for (String option : new String[]{"alerts", "info", "logs", "checks", "reload"}) {
            if (option.startsWith(args[0].toLowerCase())) {
                out.add(option);
            }
        }
        return out;
    }

    private void logs(CommandSender to, String player) {
        if (to instanceof Player && menus.open((Player) to, player)) {
            return;
        }
        for (String line : engine.logs(player)) {
            reply(to, line);
        }
    }

    private static void reply(CommandSender to, String message) {
        to.sendMessage(ChatColor.RED + "Vigil " + ChatColor.DARK_GRAY + "> " + ChatColor.WHITE + message);
    }
}
