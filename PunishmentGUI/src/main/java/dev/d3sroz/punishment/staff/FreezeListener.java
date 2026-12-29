package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Locale;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Everything a frozen player cannot do. They also cannot be hurt. */
public final class FreezeListener implements Listener {

    private final FreezeService freeze;
    private final Configuration config;
    private final Messages messages;

    public FreezeListener(FreezeService freeze, Configuration config) {
        this.freeze = freeze;
        this.config = config;
        this.messages = config.messages();
    }

    /** Looking around and falling stay possible: a player held in mid-air would be kicked for flying. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedPosition() || !isFrozen(event.getPlayer())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to.getX() == from.getX() && to.getZ() == from.getZ() && to.getY() <= from.getY()) {
            return;
        }
        Location held = to.clone();
        held.setX(from.getX());
        held.setY(Math.min(from.getY(), to.getY()));
        held.setZ(from.getZ());
        event.setTo(held);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL) {
            cancelIfFrozen(event.getPlayer(), event); // Thrown before the freeze.
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        cancelIfFrozen(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        cancelIfFrozen(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        cancelIfFrozen(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        cancelIfFrozen(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        cancelIfFrozen(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        cancelIfFrozen(event.getPlayer(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        cancelIfFrozen(event.getEntity(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        cancelIfFrozen(event.getWhoClicked(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        cancelIfFrozen(event.getEntity(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        Entity attacker = event.getDamager();
        if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        cancelIfFrozen(attacker, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!isFrozen(event.getPlayer())) {
            return;
        }
        String label = event.getMessage().substring(1).stripLeading().split("\\s", 2)[0].toLowerCase(Locale.ROOT);
        if (!config.settings().frozenCommands().contains(label)) {
            event.setCancelled(true);
            messages.send(event.getPlayer(), "freeze.no-commands");
        }
    }

    // After prompts and staff chat have had their turn at LOWEST, before mutes at LOW:
    // a muted player still has to be able to answer staff.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (isFrozen(event.getPlayer())) {
            event.setCancelled(true);
            event.viewers().clear();
            freeze.sendChat(event.getPlayer(),
                    PlainTextComponentSerializer.plainText().serialize(event.originalMessage()));
        }
    }

    /** Leaving stays recorded. Being kicked or banned settles the matter, so it ends the freeze. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!isFrozen(player)) {
            return;
        }
        if (event.getReason() == PlayerQuitEvent.QuitReason.KICKED) {
            freeze.release(player.getUniqueId());
        } else {
            freeze.warnAboutLogout(player);
        }
    }

    private boolean isFrozen(Entity entity) {
        return freeze.isFrozen(entity.getUniqueId());
    }

    private void cancelIfFrozen(Entity entity, Cancellable event) {
        if (isFrozen(entity)) {
            event.setCancelled(true);
        }
    }
}
