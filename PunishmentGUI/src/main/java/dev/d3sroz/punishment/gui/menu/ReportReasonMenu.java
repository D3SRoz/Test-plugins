package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PlayerRecord;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shown to players by /report: pick what the other player did. */
public final class ReportReasonMenu extends PagedMenu<String> {

    private final Menus menus;
    private final PlayerRecord target;

    public ReportReasonMenu(Player viewer, Menus menus, PlayerRecord target) {
        super(viewer, Theme.WARN, "Report " + target.name());
        this.menus = menus;
        this.target = target;
    }

    @Override
    protected List<String> entries() {
        return menus.config().settings().reportReasons();
    }

    @Override
    protected ItemStack icon(String reason) {
        return Items.button(Material.PAPER, theme, reason, List.of(Items.hint("Click to send this report")));
    }

    @Override
    protected ClickAction onClick(String reason) {
        return click -> submit(reason);
    }

    @Override
    protected String emptyText() {
        return "Type a reason instead";
    }

    @Override
    protected void drawButtons() {
        set(HEADER_SLOT, Items.head(target.uuid(), target.name(), List.of(Items.hint("What did they do?"))));
        set(ACTION_SLOT, Items.button(Material.NAME_TAG, "Something else", Items.hint("Type it in chat")),
                click -> menus.prompts().ask(viewer, "prompt.reason", this::submit, this::open));
    }

    private void submit(String reason) {
        viewer.closeInventory();
        menus.reports().submit(viewer, target, reason);
    }
}
