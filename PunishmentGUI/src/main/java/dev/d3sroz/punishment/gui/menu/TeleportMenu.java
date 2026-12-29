package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Mod mode's player list: click someone to go to them. */
public final class TeleportMenu extends PagedMenu<Player> {

    public TeleportMenu(Player viewer) {
        super(viewer, Theme.NEUTRAL, "Go to a player");
    }

    @Override
    protected List<Player> entries() {
        return Bukkit.getOnlinePlayers().stream()
                .filter(player -> !player.equals(viewer) && viewer.canSee(player))
                .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
                .<Player>map(player -> player)
                .toList();
    }

    @Override
    protected ItemStack icon(Player player) {
        return Items.head(player.getUniqueId(), player.getName(), List.of(
                Items.field("World", player.getWorld().getName()), Items.hint("Click to go there")));
    }

    @Override
    protected ClickAction onClick(Player player) {
        return click -> {
            viewer.closeInventory();
            if (player.isOnline()) {
                viewer.teleport(player);
            }
        };
    }

    @Override
    protected String emptyText() {
        return "Nobody else is online";
    }

    @Override
    protected void drawButtons() {
        // Picking a player is all there is to do.
    }
}
