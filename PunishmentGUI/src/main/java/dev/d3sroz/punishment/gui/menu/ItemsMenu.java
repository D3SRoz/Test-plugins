package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Theme;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A look at some items, which cannot be taken. */
public final class ItemsMenu extends Menu {

    private final ItemStack[] items;

    public ItemsMenu(Player viewer, String title, ItemStack[] items) {
        super(viewer, Math.max(1, (items.length + 8) / 9), Theme.NEUTRAL, title);
        this.items = items;
    }

    @Override
    protected void drawFrame() {
        // The items need every slot.
    }

    @Override
    protected void draw() {
        for (int slot = 0; slot < items.length; slot++) {
            set(slot, items[slot]);
        }
    }
}
