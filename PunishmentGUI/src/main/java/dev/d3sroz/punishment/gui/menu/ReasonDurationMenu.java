package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Sets how long a reason lasts. Picks null when staff should choose each time. */
public final class ReasonDurationMenu extends DurationMenu {

    private static final int STAFF_CHOOSE_SLOT = 52;

    private final Consumer<PunishmentDuration> onPick;

    public ReasonDurationMenu(Player viewer, Menus menus, PunishmentType type,
                              Consumer<PunishmentDuration> onPick, Runnable onBack) {
        super(viewer, menus, type, "How long for this reason?", true, onPick, onBack);
        this.onPick = onPick;
    }

    @Override
    protected void drawButtons() {
        super.drawButtons();
        set(STAFF_CHOOSE_SLOT, Items.button(Material.PLAYER_HEAD, "Let staff choose",
                Items.hint("Staff pick a duration each time")), click -> onPick.accept(null));
    }
}
