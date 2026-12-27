package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentDraft;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Step 1: why. A reason with a set duration skips step 2. */
public final class ReasonMenu extends PagedMenu<PresetReason> {

    private final Menus menus;
    private final PunishmentDraft draft;

    public ReasonMenu(Player viewer, Menus menus, PunishmentDraft draft) {
        super(viewer, draft.type().displayName() + " " + draft.target().name() + ": why?");
        this.menus = menus;
        this.draft = draft;
    }

    @Override
    protected List<PresetReason> entries() {
        return menus.config().reasons().get(draft.type());
    }

    @Override
    protected ItemStack icon(PresetReason reason) {
        if (!draft.type().isTimed()) {
            return Items.button(Material.PAPER, reason.text());
        }
        return Items.button(Material.PAPER, reason.text(), Items.field("Duration", describeDuration(reason)));
    }

    @Override
    protected ClickAction onClick(PresetReason reason) {
        return click -> choose(reason);
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openPunish(viewer, draft.target()));
        set(ACTION_SLOT, Items.button(Material.NAME_TAG, "Custom reason", Items.hint("Type it in chat")),
                click -> menus.prompts().ask(viewer, "prompt.reason",
                        input -> choose(new PresetReason(input, null)), this::open));
    }

    private void choose(PresetReason reason) {
        draft.reason(reason.text());
        if (!draft.type().isTimed()) {
            menus.openConfirm(viewer, draft);
        } else if (reason.duration() == null) {
            menus.openDurations(viewer, draft);
        } else {
            draft.duration(reason.duration());
            menus.openConfirm(viewer, draft);
        }
    }

    static String describeDuration(PresetReason reason) {
        return reason.duration() == null ? "Staff choose" : reason.duration().toDisplayString();
    }
}
