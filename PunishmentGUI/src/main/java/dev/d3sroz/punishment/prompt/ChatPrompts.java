package dev.d3sroz.punishment.prompt;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.util.MainThread;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

/** Asks a player for text and takes their next chat message as the answer. */
public final class ChatPrompts implements Listener {

    private static final long TIMEOUT_TICKS = 2 * 60 * 20;

    private record Prompt(Consumer<String> onAnswer, Runnable onCancel) {
    }

    private final Plugin plugin;
    private final Messages messages;
    private final MainThread mainThread;
    private final Map<UUID, Prompt> pending = new ConcurrentHashMap<>();

    public ChatPrompts(Plugin plugin, Messages messages, MainThread mainThread) {
        this.plugin = plugin;
        this.messages = messages;
        this.mainThread = mainThread;
    }

    /** Closes the menu and waits for an answer. Both callbacks run on the main thread. */
    public void ask(Player player, String messageKey, Consumer<String> onAnswer, Runnable onCancel) {
        Prompt prompt = new Prompt(onAnswer, onCancel);
        UUID uuid = player.getUniqueId();
        pending.put(uuid, prompt);
        player.closeInventory();
        messages.send(player, messageKey);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            // Only matches this exact prompt, never a newer one.
            if (pending.remove(uuid, prompt)) {
                messages.send(player, "prompt.timeout");
            }
        }, TIMEOUT_TICKS);
    }

    // Runs before other chat plugins so answers are not broadcast.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Prompt prompt = pending.remove(player.getUniqueId());
        if (prompt == null) {
            return;
        }
        event.setCancelled(true);
        event.viewers().clear();
        String answer = PlainTextComponentSerializer.plainText().serialize(event.originalMessage()).strip();
        mainThread.run(() -> {
            if (!player.isOnline()) {
                return;
            }
            if (answer.equalsIgnoreCase("cancel")) {
                messages.send(player, "prompt.cancelled");
                prompt.onCancel().run();
            } else {
                prompt.onAnswer().accept(answer);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
