package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Messages;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** A command without arguments that does something to whoever typed it, such as /vanish or /modmode. */
public final class PlayerActionCommand implements TabExecutor {

    private final Messages messages;
    private final Consumer<Player> action;

    public PlayerActionCommand(Messages messages, Consumer<Player> action) {
        this.messages = messages;
        this.action = action;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (sender instanceof Player player) {
            action.accept(player);
        } else {
            messages.send(sender, "error.players-only");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String @NotNull [] args) {
        return List.of();
    }
}
