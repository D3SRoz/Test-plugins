package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.config.DurationPresets;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Add, change and remove the durations offered for one punishment type. */
public final class DurationEditorMenu extends PagedMenu<PunishmentDuration> {

    private final Menus menus;
    private final PunishmentType type;

    public DurationEditorMenu(Player viewer, Menus menus, PunishmentType type) {
        super(viewer, Theme.EDITOR, "Edit " + type.lowerName() + " durations");
        this.menus = menus;
        this.type = type;
    }

    @Override
    protected List<PunishmentDuration> entries() {
        return presets().get(type);
    }

    @Override
    protected ItemStack icon(PunishmentDuration duration) {
        return Items.button(duration.isPermanent() ? Material.BEDROCK : Material.CLOCK, duration.toDisplayString(),
                Items.hint("Left-click to change"),
                Items.warning("Shift + right-click to remove"));
    }

    @Override
    protected ClickAction onClick(PunishmentDuration duration) {
        return click -> {
            if (click.isShiftClick() && click.isRightClick()) {
                remove(duration);
            } else if (click.isLeftClick()) {
                menus.prompts().ask(viewer, "prompt.duration",
                        input -> save(input, Optional.of(duration)), this::open);
            }
        };
    }

    @Override
    protected String emptyText() {
        return "No durations yet";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openEditor(viewer));
        set(ACTION_SLOT, Items.button(Material.LIME_DYE, "Add duration", Items.hint("Type it in chat")),
                click -> menus.prompts().ask(viewer, "prompt.duration",
                        input -> save(input, Optional.empty()), this::open));
    }

    /** Adds the typed duration, or swaps it in for {@code replaced}. */
    private void save(String input, Optional<PunishmentDuration> replaced) {
        if (!menus.allowed(viewer, Permissions.EDITOR)) {
            return;
        }
        Optional<PunishmentDuration> parsed = PunishmentDuration.parse(input);
        if (parsed.isEmpty()) {
            messages().send(viewer, "error.bad-duration");
        } else if (presets().contains(type, parsed.get())) {
            messages().send(viewer, "error.duplicate-duration", describe(parsed.get()));
        } else {
            boolean saved = replaced.isPresent()
                    ? presets().change(type, replaced.get(), parsed.get())
                    : presets().add(type, parsed.get());
            report(saved, "info.duration-saved", parsed.get());
        }
        open();
    }

    private void remove(PunishmentDuration duration) {
        if (menus.allowed(viewer, Permissions.EDITOR)) {
            report(presets().remove(type, duration), "info.duration-removed", duration);
            redraw();
        }
    }

    private void report(boolean saved, String successKey, PunishmentDuration duration) {
        if (saved) {
            messages().send(viewer, successKey, describe(duration), Messages.value("type", type.lowerName()));
        } else {
            messages().send(viewer, "error.save-failed");
        }
    }

    private static TagResolver describe(PunishmentDuration duration) {
        return Messages.value("duration", duration.toDisplayString());
    }

    private DurationPresets presets() {
        return menus.config().durations();
    }

    private Messages messages() {
        return menus.config().messages();
    }
}
