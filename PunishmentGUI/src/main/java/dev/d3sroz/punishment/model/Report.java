package dev.d3sroz.punishment.model;

import java.time.Instant;
import java.util.UUID;

/** An open report that one player made about another. */
public record Report(long id, UUID reporterId, String reporterName, UUID targetId, String targetName,
                     String reason, Instant createdAt) {
}
