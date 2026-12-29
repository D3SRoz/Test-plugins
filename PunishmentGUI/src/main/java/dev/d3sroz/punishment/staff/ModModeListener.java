package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Runs the mod mode tools and keeps staff from touching the world while they use them. */
public final class ModModeListener implements Listener {

    private static final int JUMP_RANGE = 120;

    private final ModModeService modMode;
    private final VanishService vanish;
    private final FreezeService freeze;
    private final Menus menus;
    private final Messages messages;
    private final MainThread mainThread;

    public ModModeListener(ModModeService modMode, VanishService vanish, FreezeService freeze, Menus menus,
                           Messages messages, MainThread mainThread) {
        this.modMode = modMode;
        this.vanish = vanish;
        this.freeze = freeze;
        this.menus = menus;
        this.messages = messages;
        this.mainThread = mainThread;
    }

    // --- Tools ---------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!modMode.isActive(player)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND && event.getAction().isRightClick()) {
            modMode.toolOf(event.getItem()).filter(tool -> !tool.targetsPlayer())
                    .ifPresent(tool -> mainThread.run(() -> use(player, tool)));
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUseOnEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!modMode.isActive(player)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND && event.getRightClicked() instanceof Player target) {
            modMode.toolOf(player.getInventory().getItemInMainHand()).filter(ModTool::targetsPlayer)
                    .ifPresent(tool -> mainThread.run(() -> useOn(player, tool, target)));
        }
    }

    private void use(Player player, ModTool tool) {
        if (!modMode.isActive(player) || !menus.allowed(player, tool.permission())) {
            return;
        }
        switch (tool) {
            case JUMP -> jump(player);
            case PLAYERS -> menus.openTeleport(player);
            case RANDOM -> visitRandomPlayer(player);
            case REPORTS -> menus.openReports(player);
            case VANISH -> vanish.toggle(player);
            case LEAVE -> modMode.toggle(player);
            default -> throw new IllegalStateException(tool + " needs a player");
        }
    }

    private void useOn(Player player, ModTool tool, Player target) {
        if (!menus.allowed(player, tool.permission())) {
            return;
        }
        PlayerRecord record = new PlayerRecord(target.getUniqueId(), target.getName(),
                target.hasPermission(Permissions.EXEMPT));
        switch (tool) {
            case INSPECT -> menus.openInspect(player, record);
            case FREEZE -> freeze.toggle(player, record);
            case PUNISH -> menus.openPunish(player, record);
            default -> throw new IllegalStateException(tool + " does not need a player");
        }
    }

    private void jump(Player player) {
        Block block = player.getTargetBlockExact(JUMP_RANGE);
        if (block == null) {
            messages.send(player, "mod-mode.nothing-there");
            return;
        }
        Location destination = block.getLocation().add(0.5, 1, 0.5);
        destination.setDirection(player.getLocation().getDirection());
        player.teleport(destination);
    }

    private void visitRandomPlayer(Player player) {
        List<? extends Player> others = Bukkit.getOnlinePlayers().stream()
                .filter(other -> !other.hasPermission(Permissions.MOD_MODE)).toList();
        if (others.isEmpty()) {
            messages.send(player, "mod-mode.nobody");
            return;
        }
        Player chosen = others.get(ThreadLocalRandom.current().nextInt(others.size()));
        player.teleport(chosen);
        messages.send(player, "mod-mode.visiting", Messages.value("player", chosen.getName()));
    }

    // --- Hands off -------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        cancelIfActive(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        cancelIfActive(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        cancelIfActive(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        cancelIfActive(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        cancelIfActive(event.getEntity(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        cancelIfActive(event.getWhoClicked(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        cancelIfActive(event.getWhoClicked(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        cancelIfActive(event.getEntity(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        cancelIfActive(event.getDamager(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID
                && event.getCause() != EntityDamageEvent.DamageCause.KILL) {
            cancelIfActive(event.getEntity(), event);
        }
    }

    /** The void can still kill. The tools must not drop, and the saved items are safe anyway. */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (modMode.isActive(event.getPlayer())) {
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (modMode.isActive(player)) {
            mainThread.run(() -> player.setAllowFlight(true));
        }
    }

    private void cancelIfActive(Entity entity, Cancellable event) {
        if (entity instanceof Player player && modMode.isActive(player)) {
            event.setCancelled(true);
        }
    }
}
