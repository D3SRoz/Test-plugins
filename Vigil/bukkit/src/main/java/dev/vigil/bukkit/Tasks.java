package dev.vigil.bukkit;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Runs work on the thread that owns it. Folia gives every region its own thread and rejects the classic
 * scheduler, so its schedulers are reached by reflection to keep one jar working back to 1.8.
 */
final class Tasks {
    private final Plugin plugin;
    private final boolean folia;
    private Method playerScheduler, playerRun, playerRepeat, globalScheduler, globalExecute, teleportAsync;

    Tasks(Plugin plugin) {
        this.plugin = plugin;
        this.folia = exists("io.papermc.paper.threadedregions.RegionizedServer");
        if (folia) {
            try {
                playerScheduler = Player.class.getMethod("getScheduler");
                Class<?> entityScheduler = Class.forName("io.papermc.paper.threadedregions.scheduler.EntityScheduler");
                playerRun = entityScheduler.getMethod("run", Plugin.class, Consumer.class, Runnable.class);
                playerRepeat = entityScheduler.getMethod("runAtFixedRate", Plugin.class, Consumer.class, Runnable.class,
                        long.class, long.class);
                globalScheduler = Bukkit.class.getMethod("getGlobalRegionScheduler");
                globalExecute = Class.forName("io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler")
                        .getMethod("execute", Plugin.class, Runnable.class);
                teleportAsync = Player.class.getMethod("teleportAsync", Location.class);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unsupported Folia version", e);
            }
        }
    }

    boolean isFolia() {
        return folia;
    }

    /** Server-wide work: console commands and broadcasts. */
    void global(Runnable task) {
        if (!plugin.isEnabled()) {
            return;
        }
        if (folia) {
            call(globalExecute, call(globalScheduler, null), plugin, task);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    void forPlayer(Player player, Runnable task) {
        if (!plugin.isEnabled()) {
            return;
        }
        if (folia) {
            Consumer<Object> body = ignored -> task.run();
            call(playerRun, call(playerScheduler, player), plugin, body, null);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    /** Every tick for as long as the player is online. Folia only; elsewhere one task loops over everyone. */
    void everyTickFolia(Player player, Runnable task) {
        Consumer<Object> body = ignored -> task.run();
        call(playerRepeat, call(playerScheduler, player), plugin, body, null, 1L, 1L);
    }

    void teleport(Player player, Location to) {
        teleport(player, to, () -> { });
    }

    /** Runs {@code after} on the player's thread once they are there, unless another plugin forbids the teleport. */
    void teleport(Player player, Location to, Runnable after) {
        if (folia) {
            ((CompletableFuture<?>) call(teleportAsync, player, to)).thenAccept(arrived -> {
                if (Boolean.TRUE.equals(arrived)) {
                    forPlayer(player, after);
                }
            });
        } else if (player.teleport(to)) {
            after.run();
        }
    }

    private static Object call(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    private static boolean exists(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
