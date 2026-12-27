package dev.d3sroz.punishment.service;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.Actor;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Report;
import dev.d3sroz.punishment.storage.ReportRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Takes reports from players and passes them to staff. Main thread only. */
public final class ReportService {

    private static final int MAX_REASON_LENGTH = 200;

    private final ReportRepository reports;
    private final Configuration config;
    private final Messages messages;
    private final MainThread mainThread;
    private final Map<UUID, Instant> lastReports = new HashMap<>();

    public ReportService(ReportRepository reports, Configuration config, MainThread mainThread) {
        this.reports = reports;
        this.config = config;
        this.messages = config.messages();
        this.mainThread = mainThread;
    }

    /** Checks whether the player may report the target right now, telling them why if not. */
    public boolean canReport(Player reporter, PlayerRecord target) {
        if (reporter.getUniqueId().equals(target.uuid())) {
            messages.send(reporter, "error.report-self");
            return false;
        }
        long wait = secondsUntilAllowed(reporter.getUniqueId());
        if (wait > 0) {
            messages.send(reporter, "error.report-cooldown", Messages.value("seconds", wait));
            return false;
        }
        return true;
    }

    public void submit(Player reporter, PlayerRecord target, String reason) {
        if (!canReport(reporter, target)) {
            return;
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            messages.send(reporter, "error.reason-too-long", Messages.value("max", MAX_REASON_LENGTH));
            return;
        }
        lastReports.put(reporter.getUniqueId(), Instant.now());
        mainThread.whenDone(reports.create(reporter.getUniqueId(), reporter.getName(), target, reason), created -> {
            if (created) {
                messages.send(reporter, "report.sent", Messages.value("player", target.name()));
                alertStaff(reporter, target, reason);
            } else {
                messages.send(reporter, "error.already-reported", Messages.value("player", target.name()));
            }
        }, () -> messages.send(reporter, "error.internal"));
    }

    public CompletableFuture<List<Report>> findOpen(Player viewer) {
        return reports.findOpen(viewer.getUniqueId());
    }

    /** Marks a report as dealt with and thanks the reporter if they are online. */
    public void close(Player staff, Report report, Runnable afterwards) {
        if (!staff.hasPermission(Permissions.REPORTS)) {
            messages.send(staff, "error.no-permission");
            return;
        }
        mainThread.whenDone(reports.close(report.id(), Actor.of(staff)), closed -> {
            Player reporter = Bukkit.getPlayer(report.reporterId());
            if (closed && reporter != null) {
                messages.send(reporter, "report.reviewed", Messages.value("player", report.targetName()));
            }
            afterwards.run();
        }, () -> messages.send(staff, "error.internal"));
    }

    /** Reminds staff of waiting reports when they join. */
    public void remind(Player staff) {
        if (staff.hasPermission(Permissions.REPORTS)) {
            mainThread.whenDone(findOpen(staff), open -> {
                if (!open.isEmpty() && staff.isOnline()) {
                    staff.sendMessage(linked("report.waiting", Messages.value("count", open.size())));
                }
            }, () -> { });
        }
    }

    /** Staff are not told about reports against themselves. */
    private void alertStaff(Player reporter, PlayerRecord target, String reason) {
        Component alert = linked("report.alert", Messages.value("reporter", reporter.getName()),
                Messages.value("player", target.name()), Messages.value("reason", reason));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(Permissions.REPORTS) && !player.getUniqueId().equals(target.uuid())) {
                player.sendMessage(alert);
            }
        }
        Bukkit.getConsoleSender().sendMessage(alert);
    }

    /** A prefixed message that opens the reports menu when clicked. */
    private Component linked(String key, TagResolver... values) {
        return messages.get("prefix").append(messages.get(key, values)).clickEvent(ClickEvent.runCommand("/reports"));
    }

    private long secondsUntilAllowed(UUID reporter) {
        Instant last = lastReports.get(reporter);
        if (last == null) {
            return 0;
        }
        long passed = Duration.between(last, Instant.now()).toSeconds();
        long left = config.settings().reportCooldownSeconds() - passed;
        if (left <= 0) {
            lastReports.remove(reporter);
        }
        return left;
    }
}
