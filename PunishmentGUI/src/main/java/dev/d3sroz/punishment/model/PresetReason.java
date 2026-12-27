package dev.d3sroz.punishment.model;

import org.jetbrains.annotations.Nullable;

/**
 * A reason offered in the punishment menu.
 *
 * @param duration how long it always lasts, or null to let staff choose
 */
public record PresetReason(String text, @Nullable PunishmentDuration duration) {

    public PresetReason withText(String newText) {
        return new PresetReason(newText, duration);
    }

    public PresetReason withDuration(@Nullable PunishmentDuration newDuration) {
        return new PresetReason(text, newDuration);
    }
}
