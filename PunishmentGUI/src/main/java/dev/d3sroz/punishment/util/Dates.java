package dev.d3sroz.punishment.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.jetbrains.annotations.Nullable;

/** Date formatting in the server's time zone. */
public final class Dates {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z").withZone(ZoneId.systemDefault());

    private Dates() {
    }

    public static String format(Instant instant) {
        return FORMAT.format(instant);
    }

    public static String formatExpiry(@Nullable Instant expiresAt) {
        return expiresAt == null ? "Never" : format(expiresAt);
    }
}
