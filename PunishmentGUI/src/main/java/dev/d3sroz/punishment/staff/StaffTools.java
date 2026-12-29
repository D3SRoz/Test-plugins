package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.gui.menu.InspectMenu;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.Plugin;

/** The regular upkeep of vanish, freeze, mod mode and open inspect menus. */
public final class StaffTools {

    private static final long SLOW_TICKS = 40;
    private static final long INSPECT_TICKS = 10;

    private StaffTools() {
    }

    public static void start(Plugin plugin, VanishService vanish, FreezeService freeze, ModModeService modMode) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            modMode.tick(); // Before vanish: leaving mod mode can end it.
            vanish.tick();
            freeze.tick();
        }, SLOW_TICKS, SLOW_TICKS);
        Bukkit.getScheduler().runTaskTimer(plugin, StaffTools::refreshInspectMenus, INSPECT_TICKS, INSPECT_TICKS);
    }

    private static void refreshInspectMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory open = player.getOpenInventory().getTopInventory();
            if (open != null && open.getHolder() instanceof InspectMenu menu) {
                menu.refresh();
            }
        }
    }
}
