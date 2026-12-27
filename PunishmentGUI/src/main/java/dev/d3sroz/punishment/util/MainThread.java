package dev.d3sroz.punishment.util;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.plugin.Plugin;

/** Hands results of background work back to the server's main thread. */
public final class MainThread {

    private final Plugin plugin;

    public MainThread(Plugin plugin) {
        this.plugin = plugin;
    }

    public void run(Runnable task) {
        if (plugin.isEnabled()) {
            plugin.getServer().getScheduler().runTask(plugin, task);
        }
    }

    /** Runs one of the callbacks on the main thread. Failures are logged first. */
    public <T> void whenDone(CompletableFuture<T> future, Consumer<T> onSuccess, Runnable onFailure) {
        future.whenComplete((value, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Background task failed", error);
                run(onFailure);
            } else {
                run(() -> onSuccess.accept(value));
            }
        });
    }

    /** For writes nobody waits on: a failure still reaches the console. */
    public void logFailure(CompletableFuture<?> future) {
        future.whenComplete((value, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Background task failed", error);
            }
        });
    }
}
