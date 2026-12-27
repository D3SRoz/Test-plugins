package dev.d3sroz.punishment.service;

import dev.d3sroz.punishment.config.Messages;
import net.kyori.adventure.text.Component;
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
        notify(permission, messages.get("prefix").append(messages.get(key, values)));
    }

    public void notify(String permission, Component message) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(permission)) {
                player.sendMessage(message);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }
}
