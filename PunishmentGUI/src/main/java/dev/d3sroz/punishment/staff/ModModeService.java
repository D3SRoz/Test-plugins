package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.util.Permissions;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

/** Swaps staff between their own inventory and a hotbar of tools. Lasts through relogs and restarts. */
public final class ModModeService {

    private final Configuration config;
    private final Messages messages;
    private final VanishService vanish;
    private final SavedState saved;
    private final NamespacedKey toolKey;

    public ModModeService(Plugin plugin, Configuration config, VanishService vanish) {
        this.config = config;
        this.messages = config.messages();
        this.vanish = vanish;
        this.saved = new SavedState(plugin);
        this.toolKey = new NamespacedKey(plugin, "mod_tool");
    }

    public boolean isActive(Player player) {
        return saved.exists(player);
    }

    public void toggle(Player player) {
        if (isActive(player)) {
            leave(player);
        } else {
            enter(player);
        }
    }

    /** Takes staff who lost the permission out of mod mode. */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isActive(player) && !player.hasPermission(Permissions.MOD_MODE)) {
                leave(player);
            }
        }
    }

    private void enter(Player player) {
        if (player.isDead()) {
            return;
        }
        player.closeInventory(); // Drops a held item back into the inventory before it is saved.
        saved.save(player, vanish.isVanished(player));
        player.getInventory().clear();
        player.setGameMode(GameMode.SURVIVAL);
        player.setAllowFlight(true);
        player.setFlying(true);
        for (ModTool tool : ModTool.values()) {
            if (player.hasPermission(tool.permission())) {
                player.getInventory().setItem(tool.slot(), createItem(tool));
            }
        }
        if (player.hasPermission(Permissions.VANISH)) {
            vanish.set(player, true);
        }
        messages.send(player, "mod-mode.enabled");
    }

    private void leave(Player player) {
        if (player.isDead()) {
            return;
        }
        player.closeInventory();
        boolean wasVanished = saved.restore(player, config.settings().modModeReturns());
        vanish.set(player, wasVanished);
        messages.send(player, "mod-mode.disabled");
    }

    private ItemStack createItem(ModTool tool) {
        ItemStack item = Items.button(tool.material(), tool.title(), Items.hint(tool.hint()));
        item.editMeta(meta ->
                meta.getPersistentDataContainer().set(toolKey, PersistentDataType.STRING, tool.name()));
        return item;
    }

    Optional<ModTool> toolOf(@Nullable ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return Optional.empty();
        }
        String name = item.getItemMeta().getPersistentDataContainer().get(toolKey, PersistentDataType.STRING);
        return name == null ? Optional.empty() : Optional.of(ModTool.valueOf(name));
    }
}
