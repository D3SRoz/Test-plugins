package dev.d3sroz.punishment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.d3sroz.punishment.model.PunishmentDuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PunishmentDurationTest {

    @ParameterizedTest
    @CsvSource({
        "30m, 1800, 30m, 30 minutes",
        "1d12h, 129600, 1d12h, 1 day 12 hours",
        "2W, 1209600, 14d, 14 days",
        "1mo, 2592000, 30d, 30 days",
        "1 d 2 h, 93600, 1d2h, 1 day 2 hours",
        "1y, 31536000, 1y, 1 year"})
    void parsesAndFormats(String input, long seconds, String config, String display) {
        PunishmentDuration duration = PunishmentDuration.parse(input).orElseThrow();
        assertEquals(seconds, duration.seconds());
        assertEquals(config, duration.toConfigString());
        assertEquals(display, duration.toDisplayString());
        assertEquals(duration, PunishmentDuration.parse(config).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0d", "abc", "5", "-1d", "1x", "101y", "999999999y", "9999999999d", "1d banana"})
    void rejectsBadInput(String input) {
        assertTrue(PunishmentDuration.parse(input).isEmpty());
    }

    @Test
    void permanentSortsLast() {
        assertTrue(PunishmentDuration.PERMANENT.compareTo(PunishmentDuration.parse("100y").orElseThrow()) > 0);
        assertEquals(PunishmentDuration.PERMANENT, PunishmentDuration.parse("perm").orElseThrow());
    }
}
