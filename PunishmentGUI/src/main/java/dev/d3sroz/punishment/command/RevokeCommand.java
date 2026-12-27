package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.service.PunishmentService;
import dev.d3sroz.punishment.service.TargetResolver;
import java.util.Arrays;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/** Lifts one kind of punishment. Used by /unban and /unmute. */
public final class RevokeCommand implements CommandExecutor {

    private final TargetResolver targets;
    private final PunishmentService punishments;
    private final PunishmentType type;

    public RevokeCommand(TargetResolver targets, PunishmentService punishments, PunishmentType type) {
        this.targets = targets;
        this.punishments = punishments;
        this.type = type;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (args.length == 0) {
            return false;
        }
        String reason = args.length > 1
                ? String.join(" ", Arrays.copyOfRange(args, 1, args.length))
                : IssueCommand.NO_REASON;
        targets.resolve(sender, args[0], target -> punishments.revokeActive(sender, target, type, reason));
        return true;
    }
}
