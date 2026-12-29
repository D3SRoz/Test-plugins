package dev.vigil.core;

import dev.vigil.core.check.CheckType;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** One plain properties file, so the core needs no YAML library. */
public final class Settings {
    public double maxReach = 3.0;
    public double reachTolerance = 0.03;
    public int maxCps = 22;
    public boolean cancelHits = true;
    public boolean setbacks = true;
    public boolean punish = false;
    public double punishScore = 100;
    public int punishMinChecks = 2;
    public String punishCommand = "kick %player% Unfair advantage";
    public double decayPerMinute = 12;
    public long alertCooldownMs = 1500;
    public boolean logToConsole = true;
    public String[] blockedBrands = {"wurst", "meteor", "aristois", "liquidbounce", "impact", "sigma", "future"};
    /** The default until 1.0.0's /logs menu. Every server's file holds a copy, so it has to be recognised there. */
    private static final String OLD_ALERT_FORMAT =
            "&c&lVigil &8> &f%player% &7failed &f%check% &7x%vl% &8(&7%detail%&8) &7score &f%score%";
    public String alertFormat = "&c&lVigil &8> &f%player% &7failed &f%check% &8(&7%detail%&8) &7score &f%score%";
    /** Staff are told when somebody mines one of these. */
    public Set<String> alertOres = new LinkedHashSet<>(Arrays.asList("diamond_ore", "ancient_debris"));
    private final Set<CheckType> disabled = EnumSet.noneOf(CheckType.class);
    private final Map<CheckType, Double> weights = new EnumMap<>(CheckType.class);

    public boolean enabled(CheckType type) {
        return !disabled.contains(type);
    }

    public double weight(CheckType type) {
        Double weight = weights.get(type);
        return weight == null ? type.weight : weight;
    }

    public void disable(CheckType type) {
        disabled.add(type);
    }

    public static Settings load(Path file) throws IOException {
        if (!Files.exists(file)) {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                out.write(defaultFile());
            }
        }
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(in);
        }
        return parse(p);
    }

    static Settings parse(Properties p) {
        Settings s = new Settings();
        s.maxReach = number(p, "reach.max", s.maxReach);
        s.reachTolerance = number(p, "reach.tolerance", s.reachTolerance);
        s.maxCps = (int) number(p, "autoclicker.max-cps", s.maxCps);
        s.cancelHits = flag(p, "mitigation.cancel-hits", s.cancelHits);
        s.setbacks = flag(p, "mitigation.setbacks", s.setbacks);
        s.punish = flag(p, "punish.enabled", s.punish);
        s.punishScore = number(p, "punish.score", s.punishScore);
        s.punishMinChecks = (int) number(p, "punish.min-different-checks", s.punishMinChecks);
        s.punishCommand = p.getProperty("punish.command", s.punishCommand).trim();
        s.decayPerMinute = number(p, "score.decay-per-minute", s.decayPerMinute);
        s.alertCooldownMs = (long) number(p, "alerts.cooldown-ms", s.alertCooldownMs);
        s.logToConsole = flag(p, "alerts.console", s.logToConsole);
        String format = p.getProperty("alerts.format", s.alertFormat);
        if (!format.trim().equals(OLD_ALERT_FORMAT)) {
            s.alertFormat = format;
        }
        String brands = p.getProperty("brands.flagged");
        if (brands != null) {
            s.blockedBrands = brands.trim().isEmpty() ? new String[0] : brands.trim().toLowerCase().split("\\s*,\\s*");
        }
        String ores = p.getProperty("alerts.ores");
        if (ores != null) {
            s.alertOres = new LinkedHashSet<>(Arrays.asList(ores.trim().toLowerCase(Locale.ROOT).split("\\s*,\\s*")));
        }
        for (CheckType type : CheckType.values()) {
            if (!flag(p, "check." + type.id + ".enabled", flag(p, "check." + type.oldId() + ".enabled", true))) {
                s.disabled.add(type);
            }
            s.weights.put(type, number(p, "check." + type.id + ".weight",
                    number(p, "check." + type.oldId() + ".weight", type.weight)));
        }
        return s;
    }

    private static double number(Properties p, String key, double fallback) {
        String raw = p.getProperty(key);
        if (raw == null) {
            return fallback;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            return Double.isNaN(value) || Double.isInfinite(value) ? fallback : value;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean flag(Properties p, String key, boolean fallback) {
        String raw = p.getProperty(key);
        return raw == null ? fallback : Boolean.parseBoolean(raw.trim());
    }

    static String defaultFile() {
        Settings d = new Settings();
        StringBuilder b = new StringBuilder();
        b.append("# Vigil configuration. Apply changes with /vigil reload\n\n");
        b.append("# Largest legal hit distance in blocks. 1.20.5+ reach attributes are respected on top of this.\n");
        b.append("reach.max=").append(d.maxReach).append('\n');
        b.append("reach.tolerance=").append(d.reachTolerance).append("\n\n");
        b.append("autoclicker.max-cps=").append(d.maxCps).append("\n\n");
        b.append("# cancel-hits: drop a flagged player's hits for one second. setbacks: teleport movement cheats back.\n");
        b.append("mitigation.cancel-hits=").append(d.cancelHits).append('\n');
        b.append("mitigation.setbacks=").append(d.setbacks).append("\n\n");
        b.append("# OFF by default: watch the alerts on your own server first, then turn this on.\n");
        b.append("# Runs once the score is reached AND that many different checks have fired.\n");
        b.append("punish.enabled=").append(d.punish).append('\n');
        b.append("punish.score=").append(d.punishScore).append('\n');
        b.append("punish.min-different-checks=").append(d.punishMinChecks).append('\n');
        b.append("punish.command=").append(d.punishCommand).append("\n\n");
        b.append("score.decay-per-minute=").append(d.decayPerMinute).append('\n');
        b.append("alerts.cooldown-ms=").append(d.alertCooldownMs).append('\n');
        b.append("alerts.console=").append(d.logToConsole).append('\n');
        b.append("alerts.format=").append(d.alertFormat).append('\n');
        b.append("# Tells staff when a player mines one of these, such as emerald_ore. Leave it empty for none.\n");
        b.append("alerts.ores=").append(String.join(", ", d.alertOres)).append("\n\n");
        b.append("# Client brands to report. Easy to fake, so this only catches careless cheaters.\n");
        b.append("brands.flagged=").append(String.join(",", d.blockedBrands)).append("\n\n");
        for (CheckType type : CheckType.values()) {
            b.append("# ").append(type.description).append('\n');
            b.append("check.").append(type.id).append(".enabled=true\n");
            b.append("check.").append(type.id).append(".weight=").append(type.weight).append('\n');
        }
        return b.toString();
    }
}
