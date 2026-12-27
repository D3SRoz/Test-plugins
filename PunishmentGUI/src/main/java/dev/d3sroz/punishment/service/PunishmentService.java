package dev.d3sroz.punishment.service;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.Actor;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.PresetReason;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.storage.PunishmentRepository;
import dev.d3sroz.punishment.util.Dates;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Issues, enforces and lifts punishments. */
public final class PunishmentService {

    private final PunishmentRepository punishments;
    private final Configuration config;
    private final Messages messages;
    private final StaffNotifier staff;
    private final MainThread mainThread;

    /** Mutes of online players, so chat never waits for the database. */
    private final Map<UUID, Punishment> activeMutes = new ConcurrentHashMap<>();

    public PunishmentService(PunishmentRepository punishments, Configuration config,
                             StaffNotifier staff, MainThread mainThread) {
        this.punishments = punishments;
        this.config = config;
        this.messages = config.messages();
        this.staff = staff;
        this.mainThread = mainThread;
    }

    /** Checks whether staff may punish this player, telling them why if not. */
    public boolean canPunish(CommandSender issuer, PlayerRecord target) {
        if (issuer instanceof Player player && player.getUniqueId().equals(target.uuid())) {
            messages.send(issuer, "error.self");
            return false;
        }
        Player online = Bukkit.getPlayer(target.uuid());
        boolean exempt = online == null ? target.exempt() : online.hasPermission(Permissions.EXEMPT);
        if (exempt) {
            messages.send(issuer, "error.exempt", Messages.value("player", target.name()));
            return false;
        }
        return true;
    }

    /** Saves and applies a finished draft. Everything is checked again, as menus can be open for a while. */
    public void issue(CommandSender issuer, PunishmentDraft draft) {
        if (!issuer.hasPermission(draft.type().permission())) {
            messages.send(issuer, "error.no-permission");
            return;
        }
        if (!canPunish(issuer, draft.target())) {
            return;
        }
        if (draft.type() == PunishmentType.KICK && Bukkit.getPlayer(draft.target().uuid()) == null) {
            messages.send(issuer, "error.not-online", Messages.value("player", draft.target().name()));
            return;
        }
        if (needsProof(draft)) {
            messages.send(issuer, "error.proof-required");
            return;
        }

        boolean announced = draft.announced();
        String duration = draft.type().isTimed() ? draft.duration().toDisplayString() : "Instant";
        mainThread.whenDone(punishments.create(draft, Actor.of(issuer)), punishment -> {
            apply(punishment, duration);
            if (announced) {
                announce(punishment, duration);
            }
            Component notice = messages.get("staff.punished",
                    Messages.value("staff", punishment.issuerName()),
                    Messages.value("type", punishment.type().lowerName()),
                    Messages.value("player", punishment.targetName()),
                    Messages.value("duration", duration),
                    Messages.value("reason", punishment.reason()),
                    Messages.value("id", punishment.id()));
            Component tag = announced ? Component.empty() : messages.get("staff.silent-tag");
            staff.notify(Permissions.NOTIFY, messages.get("prefix").append(tag).append(notice));
        }, () -> messages.send(issuer, "error.internal"));
    }

    /** Issues a draft for as long as its reason says, counting the player's earlier offences. */
    public void issueWithPresetDuration(CommandSender issuer, PunishmentDraft draft, PresetReason reason) {
        mainThread.whenDone(punishments.countOffences(draft.target().uuid(), draft.type()), offences -> {
            int earlier = offences.getOrDefault(reason.text().toLowerCase(Locale.ROOT), 0);
            draft.duration(reason.durationAfter(earlier));
            issue(issuer, draft);
        }, () -> messages.send(issuer, "error.internal"));
    }

    public boolean needsProof(PunishmentDraft draft) {
        return config.settings().proofRequiredFor().contains(draft.type()) && draft.proofLinks().isEmpty();
    }

    /** Lifts a ban or mute, then runs {@code afterwards} on the main thread. */
    public void revoke(CommandSender sender, Punishment punishment, String reason, Runnable afterwards) {
        if (!sender.hasPermission(Permissions.REVOKE)) {
            messages.send(sender, "error.no-permission");
            return;
        }
        Actor actor = Actor.of(sender);
        mainThread.whenDone(punishments.revoke(punishment.id(), actor, reason), revoked -> {
            if (!revoked) {
                sendNotActive(sender, punishment.targetName(), punishment.type());
                return;
            }
            Player online = Bukkit.getPlayer(punishment.targetId());
            if (punishment.type() == PunishmentType.MUTE && online != null) {
                activeMutes.remove(punishment.targetId());
                messages.send(online, "player.unmuted");
            }
            staff.notify(Permissions.NOTIFY, "staff.revoked",
                    Messages.value("staff", actor.name()),
                    Messages.value("type", punishment.type().lowerName()),
                    Messages.value("player", punishment.targetName()),
                    Messages.value("id", punishment.id()));
            afterwards.run();
        }, () -> messages.send(sender, "error.internal"));
    }

    /** Lifts whatever ban or mute the player currently has. */
    public void revokeActive(CommandSender sender, PlayerRecord target, PunishmentType type, String reason) {
        mainThread.whenDone(punishments.findActive(target.uuid(), type), active -> {
            if (active.isPresent()) {
                revoke(sender, active.get(), reason, () -> { });
            } else {
                sendNotActive(sender, target.name(), type);
            }
        }, () -> messages.send(sender, "error.internal"));
    }

    /** Re-reads a joining player's ban and mute, catching anything issued while they were logging in. */
    public void refresh(Player player) {
        UUID uuid = player.getUniqueId();
        mainThread.whenDone(punishments.findActive(uuid, PunishmentType.BAN), ban -> {
            if (ban.isPresent() && player.isOnline()) {
                player.kick(banScreen(ban.get()));
            }
        }, () -> { });
        mainThread.whenDone(punishments.findActive(uuid, PunishmentType.MUTE), mute -> {
            if (player.isOnline()) {
                cacheMute(uuid, mute);
            }
        }, () -> { });
    }

    public void cacheMute(UUID uuid, Optional<Punishment> mute) {
        if (mute.isPresent()) {
            activeMutes.put(uuid, mute.get());
        } else {
            activeMutes.remove(uuid);
        }
    }

    public void forget(UUID uuid) {
        activeMutes.remove(uuid);
    }

    public Optional<Punishment> activeMute(UUID uuid) {
        return Optional.ofNullable(activeMutes.get(uuid)).filter(Punishment::isActive);
    }

    public Component banScreen(Punishment ban) {
        return messages.get("screen.ban", details(ban));
    }

    public void sendMuteReminder(Player player, Punishment mute) {
        messages.send(player, "player.mute-reminder", details(mute));
    }

    private void apply(Punishment punishment, String duration) {
        Player target = Bukkit.getPlayer(punishment.targetId());
        if (target == null) {
            return;
        }
        switch (punishment.type()) {
            case BAN -> target.kick(banScreen(punishment));
            case KICK -> target.kick(messages.get("screen.kick", details(punishment)));
            case WARN -> messages.send(target, "player.warned", details(punishment));
            case MUTE -> {
                activeMutes.put(punishment.targetId(), punishment);
                messages.send(target, "player.muted", details(punishment), Messages.value("duration", duration));
            }
        }
    }

    /** Tells players who will not already get the staff message. */
    private void announce(Punishment punishment, String duration) {
        Component text = messages.get("public." + punishment.type().name().toLowerCase(Locale.ROOT),
                Messages.value("player", punishment.targetName()),
                Messages.value("duration", duration),
                Messages.value("reason", punishment.reason()));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.hasPermission(Permissions.NOTIFY)) {
                player.sendMessage(text);
            }
        }
    }

    private void sendNotActive(CommandSender sender, String playerName, PunishmentType type) {
        messages.send(sender, "error.not-active", Messages.value("player", playerName),
                Messages.value("type", type.lowerName()));
    }

    private static TagResolver details(Punishment punishment) {
        return TagResolver.resolver(
                Messages.value("reason", punishment.reason()),
                Messages.value("expires", Dates.formatExpiry(punishment.expiresAt())),
                Messages.value("id", punishment.id()));
    }
}
