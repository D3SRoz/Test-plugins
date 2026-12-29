package dev.d3sroz.punishment.staff;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * What a player had before mod mode, stored inside their own player data. The server saves that together
 * with their inventory, so after a crash they have either both or neither, and items are never lost or doubled.
 */
final class SavedState {

    private final NamespacedKey root;
    private final NamespacedKey items;
    private final NamespacedKey gameMode;
    private final NamespacedKey mayFly;
    private final NamespacedKey flying;
    private final NamespacedKey vanished;
    private final NamespacedKey world;
    private final NamespacedKey position;

    SavedState(Plugin plugin) {
        root = new NamespacedKey(plugin, "before_mod_mode");
        items = new NamespacedKey(plugin, "items");
        gameMode = new NamespacedKey(plugin, "game_mode");
        mayFly = new NamespacedKey(plugin, "may_fly");
        flying = new NamespacedKey(plugin, "flying");
        vanished = new NamespacedKey(plugin, "was_vanished");
        world = new NamespacedKey(plugin, "world");
        position = new NamespacedKey(plugin, "position");
    }

    boolean exists(Player player) {
        return player.getPersistentDataContainer().has(root);
    }

    void save(Player player, boolean isVanished) {
        PersistentDataContainer data = player.getPersistentDataContainer().getAdapterContext()
                .newPersistentDataContainer();
        Location location = player.getLocation();
        data.set(items, PersistentDataType.BYTE_ARRAY,
                ItemStack.serializeItemsAsBytes(player.getInventory().getContents()));
        data.set(gameMode, PersistentDataType.STRING, player.getGameMode().name());
        data.set(mayFly, PersistentDataType.BOOLEAN, player.getAllowFlight());
        data.set(flying, PersistentDataType.BOOLEAN, player.isFlying());
        data.set(vanished, PersistentDataType.BOOLEAN, isVanished);
        data.set(world, PersistentDataType.STRING, location.getWorld().getName());
        data.set(position, PersistentDataType.STRING, location.getX() + " " + location.getY() + " "
                + location.getZ() + " " + location.getYaw() + " " + location.getPitch());
        player.getPersistentDataContainer().set(root, PersistentDataType.TAG_CONTAINER, data);
    }

    /** Gives everything back and forgets it. Returns whether the player was vanished before. */
    boolean restore(Player player, boolean moveBack) {
        PersistentDataContainer data =
                player.getPersistentDataContainer().get(root, PersistentDataType.TAG_CONTAINER);
        player.getInventory().setContents(
                ItemStack.deserializeItemsFromBytes(data.get(items, PersistentDataType.BYTE_ARRAY)));
        player.setGameMode(GameMode.valueOf(data.get(gameMode, PersistentDataType.STRING)));
        World previousWorld = Bukkit.getWorld(data.get(world, PersistentDataType.STRING));
        if (moveBack && previousWorld != null) {
            String[] parts = data.get(position, PersistentDataType.STRING).split(" ");
            player.leaveVehicle();
            player.teleport(new Location(previousWorld, Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                    Double.parseDouble(parts[2]), Float.parseFloat(parts[3]), Float.parseFloat(parts[4])));
        }
        boolean couldFly = data.get(mayFly, PersistentDataType.BOOLEAN);
        player.setFallDistance(0);
        player.setAllowFlight(couldFly);
        player.setFlying(couldFly && data.get(flying, PersistentDataType.BOOLEAN));
        player.getPersistentDataContainer().remove(root);
        return data.get(vanished, PersistentDataType.BOOLEAN);
    }
}
