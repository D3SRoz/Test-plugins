package dev.d3sroz.punishment.model;

import java.time.Instant;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** A punishment as stored in the database. {@code expiresAt} is null when it never expires. */
public record Punishment(
        long id,
        UUID targetId,
        String targetName,
        PunishmentType type,
        String reason,
        String issuerName,
        Instant createdAt,
        @Nullable Instant expiresAt,
        @Nullable Instant revokedAt,
        @Nullable String revokedBy,
        @Nullable String revokeReason) {

    public boolean isActive() {
        return type.isTimed()
                && revokedAt == null
                && (expiresAt == null || expiresAt.isAfter(Instant.now()));
    }

    public String status() {
        if (!type.isTimed()) {
            return "Issued";
        }
        if (revokedAt != null) {
            return "Lifted";
        }
        return isActive() ? "Active" : "Expired";
    }
}
