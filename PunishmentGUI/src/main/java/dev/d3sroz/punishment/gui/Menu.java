package dev.d3sroz.punishment.gui;

import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A chest menu whose slots run an action when clicked. {@link MenuListener} delivers the clicks. */
public abstract class Menu implements InventoryHolder {

    /** What a slot does when clicked. */
    @FunctionalInterface
    public interface ClickAction {
        void run(ClickType click);
    }

    private static final Sound CLICK_SOUND =
            Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.4f, 1.2f);

    protected final Player viewer;
    private final Inventory inventory;
    private final Map<Integer, ClickAction> actions = new HashMap<>();

    protected final Theme theme;

    protected Menu(Player viewer, int rows, Theme theme, String title) {
        this.viewer = viewer;
        this.theme = theme;
        this.inventory = Bukkit.createInventory(this, rows * 9, Component.text(title, theme.title()));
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
        drawFrame();
        draw();
    }

    protected final void set(int slot, @Nullable ItemStack item) {
        inventory.setItem(slot, item);
        actions.remove(slot);
    }

    protected final void set(int slot, ItemStack item, ClickAction action) {
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }

    /** Fills the edge. Menus that need every slot can override this. */
    protected void drawFrame() {
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            boolean edge = slot < 9 || slot >= size - 9 || slot % 9 == 0 || slot % 9 == 8;
            if (edge) {
                inventory.setItem(slot, Items.filler(theme.frame()));
            }
        }
    }

    final void click(int slot, ClickType click) {
        ClickAction action = actions.get(slot);
        if (action != null) {
            viewer.playSound(CLICK_SOUND);
            action.run(click);
        }
    }

    @Override
    public final @NotNull Inventory getInventory() {
        return inventory;
    }
}
