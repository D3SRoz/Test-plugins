package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.Report;
import dev.d3sroz.punishment.util.Dates;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Open reports for staff, oldest first. */
public final class ReportsMenu extends PagedMenu<Report> {

    private final Menus menus;
    private final List<Report> reports;

    public ReportsMenu(Player viewer, Menus menus, List<Report> reports) {
        super(viewer, Theme.WARN, "Open reports");
        this.menus = menus;
        this.reports = reports;
    }

    @Override
    protected List<Report> entries() {
        return reports;
    }

    @Override
    protected ItemStack icon(Report report) {
        List<Component> lore = new ArrayList<>(Items.wrappedField("Reason", report.reason()));
        lore.add(Items.field("Reported by", report.reporterName()));
        lore.add(Items.field("Date", Dates.format(report.createdAt())));
        lore.add(Items.hint("Left-click to open this player"));
        lore.add(Items.warning("Right-click to mark as handled"));
        return Items.head(report.targetId(), report.targetName(), lore);
    }

    @Override
    protected ClickAction onClick(Report report) {
        return click -> {
            if (click.isRightClick()) {
                menus.reports().close(viewer, report, () -> menus.openReports(viewer));
            } else {
                menus.openPunishByName(viewer, report.targetName());
            }
        };
    }

    @Override
    protected String emptyText() {
        return "No open reports";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openHome(viewer));
        set(INFO_SLOT, Items.button(Material.BOOK, "Open: " + reports.size()));
    }
}
