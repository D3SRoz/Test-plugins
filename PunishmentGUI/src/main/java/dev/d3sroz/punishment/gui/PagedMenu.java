package dev.d3sroz.punishment.gui;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A framed six-row menu that lists entries over as many pages as needed, with buttons on the bottom row. */
public abstract class PagedMenu<T> extends Menu {

    private static final int COLUMNS = 7;
    private static final int PAGE_SIZE = COLUMNS * 4;
    private static final int EMPTY_SLOT = 22;

    protected static final int HEADER_SLOT = 4;
    protected static final int BACK_SLOT = 45;
    private static final int PREVIOUS_SLOT = 48;
    protected static final int INFO_SLOT = 49;
    private static final int NEXT_SLOT = 50;
    protected static final int SECOND_ACTION_SLOT = 52;
    protected static final int ACTION_SLOT = 53;

    private int page;

    protected PagedMenu(Player viewer, Theme theme, String title) {
        super(viewer, 6, theme, title);
    }

    protected abstract List<T> entries();

    protected abstract ItemStack icon(T entry);

    protected abstract ClickAction onClick(T entry);

    /** Shown in the middle when there are no entries. */
    protected abstract String emptyText();

    /** Adds the header and the bottom-row buttons. */
    protected abstract void drawButtons();

    @Override
    protected final void draw() {
        List<T> entries = entries();
        int lastPage = Math.max(0, (entries.size() - 1) / PAGE_SIZE);
        page = Math.min(page, lastPage);

        int start = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < entries.size(); i++) {
            T entry = entries.get(start + i);
            set(innerSlot(i), icon(entry), onClick(entry));
        }
        if (entries.isEmpty()) {
            set(EMPTY_SLOT, Items.button(Material.STRUCTURE_VOID, emptyText()));
        }
        if (page > 0) {
            set(PREVIOUS_SLOT, Items.button(Material.ARROW, "Previous page"), click -> turnTo(page - 1));
        }
        if (page < lastPage) {
            set(NEXT_SLOT, Items.button(Material.ARROW, "Next page"), click -> turnTo(page + 1));
        }
        drawButtons();
    }

    protected final void turnTo(int newPage) {
        page = newPage;
        redraw();
    }

    /** Position inside the frame, left to right from the second row. */
    private static int innerSlot(int index) {
        return 9 * (index / COLUMNS + 1) + index % COLUMNS + 1;
    }
}
