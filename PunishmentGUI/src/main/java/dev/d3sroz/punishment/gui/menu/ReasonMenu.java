package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.model.PunishmentDuration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Step 1: why. A reason with set durations skips step 2, using the player's record to pick one. */
public final class ReasonMenu extends PagedMenu<PresetReason> {

    private final Menus menus;
    private final PunishmentDraft draft;
    private final Map<String, Integer> offences;

    /** @param offences earlier punishments of this type per lower-case reason */
    public ReasonMenu(Player viewer, Menus menus, PunishmentDraft draft, Map<String, Integer> offences) {
        super(viewer, Theme.of(draft.type()), draft.type().displayName() + " " + draft.target().name() + ": why?");
        this.menus = menus;
        this.draft = draft;
        this.offences = offences;
    }

    @Override
    protected List<PresetReason> entries() {
        return menus.config().reasons().get(draft.type());
    }

    @Override
    protected ItemStack icon(PresetReason reason) {
        int earlier = earlierOffences(reason);
        List<Component> lore = new ArrayList<>();
        if (reason.hasDuration()) {
            lore.add(Items.field("Duration", reason.durationAfter(earlier).toDisplayString()));
        } else if (draft.type().isTimed()) {
            lore.add(Items.field("Duration", describeDurations(reason)));
        }
        if (earlier > 0) {
            lore.add(Items.warning("Punished for this " + earlier + (earlier == 1 ? " time" : " times") + " before"));
        }
        if (reason.durations().size() > 1) {
            lore.addAll(Items.wrappedField("Repeat offences", describeDurations(reason)));
        }
        return Items.button(Material.PAPER, theme, reason.text(), lore);
    }

    @Override
    protected ClickAction onClick(PresetReason reason) {
        return click -> choose(reason);
    }

    @Override
    protected String emptyText() {
        return "No reasons yet, type a custom one";
    }

    @Override
    protected void drawButtons() {
        set(HEADER_SLOT, Items.head(draft.target().uuid(), draft.target().name(),
                List.of(Items.field("Issuing", draft.type().displayName()))));
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openPunish(viewer, draft.target()));
        set(ACTION_SLOT, Items.button(Material.NAME_TAG, "Custom reason", Items.hint("Type it in chat")),
                click -> menus.prompts().ask(viewer, "prompt.reason",
                        input -> choose(new PresetReason(input, List.of())), this::open));
    }

    private void choose(PresetReason reason) {
        draft.reason(reason.text());
        if (draft.type().isTimed() && !reason.hasDuration()) {
            menus.openDurations(viewer, draft);
            return;
        }
        if (reason.hasDuration()) {
            draft.duration(reason.durationAfter(earlierOffences(reason)));
        }
        menus.openConfirm(viewer, draft);
    }

    private int earlierOffences(PresetReason reason) {
        return offences.getOrDefault(reason.text().toLowerCase(Locale.ROOT), 0);
    }

    /** E.g. "7 days, then 30 days, then Permanent". */
    static String describeDurations(PresetReason reason) {
        return reason.hasDuration()
                ? reason.durations().stream().map(PunishmentDuration::toDisplayString)
                        .collect(Collectors.joining(", then "))
                : "Staff choose";
    }
}
