package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.service.ReportService;
import dev.d3sroz.punishment.service.TargetResolver;
import java.util.Arrays;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** /report &lt;player&gt; [reason]. Without a reason it opens the reason menu. */
public final class ReportCommand implements TabExecutor {

    private final TargetResolver targets;
    private final ReportService reports;
    private final Menus menus;
    private final Messages messages;

    public ReportCommand(TargetResolver targets, ReportService reports, Menus menus, Messages messages) {
        this.targets = targets;
        this.reports = reports;
        this.menus = menus;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "error.players-only");
            return true;
        }
        if (args.length == 0) {
            return false;
        }
        targets.resolve(player, args[0], target -> {
            if (args.length > 1) {
                reports.submit(player, target, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            } else {
                menus.openReportReasons(player, target);
            }
        });
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String @NotNull [] args) {
        return args.length == 1 ? null : List.of(); // null lists the players the sender can see
    }
}
