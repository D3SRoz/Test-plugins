package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.service.TargetResolver;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Opens a menu about a named player. Shared by /punish, /history, /staffhist and /alts. */
public final class PlayerMenuCommand implements TabExecutor {

    private final TargetResolver targets;
    private final Messages messages;
    private final BiConsumer<Player, PlayerRecord> openFor;
    private final @Nullable Consumer<Player> openWithoutName;

    /** @param openWithoutName what to open when no name is given, or null to show the usage */
    public PlayerMenuCommand(TargetResolver targets, Messages messages, BiConsumer<Player, PlayerRecord> openFor,
                             @Nullable Consumer<Player> openWithoutName) {
        this.targets = targets;
        this.messages = messages;
        this.openFor = openFor;
        this.openWithoutName = openWithoutName;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "error.players-only");
            return true;
        }
        if (args.length == 0 && openWithoutName != null) {
            openWithoutName.accept(player);
            return true;
        }
        if (args.length != 1) {
            return false;
        }
        targets.resolve(player, args[0], target -> openFor.accept(player, target));
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String @NotNull [] args) {
        return args.length == 1 ? null : List.of(); // null lists the players the sender can see
    }
}
