package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.config.ReasonPresets;
import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Add, change and remove the reasons offered for one punishment type, and how long each one lasts. */
public final class ReasonEditorMenu extends PagedMenu<PresetReason> {

    private static final int MAX_LENGTH = 100;

    private final Menus menus;
    private final PunishmentType type;

    public ReasonEditorMenu(Player viewer, Menus menus, PunishmentType type) {
        super(viewer, "Edit " + type.lowerName() + " reasons");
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
            lore.add(Items.field("Duration", ReasonMenu.describeDuration(reason)));
        }
        lore.add(Items.hint("Left-click to reword"));
        if (type.isTimed()) {
            lore.add(Items.hint("Right-click to change the duration"));
        }
        lore.add(Items.warning("Shift + right-click to remove"));
        return Items.button(Material.PAPER, reason.text(), lore);
    }

    @Override
    protected ClickAction onClick(PresetReason reason) {
        return click -> {
            if (click == ClickType.SHIFT_RIGHT) {
                remove(reason);
            } else if (click.isLeftClick()) {
                askText(text -> save(reason.withText(text), reason));
            } else if (click.isRightClick() && type.isTimed()) {
                askDuration(reason, reason);
            }
        };
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openEditor(viewer));
        set(ACTION_SLOT, Items.button(Material.LIME_DYE, "Add reason", Items.hint("Type it in chat")),
                click -> askText(text -> {
                    PresetReason added = new PresetReason(text, null);
                    if (type.isTimed()) {
                        askDuration(added, null);
                    } else {
                        save(added, null);
                    }
                }));
    }

    private void askText(Consumer<String> onText) {
        menus.prompts().ask(viewer, "prompt.reason", text -> {
            if (text.length() > MAX_LENGTH) {
                messages().send(viewer, "error.reason-too-long", Messages.value("max", MAX_LENGTH));
                open();
            } else {
                onText.accept(text);
            }
        }, this::open);
    }

    private void askDuration(PresetReason reason, @Nullable PresetReason replaced) {
        new ReasonDurationMenu(viewer, menus, type,
                duration -> save(reason.withDuration(duration), replaced), this::open).open();
    }

    /** Adds a reason, or swaps it in for {@code replaced}. */
    private void save(PresetReason reason, @Nullable PresetReason replaced) {
        if (!menus.allowed(viewer, Permissions.EDITOR)) {
            return;
        }
        // Changing only capital letters is an edit, not a duplicate.
        boolean sameEntry = replaced != null && replaced.text().equalsIgnoreCase(reason.text())
                && Objects.equals(replaced.duration(), reason.duration());
        if (!sameEntry && presets().contains(type, reason)) {
            messages().send(viewer, "error.duplicate-reason");
        } else {
            boolean saved = replaced == null
                    ? presets().add(type, reason)
                    : presets().change(type, replaced, reason);
            report(saved, "info.reason-saved", reason);
        }
        open();
    }

    private void remove(PresetReason reason) {
        if (menus.allowed(viewer, Permissions.EDITOR)) {
            report(presets().remove(type, reason), "info.reason-removed", reason);
            redraw();
        }
    }

    private void report(boolean saved, String successKey, PresetReason reason) {
        if (saved) {
            messages().send(viewer, successKey, Messages.value("reason", reason.text()),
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
