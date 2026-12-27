package dev.d3sroz.punishment.config;

import org.bukkit.plugin.java.JavaPlugin;

/** All of the plugin's files, reloaded together. */
public final class Configuration {

    private final JavaPlugin plugin;
    private final Messages messages;
    private final DurationPresets durations;
    private final ReasonPresets reasons;
    private volatile Settings settings;

    public Configuration(JavaPlugin plugin) {
        this.plugin = plugin;
        this.messages = new Messages(plugin);
        this.durations = new DurationPresets(plugin);
        this.reasons = new ReasonPresets(plugin);
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        settings = Settings.load(plugin.getConfig(), plugin.getLogger());
        messages.reload();
        durations.reload();
        reasons.reload();
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public DurationPresets durations() {
        return durations;
    }

    public ReasonPresets reasons() {
        return reasons;
    }
}
