package dev.d3sroz.punishment;

import dev.d3sroz.punishment.chat.ChannelChat;
import dev.d3sroz.punishment.chat.ChatChannel;
import dev.d3sroz.punishment.command.ChannelCommand;
import dev.d3sroz.punishment.command.EditorCommand;
import dev.d3sroz.punishment.command.IssueCommand;
import dev.d3sroz.punishment.command.PlayerActionCommand;
import dev.d3sroz.punishment.command.PlayerMenuCommand;
import dev.d3sroz.punishment.command.ProofCommand;
import dev.d3sroz.punishment.command.ReportCommand;
import dev.d3sroz.punishment.command.RevokeCommand;
import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.gui.MenuListener;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.listener.EssentialsOverride;
import dev.d3sroz.punishment.listener.LoginListener;
import dev.d3sroz.punishment.listener.MuteListener;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.prompt.ChatPrompts;
import dev.d3sroz.punishment.service.AddressHasher;
import dev.d3sroz.punishment.service.AltService;
import dev.d3sroz.punishment.service.ProofService;
import dev.d3sroz.punishment.service.PunishmentService;
import dev.d3sroz.punishment.service.ReportService;
import dev.d3sroz.punishment.service.StaffNotifier;
import dev.d3sroz.punishment.service.TargetResolver;
import dev.d3sroz.punishment.staff.FreezeListener;
import dev.d3sroz.punishment.staff.FreezeService;
import dev.d3sroz.punishment.staff.ModModeListener;
import dev.d3sroz.punishment.staff.ModModeService;
import dev.d3sroz.punishment.staff.SilentContainerListener;
import dev.d3sroz.punishment.staff.StaffTools;
import dev.d3sroz.punishment.staff.VanishListener;
import dev.d3sroz.punishment.staff.VanishService;
import dev.d3sroz.punishment.storage.Database;
import dev.d3sroz.punishment.storage.FreezeRepository;
import dev.d3sroz.punishment.storage.PlayerRepository;
import dev.d3sroz.punishment.storage.PunishmentRepository;
import dev.d3sroz.punishment.storage.ReportRepository;
import dev.d3sroz.punishment.util.MainThread;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.command.CommandExecutor;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/** Builds the plugin's parts and connects them to the server. */
public class PunishmentPlugin extends JavaPlugin {

    private Database database;

    @Override
    public void onEnable() {
        Configuration config = new Configuration(this);
        AddressHasher hasher;
        try {
            Path folder = getDataFolder().toPath();
            hasher = AddressHasher.load(folder.resolve("secret.key"));
            database = new Database(folder.resolve("punishments.db"));
        } catch (IOException | SQLException e) {
            getLogger().log(Level.SEVERE, "Could not open the plugin's data, so it cannot run", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Messages messages = config.messages();
        MainThread mainThread = new MainThread(this);
        PlayerRepository playerRepository = new PlayerRepository(database);
        PunishmentRepository punishmentRepository = new PunishmentRepository(database);

        StaffNotifier staff = new StaffNotifier(messages);
        PunishmentService punishments = new PunishmentService(punishmentRepository, config, staff, mainThread);
        ProofService proof = new ProofService(punishmentRepository, config, mainThread);
        AltService alts = new AltService(playerRepository, hasher, config, staff, mainThread);
        ReportService reports = new ReportService(new ReportRepository(database), config, mainThread);
        ChannelChat channels = new ChannelChat(messages);
        ChatPrompts prompts = new ChatPrompts(this, messages, mainThread);
        TargetResolver targets = new TargetResolver(playerRepository, messages, mainThread);
        Menus menus = new Menus(config, punishmentRepository, punishments, proof, alts, reports, prompts,
                targets, mainThread);

        VanishService vanish = new VanishService(this, messages);
        FreezeService freeze = new FreezeService(new FreezeRepository(database), punishments, messages, staff,
                mainThread);
        ModModeService modMode = new ModModeService(this, config, vanish);

        listen(prompts); // Before the channels: a prompt answer is not a chat message.
        listen(channels);
        listen(new FreezeListener(freeze, config));
        listen(new VanishListener(vanish, messages));
        listen(new SilentContainerListener(vanish, modMode, mainThread));
        listen(new ModModeListener(modMode, vanish, freeze, menus, messages, mainThread));
        listen(new MenuListener(mainThread));
        listen(new EssentialsOverride(config, getLogger()));
        listen(new MuteListener(punishments, config));
        listen(new LoginListener(punishmentRepository, playerRepository, punishments, alts, reports,
                messages, mainThread, getLogger()));

        command("punish", new PlayerMenuCommand(targets, messages, menus::openPunish));
        command("history", new PlayerMenuCommand(targets, messages, menus::openHistory));
        command("staffhist", new PlayerMenuCommand(targets, messages, menus::openStaffHistory));
        command("alts", new PlayerMenuCommand(targets, messages, menus::openAlts));
        command("proof", new ProofCommand(proof, messages));
        issueCommand("ban", PunishmentType.BAN, false, targets, punishments, proof, config);
        issueCommand("tempban", PunishmentType.BAN, true, targets, punishments, proof, config);
        issueCommand("mute", PunishmentType.MUTE, false, targets, punishments, proof, config);
        issueCommand("tempmute", PunishmentType.MUTE, true, targets, punishments, proof, config);
        issueCommand("kick", PunishmentType.KICK, false, targets, punishments, proof, config);
        issueCommand("warn", PunishmentType.WARN, false, targets, punishments, proof, config);
        command("pardon", new RevokeCommand(targets, punishments, PunishmentType.BAN));
        command("unban", new RevokeCommand(targets, punishments, PunishmentType.BAN));
        command("unmute", new RevokeCommand(targets, punishments, PunishmentType.MUTE));
        command("staffchat", new ChannelCommand(channels, ChatChannel.STAFF));
        command("adminchat", new ChannelCommand(channels, ChatChannel.ADMIN));
        command("report", new ReportCommand(targets, reports, menus, messages));
        command("reports", new PlayerActionCommand(messages, menus::openReports));
        command("vanish", new PlayerActionCommand(messages, vanish::toggle));
        command("modmode", new PlayerActionCommand(messages, modMode::toggle));
        command("freeze", new PlayerMenuCommand(targets, messages, freeze::toggle));
        command("unfreeze", new PlayerMenuCommand(targets, messages, freeze::unfreeze));
        command("inspect", new PlayerMenuCommand(targets, messages, menus::openInspect));
        command("punisheditor", new EditorCommand(menus, config));

        // Covers /reload, where players are already online.
        getServer().getOnlinePlayers().forEach(player -> {
            punishments.refresh(player);
            vanish.onJoin(player);
        });
        StaffTools.start(this, vanish, freeze, modMode);
    }

    @Override
    public void onDisable() {
        if (database == null) {
            return;
        }
        try {
            database.close();
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Could not close the database cleanly", e);
        }
    }

    private void listen(Listener listener) {
        getServer().getPluginManager().registerEvents(listener, this);
    }

    private void issueCommand(String name, PunishmentType type, boolean durationRequired, TargetResolver targets,
                              PunishmentService punishments, ProofService proof, Configuration config) {
        command(name, new IssueCommand(targets, punishments, proof, config, type, durationRequired));
    }

    private void command(String name, CommandExecutor executor) {
        Objects.requireNonNull(getCommand(name), name).setExecutor(executor);
    }
}
