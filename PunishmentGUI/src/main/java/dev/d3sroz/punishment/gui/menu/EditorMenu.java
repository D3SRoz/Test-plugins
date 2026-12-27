package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Editor start page: reasons on the top row, durations below. */
public final class EditorMenu extends Menu {

    private final Menus menus;

    public EditorMenu(Player viewer, Menus menus) {
        super(viewer, 5, Theme.EDITOR, "Punishment editor");
        this.menus = menus;
    }

    @Override
    protected void draw() {
        drawReasons(10, PunishmentType.BAN);
        drawReasons(12, PunishmentType.MUTE);
        drawReasons(14, PunishmentType.KICK);
        drawReasons(16, PunishmentType.WARN);
        drawDurations(28, PunishmentType.BAN);
        drawDurations(30, PunishmentType.MUTE);
        if (viewer.hasPermission(Permissions.USE)) {
            set(36, Items.button(Material.ARROW, "Back"), click -> menus.openHome(viewer));
        }
    }

    private void drawReasons(int slot, PunishmentType type) {
        int count = menus.config().reasons().get(type).size();
        set(slot, Items.button(type.icon(), type.displayName() + " reasons",
                Items.field("Options", String.valueOf(count)), Items.hint("Click to edit")),
                click -> menus.openReasonEditor(viewer, type));
    }

    private void drawDurations(int slot, PunishmentType type) {
        int count = menus.config().durations().get(type).size();
        set(slot, Items.button(Material.CLOCK, type.displayName() + " durations",
                Items.field("Options", String.valueOf(count)), Items.hint("Click to edit")),
                click -> menus.openDurationEditor(viewer, type));
    }
}
