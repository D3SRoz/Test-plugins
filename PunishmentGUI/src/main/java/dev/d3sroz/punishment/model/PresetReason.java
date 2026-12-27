package dev.d3sroz.punishment.model;

import java.util.List;

/**
 * A reason offered in the punishment menu.
 *
 * @param durations how long each offence lasts, first offence first. Later offences repeat the last
 *                  one. Empty lets staff choose every time.
 */
public record PresetReason(String text, List<PunishmentDuration> durations) {

    public PresetReason {
        durations = List.copyOf(durations);
    }

    public boolean hasDuration() {
        return !durations.isEmpty();
    }

    /** The duration for someone punished {@code earlierOffences} times for this before. */
    public PunishmentDuration durationAfter(int earlierOffences) {
        return durations.get(Math.min(earlierOffences, durations.size() - 1));
    }

    public PresetReason withText(String newText) {
        return new PresetReason(newText, durations);
    }

    public PresetReason withDurations(List<PunishmentDuration> newDurations) {
        return new PresetReason(text, newDurations);
    }
}
