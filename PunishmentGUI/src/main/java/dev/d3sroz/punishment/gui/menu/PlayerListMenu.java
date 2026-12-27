package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.util.Permissions;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Pick an online player. */
public final class PlayerListMenu extends PagedMenu<PlayerRecord> {

    private final Menus menus;

    public PlayerListMenu(Player viewer, Menus menus) {
        super(viewer, Theme.NEUTRAL, "Punish: choose a player");
        this.menus = menus;
    }

    @Override
    protected List<PlayerRecord> entries() {
        return Bukkit.getOnlinePlayers().stream()
                .filter(viewer::canSee) // Vanished staff stay hidden.
                .map(player -> new PlayerRecord(player.getUniqueId(), player.getName(),
                        player.hasPermission(Permissions.EXEMPT)))
                .sorted(Comparator.comparing(PlayerRecord::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    protected ItemStack icon(PlayerRecord target) {
        return Items.head(target.uuid(), target.name(), List.of(Items.hint("Click to select")));
    }

    @Override
    protected ClickAction onClick(PlayerRecord target) {
        return click -> menus.openPunish(viewer, target);
    }

    @Override
    protected String emptyText() {
        return "Nobody is online";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openHome(viewer));
        set(ACTION_SLOT, Items.button(Material.COMPASS, "Find a player", Items.hint("Type a name, online or not")),
                click -> menus.searchPlayer(viewer));
    }
}
