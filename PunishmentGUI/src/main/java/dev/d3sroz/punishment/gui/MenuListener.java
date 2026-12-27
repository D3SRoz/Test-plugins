package dev.d3sroz.punishment.gui;

import dev.d3sroz.punishment.util.MainThread;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/** Stops items being moved in menus and passes clicks on to them. */
public final class MenuListener implements Listener {

    private final MainThread mainThread;

    public MenuListener(MainThread mainThread) {
        this.mainThread = mainThread;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= menu.getInventory().getSize()) {
            return;
        }
        // Bukkit forbids opening or closing inventories inside a click event, so act a tick later.
        // The holder check drops the second half of a double click once the menu has moved on.
        mainThread.run(() -> {
            if (menu.viewer.getOpenInventory().getTopInventory().getHolder() == menu) {
                menu.click(slot, event.getClick());
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }
}
