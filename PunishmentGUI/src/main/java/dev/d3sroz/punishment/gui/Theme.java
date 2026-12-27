package dev.d3sroz.punishment.gui;

import dev.d3sroz.punishment.model.PunishmentType;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;

/** Colors for a menu, so staff can tell at a glance what they are doing. */
public enum Theme {
    NEUTRAL(Material.GRAY_STAINED_GLASS_PANE, NamedTextColor.DARK_GRAY, NamedTextColor.AQUA),
    BAN(Material.RED_STAINED_GLASS_PANE, NamedTextColor.DARK_RED, NamedTextColor.RED),
    MUTE(Material.ORANGE_STAINED_GLASS_PANE, NamedTextColor.GOLD, NamedTextColor.GOLD),
    KICK(Material.LIGHT_BLUE_STAINED_GLASS_PANE, NamedTextColor.DARK_AQUA, NamedTextColor.AQUA),
    WARN(Material.YELLOW_STAINED_GLASS_PANE, NamedTextColor.GOLD, NamedTextColor.YELLOW),
    EDITOR(Material.PURPLE_STAINED_GLASS_PANE, NamedTextColor.DARK_PURPLE, NamedTextColor.LIGHT_PURPLE);

    private final Material frame;
    private final NamedTextColor title;
    private final NamedTextColor accent;

    Theme(Material frame, NamedTextColor title, NamedTextColor accent) {
        this.frame = frame;
        this.title = title;
        this.accent = accent;
    }

    public static Theme of(PunishmentType type) {
        return switch (type) {
            case BAN -> BAN;
            case MUTE -> MUTE;
            case KICK -> KICK;
            case WARN -> WARN;
        };
    }

    Material frame() {
        return frame;
    }

    /** Dark enough to read on the light chest background. */
    NamedTextColor title() {
        return title;
    }

    /** Bright enough to read on dark tooltips. */
    public NamedTextColor accent() {
        return accent;
    }
}
