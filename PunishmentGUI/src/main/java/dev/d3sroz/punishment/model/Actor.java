package dev.d3sroz.punishment.model;

import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Whoever performs a staff action. {@code uuid} is null for the console. */
public record Actor(@Nullable UUID uuid, String name) {

    public static Actor of(CommandSender sender) {
        return sender instanceof Player player
                ? new Actor(player.getUniqueId(), player.getName())
                : new Actor(null, "Console");
    }
}
