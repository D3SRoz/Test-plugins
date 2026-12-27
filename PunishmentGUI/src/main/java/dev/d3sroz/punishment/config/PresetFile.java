package dev.d3sroz.punishment.config;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** A YAML file that the in-game editor writes to. */
final class PresetFile {

    private final JavaPlugin plugin;
    private final String name;
    private final List<String> header;
    private final File file;

    PresetFile(JavaPlugin plugin, String name, List<String> header) {
        this.plugin = plugin;
        this.name = name;
        this.header = header;
        this.file = new File(plugin.getDataFolder(), name);
    }

    boolean exists() {
        return file.exists();
    }

    /** Reads the file, creating it from the bundled defaults if needed. A broken file is set aside, not overwritten. */
    YamlConfiguration read() {
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE,
                    name + " is not valid. Using the defaults; your file was kept as " + name + ".broken", e);
            try {
                Files.move(file.toPath(), new File(plugin.getDataFolder(), name + ".broken").toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                plugin.saveResource(name, false);
                yaml = YamlConfiguration.loadConfiguration(file);
            } catch (IOException moveError) {
                plugin.getLogger().log(Level.SEVERE, "Could not set the broken file aside", moveError);
            }
        }
        return yaml;
    }

    /** Returns false, after logging why, if the file could not be written. */
    boolean write(YamlConfiguration yaml) {
        yaml.options().setHeader(header);
        try {
            yaml.save(file);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + name, e);
            return false;
        }
    }
}
