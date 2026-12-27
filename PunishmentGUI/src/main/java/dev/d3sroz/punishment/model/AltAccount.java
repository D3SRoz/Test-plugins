package dev.d3sroz.punishment.model;

import java.time.Instant;
import java.util.UUID;

/**
 * An account that has shared a connection with another player.
 * Deliberately has no address field, so menus and messages have nothing to leak.
 */
public record AltAccount(UUID uuid, String name, Instant lastSeen, boolean exempt, boolean banned, boolean muted) {
}
