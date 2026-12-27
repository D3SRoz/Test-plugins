package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.model.PunishmentDuration;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.service.ProofService;
import dev.d3sroz.punishment.service.PunishmentService;
import dev.d3sroz.punishment.service.TargetResolver;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.util.StringUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Issues one kind of punishment without opening a menu. Used by /ban, /tempban, /mute, /tempmute, /kick and /warn. */
public final class IssueCommand implements TabExecutor {

    static final String NO_REASON = "No reason given";

    private final TargetResolver targets;
    private final PunishmentService punishments;
    private final ProofService proof;
    private final Configuration config;
    private final Messages messages;
    private final PunishmentType type;
    private final boolean durationRequired;

    /** @param durationRequired true for /tempban and /tempmute, so a typo never becomes permanent */
    public IssueCommand(TargetResolver targets, PunishmentService punishments, ProofService proof,
                        Configuration config, PunishmentType type, boolean durationRequired) {
        this.targets = targets;
        this.punishments = punishments;
        this.proof = proof;
        this.config = config;
        this.messages = config.messages();
        this.type = type;
        this.durationRequired = durationRequired;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (args.length == 0) {
            return false;
        }
        PunishArguments typed = PunishArguments.parse(Arrays.asList(args).subList(1, args.length), type.isTimed());
        if (durationRequired && typed.duration().isEmpty()) {
            messages.send(sender, "error.bad-duration");
            return true;
        }
        targets.resolve(sender, args[0], target -> prepare(sender, target, typed));
        return true;
    }

    private void prepare(CommandSender sender, PlayerRecord target, PunishArguments typed) {
        PunishmentDraft draft = new PunishmentDraft(target, type);
        draft.reason(typed.reason().isEmpty() ? NO_REASON : typed.reason());
        draft.announced(typed.announced() || config.settings().announcedTypes().contains(type));
        for (String link : typed.links()) {
            Optional<String> checked = proof.check(sender, link);
            if (checked.isEmpty()) {
                return;
            }
            draft.addProof(checked.get());
        }

        Optional<PresetReason> preset = config.reasons().find(type, draft.reason()).filter(PresetReason::hasDuration);
        if (type.isTimed() && typed.duration().isEmpty() && preset.isPresent()) {
            punishments.issueWithPresetDuration(sender, draft, preset.get());
            return;
        }
        PunishmentDuration duration = typed.duration().orElse(PunishmentDuration.PERMANENT);
        if (type.isTimed() && !mayUse(sender, duration)) {
            messages.send(sender, "error.duration-not-allowed", Messages.value("duration", duration.toDisplayString()));
            return;
        }
        draft.duration(duration);
        punishments.issue(sender, draft);
    }

    /** Same rule as the menu: only durations on the list, unless staff may use custom ones. */
    private boolean mayUse(CommandSender sender, PunishmentDuration duration) {
        return sender.hasPermission(Permissions.CUSTOM_DURATION) || config.durations().contains(type, duration);
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String @NotNull [] args) {
        if (args.length == 1) {
            return null; // Lists the players the sender can see.
        }
        List<String> options = new ArrayList<>();
        if (args.length == 2 && type.isTimed()) {
            config.durations().get(type).forEach(duration -> options.add(duration.toConfigString()));
        }
        if (args.length <= 3) {
            config.reasons().get(type).forEach(reason -> options.add(reason.text()));
        }
        return StringUtil.copyPartialMatches(args[args.length - 1], options, new ArrayList<>());
    }
}
