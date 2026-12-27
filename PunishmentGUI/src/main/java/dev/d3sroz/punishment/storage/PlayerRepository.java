package dev.d3sroz.punishment.storage;

import dev.d3sroz.punishment.model.AltAccount;
import dev.d3sroz.punishment.model.PlayerRecord;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jetbrains.annotations.Nullable;

/** Known players and the connection fingerprints that link them. */
public final class PlayerRepository {

    private static final String ACTIVE = """
            EXISTS (SELECT 1 FROM punishments x WHERE x.target_uuid = p.uuid AND x.type = '%s'
                    AND x.revoked_at IS NULL AND (x.expires_at IS NULL OR x.expires_at > ?))""";

    private static final String FIND_ALTS = """
            SELECT p.uuid, p.name, p.last_seen, p.exempt, %s AS banned, %s AS muted
            FROM players p
            WHERE p.uuid <> ?
              AND p.uuid IN (SELECT other.uuid FROM connections mine
                             JOIN connections other ON other.fingerprint = mine.fingerprint
                             WHERE mine.uuid = ?)
            ORDER BY p.last_seen DESC""".formatted(ACTIVE.formatted("BAN"), ACTIVE.formatted("MUTE"));

    private final Database database;

    public PlayerRepository(Database database) {
        this.database = database;
    }

    /** Records a login. {@code fingerprint} is null when the address should be ignored. */
    public CompletableFuture<Void> recordLogin(UUID uuid, String name, @Nullable String fingerprint) {
        return database.submitTransaction(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("""
                    INSERT INTO players (uuid, name, last_seen) VALUES (?, ?, ?)
                    ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen""")) {
                statement.setString(1, uuid.toString());
                statement.setString(2, name);
                statement.setLong(3, Instant.now().toEpochMilli());
                statement.executeUpdate();
            }
            if (fingerprint != null) {
                try (PreparedStatement statement = conn.prepareStatement(
                        "INSERT OR IGNORE INTO connections (uuid, fingerprint) VALUES (?, ?)")) {
                    statement.setString(1, uuid.toString());
                    statement.setString(2, fingerprint);
                    statement.executeUpdate();
                }
            }
            return null;
        });
    }

    public CompletableFuture<Void> setExempt(UUID uuid, boolean exempt) {
        return database.submit(conn -> {
            try (PreparedStatement statement =
                         conn.prepareStatement("UPDATE players SET exempt = ? WHERE uuid = ?")) {
                statement.setBoolean(1, exempt);
                statement.setString(2, uuid.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }

    /** Finds a player by name. If a name changed hands, the most recent owner wins. */
    public CompletableFuture<Optional<PlayerRecord>> findByName(String name) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT uuid, name, exempt FROM players WHERE name = ? ORDER BY last_seen DESC LIMIT 1")) {
                statement.setString(1, name);
                try (ResultSet rows = statement.executeQuery()) {
                    return rows.next()
                            ? Optional.of(new PlayerRecord(UUID.fromString(rows.getString("uuid")),
                                    rows.getString("name"), rows.getBoolean("exempt")))
                            : Optional.empty();
                }
            }
        });
    }

    public CompletableFuture<List<AltAccount>> findAlts(UUID uuid) {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(FIND_ALTS)) {
                long now = Instant.now().toEpochMilli();
                statement.setLong(1, now);
                statement.setLong(2, now);
                statement.setString(3, uuid.toString());
                statement.setString(4, uuid.toString());
                List<AltAccount> alts = new ArrayList<>();
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        alts.add(new AltAccount(
                                UUID.fromString(rows.getString("uuid")),
                                rows.getString("name"),
                                Instant.ofEpochMilli(rows.getLong("last_seen")),
                                rows.getBoolean("exempt"),
                                rows.getBoolean("banned"),
                                rows.getBoolean("muted")));
                    }
                }
                return alts;
            }
        });
    }
}
