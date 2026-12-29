package dev.d3sroz.punishment.config;

import dev.d3sroz.punishment.model.PunishmentType;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.configuration.file.FileConfiguration;

/** Snapshot of config.yml. */
public record Settings(
        Set<PunishmentType> proofRequiredFor,
        Set<PunishmentType> announcedTypes,
        List<String> allowedProofHosts,
        Set<String> mutedCommands,
        List<String> reportReasons,
        int reportCooldownSeconds,
        boolean notifyAltsOnJoin,
        boolean ignoreLocalAddresses,
        boolean disableEssentialsPunishments,
        Set<String> frozenCommands,
        boolean modModeReturns) {

    public static Settings load(FileConfiguration config, Logger logger) {
        return new Settings(
                readTypes(config, "proof.required-for", logger),
                readTypes(config, "announce.by-default", logger),
                lowerCase(config.getStringList("proof.allowed-hosts")),
                new HashSet<>(lowerCase(config.getStringList("mute.blocked-commands"))),
                List.copyOf(config.getStringList("report.reasons")),
                config.getInt("report.cooldown-seconds"),
                config.getBoolean("alts.notify-on-join"),
                config.getBoolean("alts.ignore-local-addresses"),
                config.getBoolean("essentials.disable-punishments"),
                new HashSet<>(lowerCase(config.getStringList("freeze.allowed-commands"))),
                config.getBoolean("mod-mode.return-on-leave"));
    }

    private static Set<PunishmentType> readTypes(FileConfiguration config, String path, Logger logger) {
        Set<PunishmentType> types = EnumSet.noneOf(PunishmentType.class);
        for (String name : config.getStringList(path)) {
            try {
                types.add(PunishmentType.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                logger.warning("Unknown punishment type in " + path + ": " + name);
            }
        }
        return types;
    }

    private static List<String> lowerCase(List<String> values) {
        return values.stream().map(value -> value.toLowerCase(Locale.ROOT)).toList();
    }
}
