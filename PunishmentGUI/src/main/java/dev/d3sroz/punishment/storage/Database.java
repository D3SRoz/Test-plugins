package dev.d3sroz.punishment.storage;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Owns the SQLite connection. All work runs in order on one background thread,
 * so the server thread never waits on disk.
 */
public final class Database implements AutoCloseable {

    private static final String[] SCHEMA = {
        """
        CREATE TABLE IF NOT EXISTS players (
            uuid       TEXT PRIMARY KEY,
            name       TEXT NOT NULL COLLATE NOCASE,
            last_seen  INTEGER NOT NULL,
            exempt     INTEGER NOT NULL DEFAULT 0
        )""",
        "CREATE INDEX IF NOT EXISTS idx_players_name ON players (name)",
        """
        CREATE TABLE IF NOT EXISTS connections (
            uuid         TEXT NOT NULL,
            fingerprint  TEXT NOT NULL,
            PRIMARY KEY (uuid, fingerprint)
        )""",
        "CREATE INDEX IF NOT EXISTS idx_connections_fingerprint ON connections (fingerprint)",
        """
        CREATE TABLE IF NOT EXISTS punishments (
            id             INTEGER PRIMARY KEY AUTOINCREMENT,
            target_uuid    TEXT NOT NULL,
            target_name    TEXT NOT NULL,
            type           TEXT NOT NULL,
            reason         TEXT NOT NULL,
            issuer_uuid    TEXT,
            issuer_name    TEXT NOT NULL,
            created_at     INTEGER NOT NULL,
            expires_at     INTEGER,
            revoked_at     INTEGER,
            revoked_by     TEXT,
            revoke_reason  TEXT
        )""",
        "CREATE INDEX IF NOT EXISTS idx_punishments_target ON punishments (target_uuid, type)",
        "CREATE INDEX IF NOT EXISTS idx_punishments_issuer ON punishments (issuer_uuid)",
        """
        CREATE TABLE IF NOT EXISTS proofs (
            id             INTEGER PRIMARY KEY AUTOINCREMENT,
            punishment_id  INTEGER NOT NULL REFERENCES punishments (id) ON DELETE CASCADE,
            url            TEXT NOT NULL,
            added_by       TEXT NOT NULL,
            added_at       INTEGER NOT NULL,
            UNIQUE (punishment_id, url)
        )""",
        """
        CREATE TABLE IF NOT EXISTS reports (
            id             INTEGER PRIMARY KEY AUTOINCREMENT,
            reporter_uuid  TEXT NOT NULL,
            reporter_name  TEXT NOT NULL,
            target_uuid    TEXT NOT NULL,
            target_name    TEXT NOT NULL,
            reason         TEXT NOT NULL,
            created_at     INTEGER NOT NULL,
            closed_at      INTEGER,
            closed_by      TEXT
        )""",
        "CREATE TABLE IF NOT EXISTS frozen (uuid TEXT PRIMARY KEY)",
        "CREATE INDEX IF NOT EXISTS idx_reports_open ON reports (closed_at)"
    };

    /** Database work that returns a value. */
    @FunctionalInterface
    public interface Query<T> {
        T run(Connection connection) throws SQLException;
    }

    private final Connection connection;
    private final ExecutorService executor =
            Executors.newSingleThreadExecutor(task -> new Thread(task, "PunishmentGUI-Database"));

    public Database(Path file) throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            for (String sql : SCHEMA) {
                statement.execute(sql);
            }
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    public <T> CompletableFuture<T> submit(Query<T> query) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return query.run(connection);
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        }, executor);
    }

    /** Like {@link #submit}, but either every statement is saved or none are. */
    public <T> CompletableFuture<T> submitTransaction(Query<T> query) {
        return submit(conn -> {
            conn.setAutoCommit(false);
            try {
                T result = query.run(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        });
    }

    /** Finishes queued writes, then closes the connection. */
    @Override
    public void close() throws SQLException {
        executor.shutdown();
        try {
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        connection.close();
    }
}
