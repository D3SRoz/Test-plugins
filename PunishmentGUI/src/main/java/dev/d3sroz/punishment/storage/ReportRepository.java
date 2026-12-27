package dev.d3sroz.punishment.storage;

import dev.d3sroz.punishment.model.Actor;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Report;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Reads and writes player reports. */
public final class ReportRepository {

    private static final int LIST_LIMIT = 500;

    private final Database database;

    public ReportRepository(Database database) {
        this.database = database;
    }

    /** Saves a report. Returns false if this player already has an open one about the target. */
    public CompletableFuture<Boolean> create(UUID reporterId, String reporterName, PlayerRecord target, String reason) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("""
                    INSERT INTO reports (reporter_uuid, reporter_name, target_uuid, target_name, reason, created_at)
                    SELECT ?, ?, ?, ?, ?, ?
                    WHERE NOT EXISTS (SELECT 1 FROM reports
                                      WHERE reporter_uuid = ? AND target_uuid = ? AND closed_at IS NULL)""")) {
                statement.setString(1, reporterId.toString());
                statement.setString(2, reporterName);
                statement.setString(3, target.uuid().toString());
                statement.setString(4, target.name());
                statement.setString(5, reason);
                statement.setLong(6, Instant.now().toEpochMilli());
                statement.setString(7, reporterId.toString());
                statement.setString(8, target.uuid().toString());
                return statement.executeUpdate() > 0;
            }
        });
    }

    /** Open reports, oldest first, leaving out any about {@code viewerId} themselves. */
    public CompletableFuture<List<Report>> findOpen(UUID viewerId) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT * FROM reports WHERE closed_at IS NULL AND target_uuid <> ? ORDER BY id LIMIT ?")) {
                statement.setString(1, viewerId.toString());
                statement.setInt(2, LIST_LIMIT);
                List<Report> reports = new ArrayList<>();
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        reports.add(new Report(
                                rows.getLong("id"),
                                UUID.fromString(rows.getString("reporter_uuid")),
                                rows.getString("reporter_name"),
                                UUID.fromString(rows.getString("target_uuid")),
                                rows.getString("target_name"),
                                rows.getString("reason"),
                                Instant.ofEpochMilli(rows.getLong("created_at"))));
                    }
                }
                return reports;
            }
        });
    }

    /** Closes a report. Returns false if someone else already did. */
    public CompletableFuture<Boolean> close(long id, Actor actor) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "UPDATE reports SET closed_at = ?, closed_by = ? WHERE id = ? AND closed_at IS NULL")) {
                statement.setLong(1, Instant.now().toEpochMilli());
                statement.setString(2, actor.name());
                statement.setLong(3, id);
                return statement.executeUpdate() > 0;
            }
        });
    }
}
