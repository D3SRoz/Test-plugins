package dev.d3sroz.punishment.model;

import java.time.Instant;

/** A link to evidence attached to a punishment. */
public record Proof(long id, String url, String addedBy, Instant addedAt) {
}
