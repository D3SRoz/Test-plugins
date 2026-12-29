package dev.vigil.bukkit;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Staff watching a player as a spectator, and where to put them back afterwards. */
final class Spectating implements Listener {
    private static final class Origin {
        final Location at;
        final GameMode mode;

        Origin(Player player) {
            at = player.getLocation();
            mode = player.getGameMode();
        }
    }

    private final Tasks tasks;
    private final Map<UUID, Origin> origins = new ConcurrentHashMap<>();

    Spectating(Tasks tasks) {
        this.tasks = tasks;
    }

    /** Going from one player straight to the next keeps the first origin. */
    void start(Player staff, Player target, Runnable done) {
        Origin here = new Origin(staff);
        tasks.teleport(staff, target.getLocation(), () -> {
            if (!isWatching(staff)) {
                origins.put(staff.getUniqueId(), here);
            }
            staff.setGameMode(GameMode.SPECTATOR);
            done.run();
        });
    }

    /** Whether the player is still the spectator {@link #start} made them; they may have changed mode since. */
    boolean isWatching(Player staff) {
        return origins.containsKey(staff.getUniqueId()) && staff.getGameMode() == GameMode.SPECTATOR;
    }

    void stop(Player staff, Runnable done) {
        Origin origin = origins.get(staff.getUniqueId());
        tasks.teleport(staff, origin.at, () -> {
            origins.remove(staff.getUniqueId());
            staff.setGameMode(origin.mode);
            done.run();
        });
    }

    /** Not on Folia, which only disables plugins when it stops. */
    void stopAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isWatching(player)) {
                stop(player, () -> { });
            }
        }
    }

    /** Nobody should come back as a spectator in some other place. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!isWatching(player)) {
            origins.remove(player.getUniqueId());
        } else if (!tasks.isFolia()) {
            stop(player, () -> { });
        }
    }

    /** Folia cannot teleport a player who is leaving, so there it happens when they return. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (isWatching(event.getPlayer())) {
            stop(event.getPlayer(), () -> { });
        }
    }
}
