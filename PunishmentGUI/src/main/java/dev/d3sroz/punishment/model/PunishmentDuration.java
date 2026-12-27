package dev.d3sroz.punishment.model;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How long a ban or mute lasts. Permanent sorts after every other duration.
 *
 * @param seconds length in seconds, or {@link Long#MAX_VALUE} for permanent
 */
public record PunishmentDuration(long seconds) implements Comparable<PunishmentDuration> {

    public static final PunishmentDuration PERMANENT = new PunishmentDuration(Long.MAX_VALUE);

    private static final long MINUTE = 60;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    private static final long YEAR = 365 * DAY;
    private static final long MAX_SECONDS = 100 * YEAR;

    private static final Pattern FORMAT = Pattern.compile("(?:\\d{1,9}(?:mo|[smhdwy]))+");
    private static final Pattern PART = Pattern.compile("(\\d{1,9})(mo|[smhdwy])");

    private static final long[] UNIT_SECONDS = {YEAR, DAY, HOUR, MINUTE, 1};
    private static final String[] UNIT_SUFFIXES = {"y", "d", "h", "m", "s"};
    private static final String[] UNIT_NAMES = {"year", "day", "hour", "minute", "second"};

    public PunishmentDuration {
        if (seconds <= 0) {
            throw new IllegalArgumentException("Duration must be positive");
        }
    }

    /** Parses input such as {@code 30m}, {@code 1d12h}, {@code 2w} or {@code permanent}. */
    public static Optional<PunishmentDuration> parse(String input) {
        String text = input.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (text.equals("permanent") || text.equals("perm")) {
            return Optional.of(PERMANENT);
        }
        if (text.length() > 60 || !FORMAT.matcher(text).matches()) {
            return Optional.empty();
        }
        long total = 0;
        Matcher part = PART.matcher(text);
        while (part.find()) {
            total += Long.parseLong(part.group(1)) * secondsPer(part.group(2));
        }
        return total > 0 && total <= MAX_SECONDS
                ? Optional.of(new PunishmentDuration(total))
                : Optional.empty();
    }

    private static long secondsPer(String unit) {
        return switch (unit) {
            case "s" -> 1;
            case "m" -> MINUTE;
            case "h" -> HOUR;
            case "d" -> DAY;
            case "w" -> 7 * DAY;
            case "mo" -> 30 * DAY;
            case "y" -> YEAR;
            default -> throw new IllegalArgumentException("Unknown unit " + unit);
        };
    }

    public boolean isPermanent() {
        return seconds == Long.MAX_VALUE;
    }

    /** Compact form that {@link #parse} accepts, used in durations.yml. */
    public String toConfigString() {
        if (isPermanent()) {
            return "permanent";
        }
        StringBuilder out = new StringBuilder();
        long left = seconds;
        for (int i = 0; i < UNIT_SECONDS.length; i++) {
            long count = left / UNIT_SECONDS[i];
            left %= UNIT_SECONDS[i];
            if (count > 0) {
                out.append(count).append(UNIT_SUFFIXES[i]);
            }
        }
        return out.toString();
    }

    /** Human readable form, e.g. {@code 1 day 12 hours}. */
    public String toDisplayString() {
        if (isPermanent()) {
            return "Permanent";
        }
        StringBuilder out = new StringBuilder();
        long left = seconds;
        for (int i = 0; i < UNIT_SECONDS.length; i++) {
            long count = left / UNIT_SECONDS[i];
            left %= UNIT_SECONDS[i];
            if (count > 0) {
                out.append(out.isEmpty() ? "" : " ")
                        .append(count).append(' ').append(UNIT_NAMES[i]).append(count == 1 ? "" : "s");
            }
        }
        return out.toString();
    }

    @Override
    public int compareTo(PunishmentDuration other) {
        return Long.compare(seconds, other.seconds);
    }
}
