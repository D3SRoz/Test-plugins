package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.util.Permissions;
import org.bukkit.Material;

/** The hotbar items of mod mode. */
enum ModTool {
    JUMP(0, Material.COMPASS, "Jump", "Right-click to go where you are looking", Permissions.MOD_MODE, false),
    PLAYERS(1, Material.PLAYER_HEAD, "Players", "Right-click to pick someone to go to", Permissions.MOD_MODE, false),
    RANDOM(2, Material.ENDER_EYE, "Random check", "Right-click to go to a random player", Permissions.MOD_MODE, false),
    INSPECT(3, Material.SPYGLASS, "Inspect", "Right-click a player to see their items", Permissions.INSPECT, true),
    FREEZE(4, Material.BLUE_ICE, "Freeze", "Right-click a player to freeze or release them", Permissions.FREEZE, true),
    PUNISH(5, Material.BLAZE_ROD, "Punish", "Right-click a player to open their page", Permissions.USE, true),
    REPORTS(6, Material.WRITABLE_BOOK, "Reports", "Right-click to see open reports", Permissions.REPORTS, false),
    VANISH(7, Material.LIME_DYE, "Vanish", "Right-click to hide or show yourself", Permissions.VANISH, false),
    LEAVE(8, Material.RED_BED, "Leave mod mode", "Right-click to get your own items back", Permissions.MOD_MODE, false);

    private final int slot;
    private final Material material;
    private final String title;
    private final String hint;
    private final String permission;
    private final boolean targetsPlayer;

    ModTool(int slot, Material material, String title, String hint, String permission, boolean targetsPlayer) {
        this.slot = slot;
        this.material = material;
        this.title = title;
        this.hint = hint;
        this.permission = permission;
        this.targetsPlayer = targetsPlayer;
    }

    int slot() {
        return slot;
    }

    Material material() {
        return material;
    }

    String title() {
        return title;
    }

    String hint() {
        return hint;
    }

    String permission() {
        return permission;
    }

    /** Whether it is used on a player rather than on its own. */
    boolean targetsPlayer() {
        return targetsPlayer;
    }
}
