package dev.d3sroz.punishment.model;

import java.util.Locale;
import org.bukkit.Material;

/** The kinds of punishment staff can issue. */
public enum PunishmentType {
    BAN("Ban", true, Material.BARRIER),
    MUTE("Mute", true, Material.PAPER),
    KICK("Kick", false, Material.LEATHER_BOOTS),
    WARN("Warning", false, Material.YELLOW_BANNER);

    private final String displayName;
    private final boolean timed;
    private final Material icon;

    PunishmentType(String displayName, boolean timed, Material icon) {
        this.displayName = displayName;
        this.timed = timed;
        this.icon = icon;
    }

    public String displayName() {
        return displayName;
    }

    /** Display name for use inside a sentence. */
    public String lowerName() {
        return displayName.toLowerCase(Locale.ROOT);
    }

    /** Whether this punishment lasts for a period of time and can be lifted. */
    public boolean isTimed() {
        return timed;
    }

    public Material icon() {
        return icon;
    }

    /** Permission needed to issue this punishment. */
    public String permission() {
        return "punishment." + name().toLowerCase(Locale.ROOT);
    }
}
