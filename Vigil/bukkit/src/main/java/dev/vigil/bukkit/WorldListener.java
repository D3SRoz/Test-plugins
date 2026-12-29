package dev.vigil.bukkit;

import dev.vigil.core.Engine;
import dev.vigil.core.check.PlayerData;
import org.bukkit.GameMode;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;

/** What packets do not tell: which block was really mined, and what kind of menu is open. */
final class WorldListener implements Listener {
    private final Engine engine;

    WorldListener(Engine engine) {
        this.engine = engine;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            engine.mined(event.getPlayer().getUniqueId(), event.getBlock().getType().name());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        PlayerData data = engine.find(event.getPlayer().getUniqueId());
        if (data != null) {
            // By name: barrels and shulker boxes are newer than 1.8.
            String type = event.getInventory().getType().name();
            data.onMenuOpened(type.endsWith("CHEST") || type.equals("BARREL") || type.equals("SHULKER_BOX"));
        }
    }
}
