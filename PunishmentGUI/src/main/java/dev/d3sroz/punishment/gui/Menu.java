package dev.d3sroz.punishment.gui;

import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** A chest menu whose slots run an action when clicked. {@link MenuListener} delivers the clicks. */
public abstract class Menu implements InventoryHolder {

    /** What a slot does when clicked. */
    @FunctionalInterface
    public interface ClickAction {
        void run(ClickType click);
    }

    protected final Player viewer;
    private final Inventory inventory;
    private final Map<Integer, ClickAction> actions = new HashMap<>();

    protected Menu(Player viewer, int rows, String title) {
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, rows * 9, Component.text(title));
    }

    /** Fills the menu. Called every time it opens or refreshes. */
    protected abstract void draw();

    public final void open() {
        redraw();
        viewer.openInventory(inventory);
    }

    protected final void redraw() {
        inventory.clear();
        actions.clear();
        draw();
    }

    protected final void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
        actions.remove(slot);
    }

    protected final void set(int slot, ItemStack item, ClickAction action) {
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }

    protected final int size() {
        return inventory.getSize();
    }

    final void click(int slot, ClickType click) {
        ClickAction action = actions.get(slot);
        if (action != null) {
            action.run(click);
        }
    }

    @Override
    public final @NotNull Inventory getInventory() {
        return inventory;
    }
}
