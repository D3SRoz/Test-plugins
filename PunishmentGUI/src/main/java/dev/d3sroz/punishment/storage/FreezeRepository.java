package dev.d3sroz.punishment.storage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Remembers who is frozen, so logging out or a restart does not free them. */
public final class FreezeRepository {

    private final Database database;

    public FreezeRepository(Database database) {
        this.database = database;
    }

    public CompletableFuture<Set<UUID>> findAll() {
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("SELECT uuid FROM frozen");
                 ResultSet rows = statement.executeQuery()) {
                Set<UUID> frozen = new HashSet<>();
                while (rows.next()) {
                    frozen.add(UUID.fromString(rows.getString("uuid")));
                }
                return frozen;
            }
        });
    }

    public CompletableFuture<Void> save(UUID uuid, boolean frozen) {
        String sql = frozen ? "INSERT OR IGNORE INTO frozen (uuid) VALUES (?)" : "DELETE FROM frozen WHERE uuid = ?";
        return database.submit(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setString(1, uuid.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }
}
