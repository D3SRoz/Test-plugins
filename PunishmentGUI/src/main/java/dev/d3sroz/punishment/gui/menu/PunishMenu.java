package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Everything staff can do with one player. Buttons they lack permission for are left out. */
public final class PunishMenu extends Menu {

    private static final Map<PunishmentType, Integer> TYPE_SLOTS = Map.of(
            PunishmentType.BAN, 19,
            PunishmentType.MUTE, 21,
            PunishmentType.KICK, 23,
            PunishmentType.WARN, 25);

    private final Menus menus;
    private final PlayerRecord target;

    public PunishMenu(Player viewer, Menus menus, PlayerRecord target) {
        super(viewer, 5, "Punish " + target.name());
        this.menus = menus;
        this.target = target;
    }

    @Override
    protected void draw() {
        Player online = Bukkit.getPlayer(target.uuid());
        boolean visible = online != null && viewer.canSee(online);
        set(4, Items.head(target.uuid(), target.name(), List.of(
                Items.field("Status", visible ? "Online" : "Offline"))));

        TYPE_SLOTS.forEach((type, slot) -> {
            if (viewer.hasPermission(type.permission())) {
                set(slot, Items.button(type.icon(), type.displayName(), Items.hint("Click to start")),
                        click -> menus.startDraft(viewer, target, type));
            }
        });
        if (viewer.hasPermission(Permissions.HISTORY)) {
            set(39, Items.button(Material.BOOK, "History", Items.hint("Past punishments and proof")),
                    click -> menus.openHistory(viewer, target));
        }
        if (viewer.hasPermission(Permissions.ALTS)) {
            set(41, Items.button(Material.SPYGLASS, "Alt accounts", Items.hint("Accounts on the same connection")),
                    click -> menus.openAlts(viewer, target));
        }
    }
}
