package dev.d3sroz.punishment.gui;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A six-row menu that lists entries over as many pages as needed, with buttons on the bottom row. */
public abstract class PagedMenu<T> extends Menu {

    private static final int PAGE_SIZE = 45;
    protected static final int BACK_SLOT = 45;
    private static final int PREVIOUS_SLOT = 48;
    protected static final int INFO_SLOT = 49;
    private static final int NEXT_SLOT = 50;
    protected static final int ACTION_SLOT = 53;

    private int page;

    protected PagedMenu(Player viewer, String title) {
        super(viewer, 6, title);
    }

    protected abstract List<T> entries();

    protected abstract ItemStack icon(T entry);

    protected abstract ClickAction onClick(T entry);

    /** Adds bottom-row buttons. */
    protected abstract void drawButtons();

    @Override
    protected final void draw() {
        List<T> entries = entries();
        int lastPage = Math.max(0, (entries.size() - 1) / PAGE_SIZE);
        page = Math.min(page, lastPage);

        int start = page * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < entries.size(); slot++) {
            T entry = entries.get(start + slot);
            set(slot, icon(entry), onClick(entry));
        }
        if (page > 0) {
            set(PREVIOUS_SLOT, Items.button(Material.ARROW, "Previous page"), click -> turnTo(page - 1));
        }
        if (page < lastPage) {
            set(NEXT_SLOT, Items.button(Material.ARROW, "Next page"), click -> turnTo(page + 1));
        }
        drawButtons();
    }

    private void turnTo(int newPage) {
        page = newPage;
        redraw();
    }
}
