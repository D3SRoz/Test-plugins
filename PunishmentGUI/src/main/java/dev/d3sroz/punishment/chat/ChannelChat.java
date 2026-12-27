package dev.d3sroz.punishment.chat;

import dev.d3sroz.punishment.config.Messages;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Delivers staff and admin chat, and remembers who has switched their normal chat to a channel. */
public final class ChannelChat implements Listener {

    private final Messages messages;
    private final Map<UUID, ChatChannel> switched = new ConcurrentHashMap<>();

    public ChannelChat(Messages messages) {
        this.messages = messages;
    }

    public void send(CommandSender sender, ChatChannel channel, String text) {
        Component line = messages.get(channel.formatKey(),
                Messages.value("player", sender.getName()), Messages.value("message", text));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(channel.permission())) {
                player.sendMessage(line);
            }
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }

    /** Switches the player's normal chat to the channel, or back if it is already there. */
    public void toggle(Player player, ChatChannel channel) {
        if (switched.remove(player.getUniqueId(), channel)) {
            messages.send(player, "chat.off");
        } else {
            switched.put(player.getUniqueId(), channel);
            messages.send(player, "chat.on",
                    Messages.value("channel", channel.name().toLowerCase(Locale.ROOT)));
        }
    }

    // Runs before other chat plugins, so private messages never reach public chat.
    // ignoreCancelled: answers to menu prompts are already taken.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        ChatChannel channel = switched.get(player.getUniqueId());
        if (channel == null) {
            return;
        }
        // Even if they lost the permission: they believe this message is private.
        event.setCancelled(true);
        event.viewers().clear();
        if (player.hasPermission(channel.permission())) {
            send(player, channel, PlainTextComponentSerializer.plainText().serialize(event.originalMessage()));
        } else {
            switched.remove(player.getUniqueId());
            messages.send(player, "chat.lost");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        switched.remove(event.getPlayer().getUniqueId());
    }
}
