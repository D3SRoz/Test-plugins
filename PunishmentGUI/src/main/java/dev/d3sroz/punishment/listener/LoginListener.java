package dev.d3sroz.punishment.listener;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.service.AltService;
import dev.d3sroz.punishment.service.PunishmentService;
import dev.d3sroz.punishment.service.ReportService;
import dev.d3sroz.punishment.storage.PlayerRepository;
import dev.d3sroz.punishment.storage.PunishmentRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Keeps banned players out and records logins for the alt checker. */
public final class LoginListener implements Listener {

    private static final long TIMEOUT_SECONDS = 10;

    private final PunishmentRepository punishments;
    private final PlayerRepository players;
    private final PunishmentService service;
    private final AltService alts;
    private final ReportService reports;
    private final Messages messages;
    private final MainThread mainThread;
    private final Logger logger;

    public LoginListener(PunishmentRepository punishments, PlayerRepository players, PunishmentService service,
                         AltService alts, ReportService reports, Messages messages, MainThread mainThread, Logger logger) {
        this.punishments = punishments;
        this.players = players;
        this.service = service;
        this.alts = alts;
        this.reports = reports;
        this.messages = messages;
        this.mainThread = mainThread;
        this.logger = logger;
    }

    /** Runs off the main thread, so waiting for the database is safe here. */
    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID uuid = event.getUniqueId();
        try {
            // Recorded even when banned, so a banned player's new connection still links their alts.
            alts.recordLogin(uuid, event.getName(), event.getAddress());
            Optional<Punishment> ban = punishments.findActive(uuid, PunishmentType.BAN)
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (ban.isPresent()) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, service.banScreen(ban.get()));
                return;
            }
            service.cacheMute(uuid, punishments.findActive(uuid, PunishmentType.MUTE)
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            logger.log(Level.SEVERE, "Could not check punishments for " + event.getName(), e);
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, messages.get("screen.login-error"));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        mainThread.logFailure(
                players.setExempt(player.getUniqueId(), player.hasPermission(Permissions.EXEMPT)));
        service.refresh(player);
        alts.warnAboutBannedAlts(player);
        reports.remind(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer().getUniqueId());
    }
}
