package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.Punishment;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Punishments of many players: everyone banned, everyone muted, or the latest of any kind. */
public final class PunishmentListMenu extends PagedMenu<Punishment> {

    private final Menus menus;
    private final List<Punishment> punishments;
    private final Runnable reopen;

    /** @param reopen loads this list again, for coming back from a punishment */
    public PunishmentListMenu(Player viewer, Menus menus, Theme theme, String title, List<Punishment> punishments,
                              Runnable reopen) {
        super(viewer, theme, title);
        this.menus = menus;
        this.punishments = punishments;
        this.reopen = reopen;
    }

    @Override
    protected List<Punishment> entries() {
        return punishments;
    }

    @Override
    protected ItemStack icon(Punishment punishment) {
        List<Component> lore = new ArrayList<>();
        lore.add(Items.field("Punishment", PunishmentIcons.title(punishment)));
        lore.addAll(PunishmentIcons.describe(punishment));
        lore.add(Items.hint("Click for proof and options"));
        return Items.head(punishment.targetId(), punishment.targetName(), lore);
    }

    @Override
    protected ClickAction onClick(Punishment punishment) {
        return click -> menus.openPunishment(viewer, punishment, reopen);
    }

    @Override
    protected String emptyText() {
        return "Nothing here";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openHome(viewer));
        set(INFO_SLOT, Items.button(Material.BOOK, "Total: " + punishments.size()));
    }
}
