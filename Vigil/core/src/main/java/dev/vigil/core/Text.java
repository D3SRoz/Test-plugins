package dev.vigil.core;

/** Formatting shared by alerts, commands and the /logs menu. */
public final class Text {
    private Text() {
    }

    /** Turns {@code &c} style codes into the ones the game reads. */
    public static String color(String text) {
        return text.replace('&', '\u00a7');
    }

    /** To three decimals. */
    public static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    public static String ago(long ms) {
        long seconds = Math.max(0, ms) / 1000;
        long minutes = seconds / 60;
        return seconds < 5 ? "just now" : minutes < 1 ? seconds + "s ago" : minutes < 60 ? minutes + "m ago"
                : minutes < 48 * 60 ? minutes / 60 + "h ago" : minutes / (24 * 60) + "d ago";
    }
}
