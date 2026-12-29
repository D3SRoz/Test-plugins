package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.util.Permissions;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Hides staff from everyone who may not see them. Lasts through relogs and restarts. */
public final class VanishService {

    /** Metadata that other plugins check by convention. */
    private static final String METADATA = "vanished";

    private final Plugin plugin;
    private final Messages messages;
    private final NamespacedKey key;

    /** Online vanished players. Concurrent because chat and server pings read it off the main thread. */
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();

    public VanishService(Plugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
        this.key = new NamespacedKey(plugin, "vanished");
    }

    public boolean isVanished(Player player) {
        return vanished.contains(player.getUniqueId());
    }

    /** Switches vanish and tells the player. */
    public void toggle(Player player) {
        set(player, !isVanished(player));
        messages.send(player, isVanished(player) ? "vanish.enabled" : "vanish.disabled");
    }

    public void set(Player player, boolean hidden) {
        if (hidden) {
            player.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
            hide(player);
        } else if (vanished.remove(player.getUniqueId())) {
            player.getPersistentDataContainer().remove(key);
            player.removeMetadata(METADATA, plugin);
            player.setSleepingIgnored(false);
            player.setCollidable(true);
            Bukkit.getOnlinePlayers().forEach(viewer -> viewer.showPlayer(plugin, player));
        }
    }

    /** Sets up a joining player: still vanished from last time, and unable to see others who are. */
    public void onJoin(Player player) {
        if (player.getPersistentDataContainer().has(key)) {
            hide(player);
        }
        updateViewer(player);
    }

    public void onQuit(Player player) {
        vanished.remove(player.getUniqueId());
    }

    /** Reminds vanished staff, and catches up with ranks that changed since the last time. */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isVanished(player)) {
                if (player.hasPermission(Permissions.VANISH)) {
                    player.sendActionBar(messages.get("vanish.reminder"));
                } else {
                    set(player, false);
                }
            }
            updateViewer(player);
        }
    }

    private void hide(Player player) {
        vanished.add(player.getUniqueId());
        player.setMetadata(METADATA, new FixedMetadataValue(plugin, true));
        player.setSleepingIgnored(true);
        player.setCollidable(false);
        Bukkit.getOnlinePlayers().forEach(this::updateViewer);
    }

    private void updateViewer(Player viewer) {
        boolean seesAll = viewer.hasPermission(Permissions.VANISH_SEE);
        for (UUID uuid : vanished) {
            Player hidden = Bukkit.getPlayer(uuid);
            if (hidden == null || hidden.equals(viewer)) {
                continue;
            }
            if (seesAll) {
                viewer.showPlayer(plugin, hidden);
            } else {
                viewer.hidePlayer(plugin, hidden);
            }
        }
    }
}
