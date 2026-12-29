package dev.vigil.core;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Counts the ores one player mines, so staff get one alert for a vein instead of one for each block. */
final class OreAlerts {
    /** A vein counts as finished after this long without another ore from the list. */
    private static final long QUIET_MS = 4000;
    /** In a place full of ore, staff hear about it this often. */
    private static final long LONGEST_MS = 30_000;

    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private long first, last;

    /** Deepslate ores count as the plain kind. */
    static String plainName(String block) {
        String name = block.toLowerCase(Locale.ROOT);
        return name.startsWith("deepslate_") ? name.substring("deepslate_".length())
                : name.startsWith("glowing_") ? name.substring("glowing_".length()) : name;
    }

    synchronized void mined(String ore, long now) {
        if (counts.isEmpty()) {
            first = now;
        }
        last = now;
        counts.merge(ore, 1, Integer::sum);
    }

    /** What to tell staff, such as "4x diamond ore", or null while there is nothing or more may follow. */
    synchronized String finished(long now, boolean leaving) {
        if (counts.isEmpty() || !leaving && now - last < QUIET_MS && now - first < LONGEST_MS) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> ore : counts.entrySet()) {
            out.append(out.length() == 0 ? "" : ", ").append(ore.getValue()).append("x ")
                    .append(ore.getKey().replace('_', ' '));
        }
        counts.clear();
        return out.toString();
    }
}
