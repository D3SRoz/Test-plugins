package dev.vigil.core;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Owns the players and the settings. */
public final class Engine {
    final Platform platform;
    private volatile Settings settings;
    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();
    /** Size attribute of each online player, by entity id, for hitboxes. */
    private final Map<Integer, Double> scales = new ConcurrentHashMap<>();

    public Engine(Platform platform, Settings settings) {
        this.platform = platform;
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

    public String color(String text) {
        return text.replace('&', '\u00a7');
    }
}
