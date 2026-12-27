package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.model.PunishmentDuration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What was typed after the player's name in /ban, /mute, /kick or /warn.
 *
 * @param duration  the leading duration, if one was typed
 * @param reason    the remaining words, possibly empty
 * @param links     proof links found among the words, not checked yet
 * @param announced whether {@code -p} (public) was typed
 */
record PunishArguments(Optional<PunishmentDuration> duration, String reason, List<String> links, boolean announced) {

    private static final String PUBLIC_FLAG = "-p";

    static PunishArguments parse(List<String> words, boolean timed) {
        List<String> reason = new ArrayList<>();
        List<String> links = new ArrayList<>();
        boolean announced = false;
        for (String word : words) {
            if (word.equalsIgnoreCase(PUBLIC_FLAG)) {
                announced = true;
            } else if (word.regionMatches(true, 0, "http://", 0, 7) || word.regionMatches(true, 0, "https://", 0, 8)) {
                links.add(word);
            } else {
                reason.add(word);
            }
        }
        Optional<PunishmentDuration> duration = timed && !reason.isEmpty()
                ? PunishmentDuration.parse(reason.getFirst())
                : Optional.empty();
        if (duration.isPresent()) {
            reason.removeFirst();
        }
        return new PunishArguments(duration, String.join(" ", reason), links, announced);
    }
}
