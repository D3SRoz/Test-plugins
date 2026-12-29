package dev.vigil.bukkit;

import dev.vigil.core.Engine;
import dev.vigil.core.log.LogMenu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The /logs menu. Only {@code event.getInventory()} is used, never the InventoryView: that turned from a class into
 * an interface in 1.21, and one jar has to run on both.
 */
final class LogMenus implements Listener {
    private static final class Holder implements InventoryHolder {
        final String name;
        Inventory inventory;

        Holder(String name) {
            this.name = name;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final Engine engine;
    private final Set<Holder> open = ConcurrentHashMap.newKeySet();

    LogMenus(Engine engine) {
        this.engine = engine;
    }

    /** Returns false if there is nothing to show. Runs on the viewer's thread. */
    boolean open(Player viewer, String name) {
        LogMenu menu = engine.logMenu(name);
        if (menu == null) {
            return false;
        }
        Holder holder = new Holder(name);
        holder.inventory = Bukkit.createInventory(holder, LogMenu.ROWS * 9, menu.title);
        fill(holder.inventory, menu);
        open.add(holder);
        viewer.openInventory(holder.inventory);
        return true;
    }

    /** Without the listener the items could be taken out, so nobody may keep a menu open past the plugin. */
    void closeAll() {
        for (Holder holder : open) {
            for (HumanEntity viewer : new ArrayList<>(holder.inventory.getViewers())) {
                viewer.closeInventory();
            }
        }
        open.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
            if (event.getRawSlot() == LogMenu.HEAD_SLOT) {
                LogMenu menu = engine.logMenu(((Holder) event.getInventory().getHolder()).name);
                if (menu != null) {
                    fill(event.getInventory(), menu);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) {
            open.remove((Holder) event.getInventory().getHolder());
        }
    }

    private static void fill(Inventory inventory, LogMenu menu) {
        ItemStack[] items = new ItemStack[inventory.getSize()];
        for (LogMenu.Icon icon : menu.icons) {
            ItemStack item = icon.item == null ? head() : new ItemStack(Material.getMaterial(icon.item.toUpperCase()));
            ItemMeta meta = item.getItemMeta();
            Player online = Bukkit.getPlayer(menu.player);
            // Only for players who are here: looking up anyone else's skin could stall the server.
            if (meta instanceof SkullMeta && online != null) {
                ((SkullMeta) meta).setOwner(online.getName());
            }
            meta.setDisplayName(icon.name);
            meta.setLore(icon.lore);
            item.setItemMeta(meta);
            items[icon.slot] = item;
        }
        inventory.setContents(items);
    }

    private static ItemStack head() {
        Material modern = Material.getMaterial("PLAYER_HEAD");
        return modern != null ? new ItemStack(modern) : new ItemStack(Material.getMaterial("SKULL_ITEM"), 1, (short) 3);
    }
}
