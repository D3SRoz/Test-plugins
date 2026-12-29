package dev.vigil.core;

import dev.vigil.core.check.PlayerData;
import dev.vigil.core.log.FlagLog;
import dev.vigil.core.log.LogMenu;
import dev.vigil.core.log.LogText;
import dev.vigil.core.world.Environment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Owns the players and the settings. */
public final class Engine {
    public final Platform platform;
    public final FlagLog log;
    private volatile Settings settings;
    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();
    private final Map<UUID, OreAlerts> ores = new ConcurrentHashMap<>();
    /** Size attribute of each online player, by entity id, for hitboxes. */
    private final Map<Integer, Double> scales = new ConcurrentHashMap<>();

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
        if (data != null) {
            tellOres(data, true);
            ores.remove(uuid);
        }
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
            tellOres(data, false);
        }
    }

    /** Call for every block a survival player breaks, by its Bukkit name. */
    public void mined(UUID uuid, String block) {
        String ore = OreAlerts.plainName(block);
        PlayerData data = players.get(uuid);
        if (settings.alertOres.contains(ore) && data != null && (data.env == null || !data.env.bypass)) {
            ores.computeIfAbsent(uuid, id -> new OreAlerts()).mined(ore, System.currentTimeMillis());
        }
    }

    private void tellOres(PlayerData data, boolean leaving) {
        OreAlerts mined = ores.get(data.uuid);
        String what = mined == null ? null : mined.finished(System.currentTimeMillis(), leaving);
        if (what != null) {
            platform.alert(Text.color("&c&lVigil &8> &f" + data.name + " &7mined &b" + what), data.name);
            if (settings.logToConsole) {
                platform.log(data.name + " mined " + what);
            }
        }
    }

    /** 1 unless a plugin or attribute has resized the player. */
    public double scaleOf(int entityId) {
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
        return LogText.of(log, uuid, nameOf(uuid, name), System.currentTimeMillis());
    }

    /** The /logs menu, or null if the player never failed a check. */
    public LogMenu logMenu(String name) {
        UUID uuid = whoIs(name);
        PlayerData data = uuid == null ? null : players.get(uuid);
        return LogMenu.of(log, uuid, nameOf(uuid, name), data == null ? new ArrayList<>() : data.status(), settings,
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
}
