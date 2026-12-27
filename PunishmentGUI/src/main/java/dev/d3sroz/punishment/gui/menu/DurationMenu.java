package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.PagedMenu;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Pick a duration from the list, or type one. Used when punishing and when editing reasons. */
public final class DurationMenu extends PagedMenu<PunishmentDuration> {

    private final Menus menus;
    private final PunishmentType type;
    private final boolean allowCustom;
    private final Consumer<PunishmentDuration> onPick;
    private final Runnable onBack;

    public DurationMenu(Player viewer, Menus menus, PunishmentType type, String title, boolean allowCustom,
                        Consumer<PunishmentDuration> onPick, Runnable onBack) {
        super(viewer, Theme.of(type), title);
        this.menus = menus;
        this.type = type;
        this.allowCustom = allowCustom;
        this.onPick = onPick;
        this.onBack = onBack;
    }

    @Override
    protected List<PunishmentDuration> entries() {
        return menus.config().durations().get(type);
    }

    @Override
    protected ItemStack icon(PunishmentDuration duration) {
        return Items.button(duration.isPermanent() ? Material.BEDROCK : Material.CLOCK, theme,
                duration.toDisplayString(), List.of());
    }

    @Override
    protected ClickAction onClick(PunishmentDuration duration) {
        return click -> onPick.accept(duration);
    }

    @Override
    protected String emptyText() {
        return "No durations yet";
    }

    @Override
    protected void drawButtons() {
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> onBack.run());
        if (allowCustom) {
            set(ACTION_SLOT, Items.button(Material.NAME_TAG, "Custom duration", Items.hint("Type it in chat")),
                    click -> menus.prompts().ask(viewer, "prompt.duration", this::pickTyped, this::open));
        }
    }

    private void pickTyped(String input) {
        PunishmentDuration.parse(input).ifPresentOrElse(onPick, () -> {
            menus.config().messages().send(viewer, "error.bad-duration");
            open();
        });
    }
}
