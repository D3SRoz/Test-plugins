package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.storage.PlayerRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Turns a typed name into a player, online or not. */
public final class TargetResolver {

    private final PlayerRepository players;
    private final Messages messages;
    private final MainThread mainThread;

    public TargetResolver(PlayerRepository players, Messages messages, MainThread mainThread) {
        this.players = players;
        this.messages = messages;
        this.mainThread = mainThread;
    }

    /** Calls {@code onFound} on the main thread, or tells the sender the player is unknown. */
    public void resolve(CommandSender sender, String name, Consumer<PlayerRecord> onFound) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            onFound.accept(new PlayerRecord(online.getUniqueId(), online.getName(),
                    online.hasPermission(Permissions.EXEMPT)));
            return;
        }
        mainThread.whenDone(players.findByName(name), found -> {
            if (found.isPresent()) {
                onFound.accept(found.get());
                return;
            }
            // Players from before the plugin was installed are only in the server's own cache.
            OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
            if (cached != null && cached.getName() != null) {
                onFound.accept(new PlayerRecord(cached.getUniqueId(), cached.getName(), false));
            } else {
                messages.send(sender, "error.player-not-found", Messages.value("player", name));
            }
        }, () -> messages.send(sender, "error.internal"));
    }
}
