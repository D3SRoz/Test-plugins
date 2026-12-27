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
        List<String> allowedProofHosts,
        Set<String> mutedCommands,
        boolean notifyAltsOnJoin,
        boolean ignoreLocalAddresses) {

    public static Settings load(FileConfiguration config, Logger logger) {
        Set<PunishmentType> proofRequiredFor = EnumSet.noneOf(PunishmentType.class);
        for (String name : config.getStringList("proof.required-for")) {
            try {
                proofRequiredFor.add(PunishmentType.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                logger.warning("Unknown punishment type in proof.required-for: " + name);
            }
        }

        return new Settings(
                proofRequiredFor,
                lowerCase(config.getStringList("proof.allowed-hosts")),
                new HashSet<>(lowerCase(config.getStringList("mute.blocked-commands"))),
                config.getBoolean("alts.notify-on-join"),
                config.getBoolean("alts.ignore-local-addresses"));
    }

    private static List<String> lowerCase(List<String> values) {
        return values.stream().map(value -> value.toLowerCase(Locale.ROOT)).toList();
    }
}
