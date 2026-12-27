package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.util.Dates;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A player's punishments, newest first. */
public final class HistoryMenu extends PagedMenu<Punishment> {

    private final Menus menus;
    private final PlayerRecord target;
    private final List<Punishment> history;

    public HistoryMenu(Player viewer, Menus menus, PlayerRecord target, List<Punishment> history) {
        super(viewer, "History of " + target.name());
        this.menus = menus;
        this.target = target;
        this.history = history;
    }

    @Override
    protected List<Punishment> entries() {
        return history;
    }

    @Override
    protected ItemStack icon(Punishment punishment) {
        List<Component> lore = new ArrayList<>(describe(punishment));
        lore.add(Items.hint("Click for proof and options"));
        return Items.button(punishment.type().icon(), title(punishment), lore);
    }

    @Override
    protected ClickAction onClick(Punishment punishment) {
        return click -> menus.openPunishment(viewer, target, punishment);
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openPunish(viewer, target));
        set(INFO_SLOT, Items.button(Material.BOOK, "Total: " + history.size()));
    }

    static String title(Punishment punishment) {
        return punishment.type().displayName() + " #" + punishment.id();
    }

    static List<Component> describe(Punishment punishment) {
        List<Component> lore = new ArrayList<>();
        lore.add(Items.field("Status", punishment.status()));
        lore.addAll(Items.wrappedField("Reason", punishment.reason()));
        lore.add(Items.field("By", punishment.issuerName()));
        lore.add(Items.field("Date", Dates.format(punishment.createdAt())));
        if (punishment.type().isTimed()) {
            lore.add(Items.field("Expires", Dates.formatExpiry(punishment.expiresAt())));
        }
        if (punishment.revokedAt() != null) {
            lore.add(Items.field("Lifted by", punishment.revokedBy()));
            lore.addAll(Items.wrappedField("Lift reason", punishment.revokeReason()));
        }
        return lore;
    }
}
