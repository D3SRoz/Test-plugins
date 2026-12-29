package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.gui.menu.ItemsMenu;
import dev.d3sroz.punishment.util.MainThread;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Shows hidden staff a copy of a chest instead of opening it, because the lid and its sound would give
 * them away. Vanished staff who really want to open it can sneak.
 */
public final class SilentContainerListener implements Listener {

    private final VanishService vanish;
    private final ModModeService modMode;
    private final MainThread mainThread;

    public SilentContainerListener(VanishService vanish, ModModeService modMode, MainThread mainThread) {
        this.vanish = vanish;
        this.modMode = modMode;
        this.mainThread = mainThread;
    }

    // First, so land protection has not cancelled the click yet and mod mode has not either.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onOpen(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        boolean quiet = modMode.isActive(player) || vanish.isVanished(player) && !player.isSneaking();
        if (!quiet || event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || modMode.toolOf(event.getItem()).filter(tool -> !tool.targetsPlayer()).isPresent()
                || !(event.getClickedBlock().getState() instanceof Container container)) {
            return;
        }
        event.setCancelled(true);
        event.setUseItemInHand(Event.Result.DENY);
        ItemStack[] contents = container.getInventory().getContents();
        mainThread.run(() -> new ItemsMenu(player, "Looking inside (copy)", contents).open());
    }
}
