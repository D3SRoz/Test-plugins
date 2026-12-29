package dev.vigil.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Owns the players and the settings. */
public final class Engine {
    final Platform platform;
    final FlagLog log;
    private volatile Settings settings;
    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();
    /** Size attribute of each online player, by entity id, for hitboxes. */
    private final Map<Integer, Double> scales = new ConcurrentHashMap<>();

    Engine(Platform platform, Settings settings) {
        this(platform, settings, FlagLog.inMemory());
    }

    public Engine(Platform platform, Settings settings, FlagLog log) {
        this.platform = platform;
        this.log = log;
        this.settings = settings;
    }

    public Settings settings() {
        return settings;
    }

    public void settings(Settings settings) {
        this.settings = settings;
    }

    /** Null for Bedrock players joining through Floodgate: their client moves by different rules. */
    public PlayerData player(UUID uuid, String name, int protocol) {
        if (uuid == null || uuid.getMostSignificantBits() == 0) {
            return null;
        }
        PlayerData data = players.computeIfAbsent(uuid, id -> new PlayerData(this, id, name, protocol));
        if (name != null) {
            data.name = name;
        }
        return data;
    }

    public PlayerData find(UUID uuid) {
        return players.get(uuid);
    }

    public void remove(UUID uuid) {
        PlayerData data = uuid == null ? null : players.remove(uuid);
        if (data != null && data.env != null) {
            scales.remove(data.env.entityId);
        }
    }

    /** Called once per server tick for each player, on the thread that owns them. */
    public void update(UUID uuid, Environment snapshot) {
        PlayerData data = players.get(uuid);
        if (data != null) {
            scales.put(snapshot.entityId, snapshot.scale);
            data.updateEnvironment(snapshot);
        }
    }

    double scaleOf(int entityId) {
        Double scale = scales.get(entityId);
        return scale == null ? 1 : scale;
    }

    /** One line about a player for /vigil info. */
    public String describe(UUID uuid) {
        PlayerData data = players.get(uuid);
        return data == null ? "not tracked" : data.summary();
    }

    /** Every check a player has ever failed, for /logs. The player may be offline. */
    public List<String> logs(String name) {
        UUID uuid = whoIs(name);
        name = nameOf(uuid, name);
        List<FlagLog.Entry> entries = log.of(uuid);
        List<String> lines = new ArrayList<>();
        if (entries.isEmpty()) {
            lines.add("&f" + name + " &7has not failed any checks");
        } else {
            long total = 0;
            for (FlagLog.Entry entry : entries) {
                total += entry.count;
            }
            lines.add("&f" + name + " &7failed &f" + entries.size() + (entries.size() == 1 ? " check" : " checks")
                    + "&7, &f" + total + (total == 1 ? " flag" : " flags") + " &7in total");
            long now = System.currentTimeMillis();
            for (FlagLog.Entry entry : entries) {
                lines.add("&c" + entry.type.id + " &fx" + entry.count + " &8- &7" + entry.type.description
                        + " &8(&7" + ago(now - entry.last) + ": " + entry.detail + "&8)");
            }
        }
        lines.replaceAll(this::color);
        return lines;
    }

    /** The /logs menu, or null if the player never failed a check. */
    public LogMenu logMenu(String name) {
        UUID uuid = whoIs(name);
        List<FlagLog.Entry> entries = log.of(uuid);
        if (entries.isEmpty()) {
            return null;
        }
        PlayerData data = players.get(uuid);
        return new LogMenu(uuid, nameOf(uuid, name), data == null ? new ArrayList<>() : data.status(), entries, settings,
                System.currentTimeMillis());
    }

    /** Whoever has the name now comes before whoever had it when they were flagged. Null if it is unknown. */
    private UUID whoIs(String name) {
        for (PlayerData data : players.values()) {
            if (name.equalsIgnoreCase(data.name)) {
                return data.uuid;
            }
        }
        return log.find(name);
    }

    private String nameOf(UUID uuid, String fallback) {
        PlayerData data = uuid == null ? null : players.get(uuid);
        String name = data == null ? log.name(uuid) : data.name;
        return name == null ? fallback : name;
    }

    static String ago(long ms) {
        long seconds = Math.max(0, ms) / 1000;
        long minutes = seconds / 60;
        return seconds < 5 ? "just now" : minutes < 1 ? seconds + "s ago" : minutes < 60 ? minutes + "m ago"
                : minutes < 48 * 60 ? minutes / 60 + "h ago" : minutes / (24 * 60) + "d ago";
    }

    public String color(String text) {
        return text.replace('&', '\u00a7');
    }
}
