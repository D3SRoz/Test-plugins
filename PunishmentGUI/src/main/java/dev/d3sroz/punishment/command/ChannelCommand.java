package dev.d3sroz.punishment.command;

import dev.d3sroz.punishment.chat.ChannelChat;
import dev.d3sroz.punishment.chat.ChatChannel;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Sends one message to a channel, or switches chat to it when no message is given. */
public final class ChannelCommand implements CommandExecutor {

    private final ChannelChat chat;
    private final ChatChannel channel;

    public ChannelCommand(ChannelChat chat, ChatChannel channel) {
        this.chat = chat;
        this.channel = channel;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        if (args.length > 0) {
            chat.send(sender, channel, String.join(" ", args));
        } else if (sender instanceof Player player) {
            chat.toggle(player, channel);
        } else {
            return false;
        }
        return true;
    }
}
