package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Proof;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.util.Dates;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One punishment: its proof links, and buttons to add proof or lift it. */
public final class PunishmentMenu extends PagedMenu<Proof> {

    private static final int REVOKE_SLOT = 52;

    private final Menus menus;
    private final PlayerRecord target;
    private final Punishment punishment;
    private final List<Proof> proof;

    public PunishmentMenu(Player viewer, Menus menus, PlayerRecord target, Punishment punishment, List<Proof> proof) {
        super(viewer, HistoryMenu.title(punishment) + " proof");
        this.menus = menus;
        this.target = target;
        this.punishment = punishment;
        this.proof = proof;
    }

    @Override
    protected List<Proof> entries() {
        return proof;
    }

    @Override
    protected ItemStack icon(Proof link) {
        List<Component> lore = new ArrayList<>(Items.wrappedField("Link", link.url()));
        lore.add(Items.field("Added by", link.addedBy()));
        lore.add(Items.field("Added", Dates.format(link.addedAt())));
        lore.add(Items.hint("Click to get the link in chat"));
        if (viewer.hasPermission(Permissions.PROOF_REMOVE)) {
            lore.add(Items.warning("Shift + right-click to remove"));
        }
        return Items.button(Material.FILLED_MAP, "Proof", lore);
    }

    @Override
    protected ClickAction onClick(Proof link) {
        return click -> {
            if (click.isShiftClick() && click.isRightClick()) {
                menus.proof().remove(viewer, link, this::reopen);
            } else {
                viewer.closeInventory();
                menus.proof().sendLink(viewer, link);
            }
        };
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openHistory(viewer, target));
        set(INFO_SLOT, Items.button(punishment.type().icon(), HistoryMenu.title(punishment),
                HistoryMenu.describe(punishment)));
        if (viewer.hasPermission(Permissions.PROOF_ADD)) {
            set(ACTION_SLOT, Items.button(Material.WRITABLE_BOOK, "Add proof link", Items.hint("Paste it in chat")),
                    click -> menus.prompts().ask(viewer, "prompt.proof",
                            input -> menus.proof().add(viewer, punishment.id(), input, this::reopen), this::open));
        }
        if (punishment.isActive() && viewer.hasPermission(Permissions.REVOKE)) {
            set(REVOKE_SLOT, Items.button(Material.MILK_BUCKET, "Lift this " + punishment.type().lowerName(),
                    Items.hint("Type the reason in chat")),
                    click -> menus.prompts().ask(viewer, "prompt.reason", this::revoke, this::open));
        }
    }

    private void revoke(String reason) {
        menus.punishments().revoke(viewer, punishment, reason, () -> menus.openHistory(viewer, target));
    }

    private void reopen() {
        menus.openPunishment(viewer, target, punishment);
    }
}
