package dev.vigil.core.check;

import dev.vigil.core.Settings;
import dev.vigil.core.Text;
import dev.vigil.core.world.Environment;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** What one player has failed lately: the score, the alerts and the punishment. */
final class Violations {
    private final PlayerData data;
    private final Map<CheckType, Double> levels = new EnumMap<>(CheckType.class);
    private final Map<CheckType, Long> lastAlert = new EnumMap<>(CheckType.class);
    private long lastDecay = System.currentTimeMillis();
    private long cancelHitsUntil;
    private boolean punished;

    Violations(PlayerData data) {
        this.data = data;
    }

    void flag(CheckType type, double amount, String detail) {
        Settings s = data.settings();
        Environment e = data.env;
        if (!s.enabled(type) || e != null && e.bypass) {
            return;
        }
        long now = System.currentTimeMillis();
        double level;
        synchronized (levels) {
            Double old = levels.get(type);
            level = (old == null ? 0 : old) + amount;
            levels.put(type, level);
        }
        data.engine.log.record(data.uuid, data.name, type, detail, e == null ? -1 : e.ping, now);
        if (type.cancelsHits) {
            cancelHitsUntil = now + 1000;
        }
        if (type.setsBack) {
            data.setback.onFlag(e);
        }
        double score = score();
        Long last = lastAlert.get(type);
        if (last == null || now - last >= s.alertCooldownMs) {
            lastAlert.put(type, now);
            String message = Text.color(s.alertFormat)
                    .replace("%player%", data.name)
                    .replace("%check%", type.id)
                    .replace("%vl%", String.valueOf(Math.round(level)))
                    .replace("%detail%", detail)
                    .replace("%score%", String.valueOf(Math.round(score)));
            data.engine.platform.alert(message, data.name);
            if (s.logToConsole) {
                data.engine.platform.log(data.name + " failed " + type.id + " (" + detail + ") ping="
                        + (e == null ? -1 : e.ping) + " protocol=" + data.protocol + " score=" + Text.round(score));
            }
        }
        if (s.punish && !punished && score >= s.punishScore && differentChecks() >= s.punishMinChecks) {
            punished = true;
            data.engine.platform.log("Punishing " + data.name + ": " + data.summary());
            data.engine.platform.runCommand(s.punishCommand.replace("%player%", data.name));
        }
    }

    /** One check alone tops out at 60% of the punishment score: a single faulty check cannot punish anyone. */
    double score() {
        Settings s = data.settings();
        double total = 0;
        synchronized (levels) {
            for (Map.Entry<CheckType, Double> entry : levels.entrySet()) {
                double part = entry.getValue() * s.weight(entry.getKey());
                total += s.punishMinChecks > 1 ? Math.min(part, s.punishScore * 0.6) : part;
            }
        }
        return total;
    }

    private int differentChecks() {
        int count = 0;
        synchronized (levels) {
            for (double level : levels.values()) {
                if (level >= 1) {
                    count++;
                }
            }
        }
        return count;
    }

    void decay(long now) {
        if (now - lastDecay < 5000) {
            return;
        }
        double points = data.settings().decayPerMinute * (now - lastDecay) / 60000.0;
        lastDecay = now;
        synchronized (levels) {
            for (Map.Entry<CheckType, Double> entry : levels.entrySet()) {
                entry.setValue(Math.max(0, entry.getValue() - points / Math.max(0.1, data.settings().weight(entry.getKey()))));
            }
        }
        if (punished && score() < data.settings().punishScore / 2) {
            punished = false;
        }
    }

    double level(CheckType type) {
        synchronized (levels) {
            Double level = levels.get(type);
            return level == null ? 0 : level;
        }
    }

    boolean cancelsHits(long now) {
        return now < cancelHitsUntil;
    }

    /** Each check that currently counts against the player, for /vigil info. */
    List<String> list() {
        List<String> parts = new ArrayList<>();
        synchronized (levels) {
            for (Map.Entry<CheckType, Double> entry : levels.entrySet()) {
                if (entry.getValue() >= 0.5) {
                    parts.add(entry.getKey().id + " x" + Text.round(entry.getValue()));
                }
            }
        }
        return parts;
    }
}
