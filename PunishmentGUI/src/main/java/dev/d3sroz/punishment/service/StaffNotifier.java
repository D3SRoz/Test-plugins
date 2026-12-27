package dev.d3sroz.punishment.service;

import dev.d3sroz.punishment.config.Messages;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Sends messages to online staff and the console. */
public final class StaffNotifier {

    private final Messages messages;

    public StaffNotifier(Messages messages) {
        this.messages = messages;
    }

    public void notify(String permission, String key, TagResolver... values) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(permission)) {
                messages.send(player, key, values);
            }
        }
        messages.send(Bukkit.getConsoleSender(), key, values);
    }
}
