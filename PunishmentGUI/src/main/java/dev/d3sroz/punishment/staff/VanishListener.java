package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.config.Messages;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Iterator;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerListPingEvent;

/** Stops vanished players giving themselves away. */
public final class VanishListener implements Listener {

    private final VanishService vanish;
    private final Messages messages;

    public VanishListener(VanishService vanish, Messages messages) {
        this.vanish = vanish;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        vanish.onJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void hideJoinMessage(PlayerJoinEvent event) {
        if (vanish.isVanished(event.getPlayer())) {
            event.joinMessage(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        if (vanish.isVanished(event.getPlayer())) {
            event.quitMessage(null);
        }
        vanish.onQuit(event.getPlayer());
    }

    // After staff chat and prompts, which take their messages at LOWEST.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (vanish.isVanished(event.getPlayer())) {
            event.setCancelled(true);
            messages.send(event.getPlayer(), "vanish.no-chat");
        }
    }

    @EventHandler
    public void onPing(ServerListPingEvent event) {
        Iterator<Player> shown = event.iterator();
        while (shown.hasNext()) {
            if (vanish.isVanished(shown.next())) {
                shown.remove();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        if (vanish.isVanished(event.getPlayer())) {
            event.deathMessage(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        if (vanish.isVanished(event.getPlayer())) {
            event.message(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        boolean unavoidable = event.getCause() == EntityDamageEvent.DamageCause.VOID
                || event.getCause() == EntityDamageEvent.DamageCause.KILL;
        if (!unavoidable && event.getEntity() instanceof Player player && vanish.isVanished(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player player && vanish.isVanished(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && vanish.isVanished(player)) {
            event.setCancelled(true);
        }
    }

    /** Pressure plates, tripwires and farmland. */
    @EventHandler
    public void onStep(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && vanish.isVanished(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
}
