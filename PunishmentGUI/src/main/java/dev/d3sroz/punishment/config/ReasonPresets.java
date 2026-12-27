package dev.d3sroz.punishment.config;

import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** The reasons offered in the menu, in the order they were added, stored in reasons.yml. Main thread only. */
public final class ReasonPresets {

    private static final String FILE_NAME = "reasons.yml";
    private static final String OLD_CONFIG_SECTION = "reasons";
    private static final List<String> HEADER = List.of(
            "Edit these in game with /punisheditor. Hand edits need /punisheditor reload.",
            "A ban or mute reason without a duration lets staff choose one from the list.",
            "Use durations: [7d, 30d, permanent] to punish repeat offences for longer.");

    private final JavaPlugin plugin;
    private final PresetFile file;
    private final Map<PunishmentType, List<PresetReason>> presets = new EnumMap<>(PunishmentType.class);

    public ReasonPresets(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new PresetFile(plugin, FILE_NAME, HEADER);
    }

    public void reload() {
        if (!file.exists() && plugin.getConfig().isConfigurationSection(OLD_CONFIG_SECTION)) {
            importFromConfig();
            return;
        }
        YamlConfiguration yaml = file.read();
        for (PunishmentType type : PunishmentType.values()) {
            List<PresetReason> reasons = new ArrayList<>();
            for (Map<?, ?> entry : yaml.getMapList(type.name())) {
                if (entry.get("reason") == null) {
                    plugin.getLogger().warning("Ignoring an entry without a reason in " + FILE_NAME);
                } else {
                    String text = String.valueOf(entry.get("reason"));
                    reasons.add(new PresetReason(text, readDurations(type, text, entry)));
                }
            }
            presets.put(type, reasons);
        }
    }

    public List<PresetReason> get(PunishmentType type) {
        return List.copyOf(presets.get(type));
    }

    /** Whether a reason with this text exists. Offences are counted by text, so it must be unique. */
    public boolean contains(PunishmentType type, String text) {
        return find(type, text).isPresent();
    }

    public Optional<PresetReason> find(PunishmentType type, String text) {
        return presets.get(type).stream().filter(reason -> reason.text().equalsIgnoreCase(text)).findFirst();
    }

    /** Adds a reason. Returns false, changing nothing, if the file could not be saved. */
    public boolean add(PunishmentType type, PresetReason reason) {
        List<PresetReason> updated = new ArrayList<>(presets.get(type));
        updated.add(reason);
        return replaceAll(type, updated);
    }

    /** Removes a reason. Returns false, changing nothing, if the file could not be saved. */
    public boolean remove(PunishmentType type, PresetReason reason) {
        List<PresetReason> updated = new ArrayList<>(presets.get(type));
        updated.remove(reason);
        return replaceAll(type, updated);
    }

    /** Swaps a reason in place. Returns false, changing nothing, if the file could not be saved. */
    public boolean change(PunishmentType type, PresetReason from, PresetReason to) {
        List<PresetReason> updated = new ArrayList<>(presets.get(type));
        int index = updated.indexOf(from);
        if (index >= 0) {
            updated.set(index, to);
        } else {
            updated.add(to); // Another admin removed it meanwhile.
        }
        return replaceAll(type, updated);
    }

    private boolean replaceAll(PunishmentType type, List<PresetReason> updated) {
        List<PresetReason> previous = presets.put(type, updated);
        if (save()) {
            return true;
        }
        presets.put(type, previous);
        return false;
    }

    private boolean save() {
        YamlConfiguration yaml = new YamlConfiguration();
        presets.forEach((type, reasons) -> yaml.set(type.name(), reasons.stream().map(reason -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("reason", reason.text());
            List<String> durations = reason.durations().stream().map(PunishmentDuration::toConfigString).toList();
            if (durations.size() == 1) {
                entry.put("duration", durations.getFirst());
            } else if (durations.size() > 1) {
                entry.put("durations", durations);
            }
            return entry;
        }).toList()));
        return file.write(yaml);
    }

    /** Accepts one "duration", or a list of "durations" for repeat offences. */
    private List<PunishmentDuration> readDurations(PunishmentType type, String reason, Map<?, ?> entry) {
        if (!type.isTimed()) {
            return List.of();
        }
        Object value = entry.get("durations") != null ? entry.get("durations") : entry.get("duration");
        List<?> texts = value instanceof List<?> list ? list : value == null ? List.of() : List.of(value);
        List<PunishmentDuration> durations = new ArrayList<>();
        for (Object text : texts) {
            PunishmentDuration.parse(String.valueOf(text)).ifPresentOrElse(durations::add,
                    () -> plugin.getLogger().warning("Ignoring invalid duration for \"" + reason + "\" in "
                            + FILE_NAME + ": " + text));
        }
        return durations;
    }

    /** Version 1.0 kept plain reasons in config.yml. */
    private void importFromConfig() {
        for (PunishmentType type : PunishmentType.values()) {
            presets.put(type, new ArrayList<>(plugin.getConfig()
                    .getStringList(OLD_CONFIG_SECTION + "." + type.name()).stream()
                    .map(text -> new PresetReason(text, List.of()))
                    .toList()));
        }
        save();
    }
}
