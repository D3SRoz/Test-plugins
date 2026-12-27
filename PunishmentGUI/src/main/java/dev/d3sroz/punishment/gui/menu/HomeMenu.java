package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Start page, opened by /punish without a name. */
public final class HomeMenu extends Menu {

    private final Menus menus;
    private final int openReports;

    public HomeMenu(Player viewer, Menus menus, int openReports) {
        super(viewer, 5, Theme.NEUTRAL, "Punishments");
        this.menus = menus;
        this.openReports = openReports;
    }

    @Override
    protected void draw() {
        long visiblePlayers = Bukkit.getOnlinePlayers().stream().filter(viewer::canSee).count();
        set(11, Items.button(Material.PLAYER_HEAD, theme, "Online players", List.of(
                Items.field("Online", String.valueOf(visiblePlayers)), Items.hint("Click to choose one"))),
                click -> menus.openPlayerList(viewer));
        set(13, Items.button(Material.COMPASS, theme, "Find a player", List.of(
                Items.hint("Type a name, online or not"))), click -> menus.searchPlayer(viewer));

        if (viewer.hasPermission(Permissions.REPORTS)) {
            ItemStack reports = Items.button(Material.WRITABLE_BOOK, Theme.WARN, "Reports", List.of(
                    Items.field("Open", String.valueOf(openReports)), Items.hint("Click to view")));
            set(15, openReports > 0 ? Items.glowing(reports) : reports, click -> menus.openReports(viewer));
        }
        if (viewer.hasPermission(Permissions.HISTORY)) {
            drawActive(29, PunishmentType.BAN, "Active bans");
            drawActive(31, PunishmentType.MUTE, "Active mutes");
            set(33, Items.button(Material.BOOK, theme, "Recent punishments", List.of(
                    Items.hint("Everything staff did lately"))), click -> menus.openRecent(viewer));
        }
        if (viewer.hasPermission(Permissions.EDITOR)) {
            set(40, Items.button(Material.COMPARATOR, Theme.EDITOR, "Editor", List.of(
                    Items.hint("Reasons and durations"))), click -> menus.openEditor(viewer));
        }
    }

    private void drawActive(int slot, PunishmentType type, String name) {
        set(slot, Items.button(type.icon(), Theme.of(type), name, List.of(Items.hint("Click to view or lift"))),
                click -> menus.openActive(viewer, type));
    }
}
