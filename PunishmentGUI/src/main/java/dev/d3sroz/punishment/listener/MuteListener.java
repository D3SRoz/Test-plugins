package dev.d3sroz.punishment.listener;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.service.PunishmentService;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Locale;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/** Stops muted players from chatting or using messaging commands. */
public final class MuteListener implements Listener {

    private final PunishmentService service;
    private final Configuration config;

    public MuteListener(PunishmentService service, Configuration config) {
        this.service = service;
        this.config = config;
    }

    // ignoreCancelled: an answer to a chat prompt is already cancelled and is not public chat.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        blockIfMuted(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String label = event.getMessage().substring(1).stripLeading().split("\\s", 2)[0].toLowerCase(Locale.ROOT);
        String command = label.substring(label.indexOf(':') + 1); // "minecraft:msg" -> "msg"
        if (config.settings().mutedCommands().contains(command)) {
            blockIfMuted(event.getPlayer(), event);
        }
    }

    private void blockIfMuted(Player player, Cancellable event) {
        service.activeMute(player.getUniqueId()).ifPresent(mute -> {
            event.setCancelled(true);
            service.sendMuteReminder(player, mute);
        });
    }
}
