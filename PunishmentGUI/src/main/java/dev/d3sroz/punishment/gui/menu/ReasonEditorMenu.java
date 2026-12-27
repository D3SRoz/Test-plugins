package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.config.ReasonPresets;
import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** Add, reword and remove the reasons offered for one punishment type. */
public final class ReasonEditorMenu extends PagedMenu<PresetReason> {

    private static final int MAX_LENGTH = 100;

    private final Menus menus;
    private final PunishmentType type;

    public ReasonEditorMenu(Player viewer, Menus menus, PunishmentType type) {
        super(viewer, Theme.EDITOR, "Edit " + type.lowerName() + " reasons");
        this.menus = menus;
        this.type = type;
    }

    @Override
    protected List<PresetReason> entries() {
        return presets().get(type);
    }

    @Override
    protected ItemStack icon(PresetReason reason) {
        List<Component> lore = new ArrayList<>();
        if (type.isTimed()) {
            lore.addAll(Items.wrappedField("Duration", ReasonMenu.describeDurations(reason)));
        }
        lore.add(Items.hint("Left-click to reword"));
        if (type.isTimed()) {
            lore.add(Items.hint("Right-click to edit durations"));
        }
        lore.add(Items.warning("Shift + right-click to remove"));
        return Items.button(Material.PAPER, theme, reason.text(), lore);
    }

    @Override
    protected ClickAction onClick(PresetReason reason) {
        return click -> {
            if (click == ClickType.SHIFT_RIGHT) {
                remove(reason);
            } else if (click.isLeftClick()) {
                askText(reason.text(), text -> {
                    report(presets().change(type, reason, reason.withText(text)), "info.reason-saved", text);
                    open();
                });
            } else if (click.isRightClick() && type.isTimed()) {
                menus.openReasonDurations(viewer, type, reason);
            }
        };
    }

    @Override
    protected String emptyText() {
        return "No reasons yet";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openEditor(viewer));
        set(ACTION_SLOT, Items.button(Material.LIME_DYE, "Add reason", Items.hint("Type it in chat")),
                click -> askText("", this::add));
    }

    /** Saves the reason, then moves on to its durations if it can have any. */
    private void add(String text) {
        PresetReason added = new PresetReason(text, List.of());
        boolean saved = presets().add(type, added);
        report(saved, "info.reason-saved", text);
        if (saved && type.isTimed()) {
            menus.openReasonDurations(viewer, type, added);
        } else {
            open();
        }
    }

    /** Asks for a reason until it is usable. {@code current} may be typed again, e.g. to fix capital letters. */
    private void askText(String current, Consumer<String> onText) {
        menus.prompts().ask(viewer, "prompt.reason", text -> {
            if (!menus.allowed(viewer, Permissions.EDITOR)) {
                return;
            }
            if (text.length() > MAX_LENGTH) {
                messages().send(viewer, "error.reason-too-long", Messages.value("max", MAX_LENGTH));
                open();
            } else if (!text.equalsIgnoreCase(current) && presets().contains(type, text)) {
                messages().send(viewer, "error.duplicate-reason");
                open();
            } else {
                onText.accept(text);
            }
        }, this::open);
    }

    private void remove(PresetReason reason) {
        if (menus.allowed(viewer, Permissions.EDITOR)) {
            report(presets().remove(type, reason), "info.reason-removed", reason.text());
            redraw();
        }
    }

    private void report(boolean saved, String successKey, String reason) {
        if (saved) {
            messages().send(viewer, successKey, Messages.value("reason", reason),
                    Messages.value("type", type.lowerName()));
        } else {
            messages().send(viewer, "error.save-failed");
        }
    }

    private ReasonPresets presets() {
        return menus.config().reasons();
    }

    private Messages messages() {
        return menus.config().messages();
    }
}
