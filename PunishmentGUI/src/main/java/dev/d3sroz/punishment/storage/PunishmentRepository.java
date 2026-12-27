package dev.d3sroz.punishment.storage;

import dev.d3sroz.punishment.model.Actor;
import dev.d3sroz.punishment.model.Proof;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.model.PunishmentType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jetbrains.annotations.Nullable;

/** Reads and writes punishments and their proof links. */
public final class PunishmentRepository {

    private static final String ACTIVE = "revoked_at IS NULL AND (expires_at IS NULL OR expires_at > ?)";

    private static final String REPLACED = "Replaced by a newer punishment";
    private static final int LIST_LIMIT = 500;

    private final Database database;

    public PunishmentRepository(Database database) {
        this.database = database;
    }

    /** Saves a punishment with its proof. A new ban or mute replaces the player's active one. */
    public CompletableFuture<Punishment> create(PunishmentDraft draft, Actor issuer) {
        // Copied now: the draft belongs to the main thread.
        List<String> proofLinks = draft.proofLinks();
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        Instant expiresAt = draft.type().isTimed() && !draft.duration().isPermanent()
                ? now.plusSeconds(draft.duration().seconds())
                : null;
        UUID targetId = draft.target().uuid();
        String targetName = draft.target().name();
        PunishmentType type = draft.type();
        String reason = draft.reason();

        return database.submitTransaction(conn -> {
            if (type.isTimed()) {
                revokeActive(conn, targetId, type, issuer.name(), REPLACED, now);
            }
            long id = insert(conn, targetId, targetName, type, reason, issuer, now, expiresAt);
            for (String url : proofLinks) {
                insertProof(conn, id, url, issuer.name(), now);
            }
            return new Punishment(id, targetId, targetName, type, reason, issuer.name(),
                    now, expiresAt, null, null, null);
        });
    }

    public CompletableFuture<Optional<Punishment>> findById(long id) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("SELECT * FROM punishments WHERE id = ?")) {
                statement.setLong(1, id);
                return readAll(statement).stream().findFirst();
            }
        });
    }

    public CompletableFuture<Optional<Punishment>> findActive(UUID targetId, PunishmentType type) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT * FROM punishments WHERE target_uuid = ? AND type = ? AND " + ACTIVE
                            + " ORDER BY id DESC LIMIT 1")) {
                statement.setString(1, targetId.toString());
                statement.setString(2, type.name());
                statement.setLong(3, Instant.now().toEpochMilli());
                return readAll(statement).stream().findFirst();
            }
        });
    }

    public CompletableFuture<List<Punishment>> findHistory(UUID targetId) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT * FROM punishments WHERE target_uuid = ? ORDER BY id DESC")) {
                statement.setString(1, targetId.toString());
                return readAll(statement);
            }
        });
    }

    /** Everyone currently banned or muted, newest first. */
    public CompletableFuture<List<Punishment>> findAllActive(PunishmentType type) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT * FROM punishments WHERE type = ? AND " + ACTIVE + " ORDER BY id DESC LIMIT ?")) {
                statement.setString(1, type.name());
                statement.setLong(2, Instant.now().toEpochMilli());
                statement.setInt(3, LIST_LIMIT);
                return readAll(statement);
            }
        });
    }

    /** What one staff member issued, newest first. */
    public CompletableFuture<List<Punishment>> findIssuedBy(UUID issuerId) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT * FROM punishments WHERE issuer_uuid = ? ORDER BY id DESC LIMIT ?")) {
                statement.setString(1, issuerId.toString());
                statement.setInt(2, LIST_LIMIT);
                return readAll(statement);
            }
        });
    }

    /**
     * How often a player was punished for each reason. Punishments that staff lifted do not count,
     * but ones replaced by a newer punishment do. Keys are lower case.
     */
    public CompletableFuture<Map<String, Integer>> countOffences(UUID targetId, PunishmentType type) {
        return findHistory(targetId).thenApply(history -> {
            Map<String, Integer> counts = new HashMap<>();
            for (Punishment punishment : history) {
                boolean stands = punishment.revokedAt() == null || REPLACED.equals(punishment.revokeReason());
                if (punishment.type() == type && stands) {
                    counts.merge(punishment.reason().toLowerCase(Locale.ROOT), 1, Integer::sum);
                }
            }
            return counts;
        });
    }

    /** Lifts one punishment. Returns false if it was no longer active. */
    public CompletableFuture<Boolean> revoke(long id, Actor actor, String reason) {
        return database.submit(conn -> {
            long now = Instant.now().toEpochMilli();
            try (PreparedStatement statement = conn.prepareStatement(
                    "UPDATE punishments SET revoked_at = ?, revoked_by = ?, revoke_reason = ? WHERE id = ? AND "
                            + ACTIVE)) {
                statement.setLong(1, now);
                statement.setString(2, actor.name());
                statement.setString(3, reason);
                statement.setLong(4, id);
                statement.setLong(5, now);
                return statement.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Void> addProof(long punishmentId, String url, Actor actor) {
        return database.submit(conn -> {
            insertProof(conn, punishmentId, url, actor.name(), Instant.now());
            return null;
        });
    }

    public CompletableFuture<Void> removeProof(long proofId) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("DELETE FROM proofs WHERE id = ?")) {
                statement.setLong(1, proofId);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<List<Proof>> findProof(long punishmentId) {
        return database.submit(conn -> {
            try (PreparedStatement statement =
                         conn.prepareStatement("SELECT * FROM proofs WHERE punishment_id = ? ORDER BY id")) {
                statement.setLong(1, punishmentId);
                List<Proof> proof = new ArrayList<>();
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        proof.add(new Proof(rows.getLong("id"), rows.getString("url"),
                                rows.getString("added_by"), Instant.ofEpochMilli(rows.getLong("added_at"))));
                    }
                }
                return proof;
            }
        });
    }

    private static long insert(Connection conn, UUID targetId, String targetName, PunishmentType type,
                               String reason, Actor issuer, Instant now, @Nullable Instant expiresAt)
            throws SQLException {
        try (PreparedStatement statement = conn.prepareStatement("""
                INSERT INTO punishments
                    (target_uuid, target_name, type, reason, issuer_uuid, issuer_name, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, targetId.toString());
            statement.setString(2, targetName);
            statement.setString(3, type.name());
            statement.setString(4, reason);
            statement.setString(5, issuer.uuid() == null ? null : issuer.uuid().toString());
            statement.setString(6, issuer.name());
            statement.setLong(7, now.toEpochMilli());
            statement.setObject(8, expiresAt == null ? null : expiresAt.toEpochMilli());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static void insertProof(Connection conn, long punishmentId, String url, String addedBy, Instant now)
            throws SQLException {
        try (PreparedStatement statement = conn.prepareStatement(
                "INSERT OR IGNORE INTO proofs (punishment_id, url, added_by, added_at) VALUES (?, ?, ?, ?)")) {
            statement.setLong(1, punishmentId);
            statement.setString(2, url);
            statement.setString(3, addedBy);
            statement.setLong(4, now.toEpochMilli());
            statement.executeUpdate();
        }
    }

    private static void revokeActive(Connection conn, UUID targetId, PunishmentType type, String by,
                                     String reason, Instant now) throws SQLException {
        try (PreparedStatement statement = conn.prepareStatement(
                "UPDATE punishments SET revoked_at = ?, revoked_by = ?, revoke_reason = ?"
                        + " WHERE target_uuid = ? AND type = ? AND " + ACTIVE)) {
            statement.setLong(1, now.toEpochMilli());
            statement.setString(2, by);
            statement.setString(3, reason);
            statement.setString(4, targetId.toString());
            statement.setString(5, type.name());
            statement.setLong(6, now.toEpochMilli());
            statement.executeUpdate();
        }
    }

    private static List<Punishment> readAll(PreparedStatement statement) throws SQLException {
        List<Punishment> punishments = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                punishments.add(new Punishment(
                        rows.getLong("id"),
                        UUID.fromString(rows.getString("target_uuid")),
                        rows.getString("target_name"),
                        PunishmentType.valueOf(rows.getString("type")),
                        rows.getString("reason"),
                        rows.getString("issuer_name"),
                        Instant.ofEpochMilli(rows.getLong("created_at")),
                        readInstant(rows, "expires_at"),
                        readInstant(rows, "revoked_at"),
                        rows.getString("revoked_by"),
                        rows.getString("revoke_reason")));
            }
        }
        return punishments;
    }

    private static @Nullable Instant readInstant(ResultSet rows, String column) throws SQLException {
        long millis = rows.getLong(column);
        return rows.wasNull() ? null : Instant.ofEpochMilli(millis);
    }
}
