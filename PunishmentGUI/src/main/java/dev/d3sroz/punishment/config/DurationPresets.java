package dev.d3sroz.punishment.config;

import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** The ban and mute durations offered in the menu, stored in durations.yml. Main thread only. */
public final class DurationPresets {

    private static final String FILE_NAME = "durations.yml";
    private static final List<String> HEADER = List.of(
            "Edit these in game with /punisheditor. Hand edits need /punisheditor reload.",
            "Units: s, m, h, d, w, mo (30 days), y (365 days), or \"permanent\".");

    private final JavaPlugin plugin;
    private final PresetFile file;
    private final Map<PunishmentType, SortedSet<PunishmentDuration>> presets = new EnumMap<>(PunishmentType.class);

    public DurationPresets(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new PresetFile(plugin, FILE_NAME, HEADER);
    }

    public void reload() {
        YamlConfiguration yaml = file.read();
        for (PunishmentType type : timedTypes()) {
            SortedSet<PunishmentDuration> durations = new TreeSet<>();
            for (String text : yaml.getStringList(type.name())) {
                PunishmentDuration.parse(text).ifPresentOrElse(durations::add,
                        () -> plugin.getLogger().warning("Ignoring invalid duration in " + FILE_NAME + ": " + text));
            }
            presets.put(type, durations);
        }
    }

    /** Durations for a type, shortest first. */
    public List<PunishmentDuration> get(PunishmentType type) {
        return List.copyOf(presets.get(type));
    }

    public boolean contains(PunishmentType type, PunishmentDuration duration) {
        return presets.get(type).contains(duration);
    }

    /** Adds a duration. Returns false, changing nothing, if the file could not be saved. */
    public boolean add(PunishmentType type, PunishmentDuration duration) {
        SortedSet<PunishmentDuration> updated = new TreeSet<>(presets.get(type));
        updated.add(duration);
        return replaceAll(type, updated);
    }

    /** Removes a duration. Returns false, changing nothing, if the file could not be saved. */
    public boolean remove(PunishmentType type, PunishmentDuration duration) {
        SortedSet<PunishmentDuration> updated = new TreeSet<>(presets.get(type));
        updated.remove(duration);
        return replaceAll(type, updated);
    }

    /** Swaps one duration for another. Returns false, changing nothing, if the file could not be saved. */
    public boolean change(PunishmentType type, PunishmentDuration from, PunishmentDuration to) {
        SortedSet<PunishmentDuration> updated = new TreeSet<>(presets.get(type));
        updated.remove(from);
        updated.add(to);
        return replaceAll(type, updated);
    }

    private boolean replaceAll(PunishmentType type, SortedSet<PunishmentDuration> updated) {
        SortedSet<PunishmentDuration> previous = presets.put(type, updated);
        if (save()) {
            return true;
        }
        presets.put(type, previous);
        return false;
    }

    private boolean save() {
        YamlConfiguration yaml = new YamlConfiguration();
        presets.forEach((type, durations) ->
                yaml.set(type.name(), durations.stream().map(PunishmentDuration::toConfigString).toList()));
        return file.write(yaml);
    }

    private static List<PunishmentType> timedTypes() {
        return Arrays.stream(PunishmentType.values()).filter(PunishmentType::isTimed).toList();
    }
}
