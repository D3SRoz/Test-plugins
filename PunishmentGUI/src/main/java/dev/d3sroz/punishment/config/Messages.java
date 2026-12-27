package dev.d3sroz.punishment.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Texts from messages.yml. Keys missing from the file fall back to the bundled defaults. */
public final class Messages {

    private static final String FILE_NAME = "messages.yml";

    private final JavaPlugin plugin;
    private YamlConfiguration texts = new YamlConfiguration();

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.exists()) {
            plugin.saveResource(FILE_NAME, false);
        }
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        try (Reader defaults = new InputStreamReader(
                Objects.requireNonNull(plugin.getResource(FILE_NAME)), StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(defaults));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the bundled " + FILE_NAME, e);
        }
        texts = loaded;
    }

    /** Placeholder whose value is shown literally, so players cannot inject formatting. */
    public static TagResolver value(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    public Component get(String key, TagResolver... values) {
        // getString(key, fallback) would skip the bundled defaults, so the fallback is applied by hand.
        String text = texts.getString(key);
        return MiniMessage.miniMessage().deserialize(text == null ? key : text, values);
    }

    /** Sends a message with the chat prefix. */
    public void send(Audience audience, String key, TagResolver... values) {
        audience.sendMessage(get("prefix").append(get(key, values)));
    }
}
