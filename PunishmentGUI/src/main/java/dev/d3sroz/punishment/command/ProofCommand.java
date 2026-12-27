package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.service.ProofService;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.jetbrains.annotations.NotNull;

/** /proof &lt;id&gt; &lt;link&gt; */
public final class ProofCommand implements TabExecutor {

    private final ProofService proof;
    private final Messages messages;

    public ProofCommand(ProofService proof, Messages messages) {
        this.proof = proof;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (args.length != 2) {
            return false;
        }
        long id;
        try {
            id = Long.parseLong(args[0].replaceFirst("^#", ""));
        } catch (NumberFormatException e) {
            messages.send(sender, "error.punishment-not-found");
            return true;
        }
        proof.add(sender, id, args[1], () -> { });
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String @NotNull [] args) {
        return List.of();
    }
}
