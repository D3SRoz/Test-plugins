package dev.d3sroz.punishment.model;

import java.util.UUID;

/**
 * A player known to the plugin.
 *
 * @param exempt whether they had the exempt permission when they last joined
 */
public record PlayerRecord(UUID uuid, String name, boolean exempt) {
}
