package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Dates;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** One player's page: their record and everything staff can do. Buttons they may not use are left out. */
public final class PunishMenu extends Menu {

    private static final int ROW = 9;
    private static final Map<PunishmentType, Integer> TYPE_SLOTS = Map.of(
            PunishmentType.BAN, 19,
            PunishmentType.MUTE, 21,
            PunishmentType.KICK, 23,
            PunishmentType.WARN, 25);

    private final Menus menus;
    private final PlayerRecord target;
    private final List<Punishment> history;

    public PunishMenu(Player viewer, Menus menus, PlayerRecord target, List<Punishment> history) {
        super(viewer, 6, Theme.NEUTRAL, "Punish " + target.name());
        this.menus = menus;
        this.target = target;
        this.history = history;
    }

    @Override
    protected void draw() {
        set(4, Items.head(target.uuid(), target.name(), overview()));
        TYPE_SLOTS.forEach(this::drawType);

        if (viewer.hasPermission(Permissions.HISTORY)) {
            set(39, Items.button(Material.BOOK, theme, "History", List.of(Items.hint("Past punishments and proof"))),
                    click -> menus.openHistory(viewer, target));
        }
        if (viewer.hasPermission(Permissions.ALTS)) {
            set(41, Items.button(Material.SPYGLASS, theme, "Alt accounts",
                    List.of(Items.hint("Accounts on the same connection"))), click -> menus.openAlts(viewer, target));
        }
        set(45, Items.button(Material.ARROW, "Back"), click -> menus.openHome(viewer));
    }

    /** The button that starts a punishment, with one below it to lift the current one. */
    private void drawType(PunishmentType type, int slot) {
        if (viewer.hasPermission(type.permission())) {
            set(slot, Items.button(type.icon(), Theme.of(type), type.displayName(),
                    List.of(Items.hint("Click to start"))), click -> menus.startDraft(viewer, target, type));
        }
        if (viewer.hasPermission(Permissions.REVOKE)) {
            history.stream().filter(entry -> entry.type() == type && entry.isActive()).findFirst()
                    .ifPresent(active -> drawLift(slot + ROW, active));
        }
    }

    private void drawLift(int slot, Punishment active) {
        set(slot, Items.glowing(Items.button(Material.LIME_DYE, "Lift active " + active.type().lowerName(),
                Items.field("Expires", Dates.formatExpiry(active.expiresAt())),
                Items.hint("Type the reason in chat"))),
                click -> menus.prompts().ask(viewer, "prompt.reason",
                        reason -> menus.punishments().revoke(viewer, active, reason,
                                () -> menus.openPunish(viewer, target)), this::open));
    }

    private List<Component> overview() {
        Player online = Bukkit.getPlayer(target.uuid());
        boolean visible = online != null && viewer.canSee(online);
        List<Component> lore = new ArrayList<>();
        lore.add(Items.field("Status", visible ? "Online" : "Offline"));
        if (viewer.hasPermission(Permissions.HISTORY)) {
            for (PunishmentType type : PunishmentType.values()) {
                long count = history.stream().filter(entry -> entry.type() == type).count();
                lore.add(Items.field(type.displayName() + "s", String.valueOf(count)));
            }
        }
        return lore;
    }
}
