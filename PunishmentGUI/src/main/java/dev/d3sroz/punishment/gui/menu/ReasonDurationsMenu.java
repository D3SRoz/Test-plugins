package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** Sets how long a reason lasts for the first offence, the second, and so on. */
public final class ReasonDurationsMenu extends PagedMenu<Integer> {

    private final Menus menus;
    private final PunishmentType type;
    private PresetReason reason;

    public ReasonDurationsMenu(Player viewer, Menus menus, PunishmentType type, PresetReason reason) {
        super(viewer, Theme.EDITOR, "Durations for this reason");
        this.menus = menus;
        this.type = type;
        this.reason = reason;
    }

    /** Positions in the duration list. The same duration can appear twice, so entries are indexes. */
    @Override
    protected List<Integer> entries() {
        return IntStream.range(0, reason.durations().size()).boxed().toList();
    }

    @Override
    protected ItemStack icon(Integer index) {
        boolean last = index == reason.durations().size() - 1;
        ItemStack item = Items.button(Material.CLOCK, theme, "Offence " + (index + 1) + (last ? " and later" : ""),
                List.of(Items.field("Duration", reason.durations().get(index).toDisplayString()),
                        Items.hint("Left-click to change"),
                        Items.warning("Shift + right-click to remove")));
        item.setAmount(Math.min(index + 1, item.getMaxStackSize()));
        return item;
    }

    @Override
    protected ClickAction onClick(Integer index) {
        return click -> {
            if (click == ClickType.SHIFT_RIGHT) {
                edit(durations -> durations.remove(index.intValue()));
            } else if (click.isLeftClick()) {
                pick(duration -> edit(durations -> durations.set(index, duration)));
            }
        };
    }

    @Override
    protected String emptyText() {
        return "Staff choose the duration";
    }

    @Override
    protected void drawButtons() {
        set(HEADER_SLOT, Items.button(Material.PAPER, theme, reason.text(), List.of(
                Items.hint("Add several durations to punish"), Items.hint("repeat offences for longer."),
                Items.hint("Leave it empty to let staff choose."))));
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openReasonEditor(viewer, type));
        set(ACTION_SLOT, Items.button(Material.LIME_DYE, "Add duration",
                Items.field("For", "Offence " + (reason.durations().size() + 1))),
                click -> pick(duration -> edit(durations -> durations.add(duration))));
    }

    private void pick(Consumer<PunishmentDuration> onPick) {
        new DurationMenu(viewer, menus, type, "How long?", true, onPick, this::open).open();
    }

    private void edit(Consumer<List<PunishmentDuration>> change) {
        if (!menus.allowed(viewer, Permissions.EDITOR)) {
            return;
        }
        List<PunishmentDuration> durations = new ArrayList<>(reason.durations());
        change.accept(durations);
        PresetReason updated = reason.withDurations(durations);
        if (menus.config().reasons().change(type, reason, updated)) {
            reason = updated;
        } else {
            menus.config().messages().send(viewer, "error.save-failed");
        }
        open();
    }
}
