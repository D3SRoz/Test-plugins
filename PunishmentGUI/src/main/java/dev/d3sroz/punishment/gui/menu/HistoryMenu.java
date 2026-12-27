package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.model.PunishmentType;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A player's punishments, newest first, with a filter for each type. */
public final class HistoryMenu extends PagedMenu<Punishment> {

    private final Menus menus;
    private final PlayerRecord target;
    private final List<Punishment> history;

    /** Null shows every type. */
    private @Nullable PunishmentType filter;

    public HistoryMenu(Player viewer, Menus menus, PlayerRecord target, List<Punishment> history) {
        super(viewer, Theme.NEUTRAL, "History of " + target.name());
        this.menus = menus;
        this.target = target;
        this.history = history;
    }

    @Override
    protected List<Punishment> entries() {
        return filter == null ? history : history.stream().filter(entry -> entry.type() == filter).toList();
    }

    @Override
    protected ItemStack icon(Punishment punishment) {
        return PunishmentIcons.icon(punishment, Items.hint("Click for proof and options"));
    }

    @Override
    protected ClickAction onClick(Punishment punishment) {
        return click -> menus.openPunishment(viewer, punishment, () -> menus.openHistory(viewer, target));
    }

    @Override
    protected String emptyText() {
        return "Clean record";
    }

    @Override
    protected void drawButtons() {
        set(HEADER_SLOT, Items.head(target.uuid(), target.name(),
                List.of(Items.field("Total", String.valueOf(history.size())))));
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openPunish(viewer, target));
        set(ACTION_SLOT, Items.button(Material.HOPPER, "Filter",
                Items.field("Showing", filter == null ? "Everything" : filter.displayName() + " only"),
                Items.hint("Click for the next type")), click -> {
            filter = nextFilter();
            turnTo(0);
        });
    }

    private @Nullable PunishmentType nextFilter() {
        PunishmentType[] types = PunishmentType.values();
        if (filter == null) {
            return types[0];
        }
        return filter.ordinal() + 1 < types.length ? types[filter.ordinal() + 1] : null;
    }
}
