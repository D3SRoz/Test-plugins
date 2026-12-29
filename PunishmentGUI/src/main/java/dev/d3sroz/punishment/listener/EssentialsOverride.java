package dev.d3sroz.punishment.listener;

import dev.d3sroz.punishment.config.Configuration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;

/**
 * Removes the punishment and vanish commands of Essentials under every name they have. Its own
 * disabled-commands setting leaves names such as /eban and /essentials:ban working.
 */
public final class EssentialsOverride implements Listener {

    private static final String ESSENTIALS = "Essentials";
    private static final Set<String> REPLACED = Set.of(
            "ban", "tempban", "banip", "tempbanip", "unban", "unbanip", "mute", "kick", "vanish");

    private final Configuration config;
    private final Logger logger;

    public EssentialsOverride(Configuration config, Logger logger) {
        this.config = config;
        this.logger = logger;
    }

    /** Runs once every plugin has registered its commands. */
    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        if (!config.settings().disableEssentialsPunishments()) {
            return;
        }
        Map<String, Command> commands = Bukkit.getCommandMap().getKnownCommands();
        List<String> names = commands.entrySet().stream()
                .filter(entry -> isEssentialsPunishment(entry.getValue()))
                .map(Map.Entry::getKey)
                .toList();
        names.forEach(commands::remove);
        if (!names.isEmpty()) {
            logger.info("Turned off the Essentials punishment and vanish commands");
        }
    }

    private static boolean isEssentialsPunishment(Command command) {
        return command instanceof PluginCommand owned
                && owned.getPlugin().getName().equals(ESSENTIALS)
                && REPLACED.contains(owned.getName());
    }
}
