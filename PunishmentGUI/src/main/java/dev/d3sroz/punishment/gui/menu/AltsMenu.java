package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.AltAccount;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.util.Dates;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Accounts linked to a player. Shows names and status only, never anything about the address. */
public final class AltsMenu extends PagedMenu<AltAccount> {

    private final Menus menus;
    private final PlayerRecord target;
    private final List<AltAccount> alts;

    public AltsMenu(Player viewer, Menus menus, PlayerRecord target, List<AltAccount> alts) {
        super(viewer, Theme.NEUTRAL, "Alts of " + target.name());
        this.menus = menus;
        this.target = target;
        this.alts = alts;
    }

    @Override
    protected List<AltAccount> entries() {
        return alts;
    }

    @Override
    protected ItemStack icon(AltAccount alt) {
        List<Component> lore = new ArrayList<>();
        lore.add(Items.field("Last login", Dates.format(alt.lastSeen())));
        if (alt.banned()) {
            lore.add(Items.warning("Currently banned"));
        }
        if (alt.muted()) {
            lore.add(Items.warning("Currently muted"));
        }
        lore.add(Items.hint("Click to open this player"));
        return Items.head(alt.uuid(), alt.name(), lore);
    }

    @Override
    protected ClickAction onClick(AltAccount alt) {
        return click -> menus.openPunish(viewer, new PlayerRecord(alt.uuid(), alt.name(), alt.exempt()));
    }

    @Override
    protected String emptyText() {
        return "No linked accounts";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openPunish(viewer, target));
        set(INFO_SLOT, Items.button(Material.SPYGLASS, "Linked accounts: " + alts.size(),
                Items.hint("These have used the same connection."),
                Items.hint("Family and shared networks also match,"),
                Items.hint("so treat this as a lead, not proof.")));
    }
}
