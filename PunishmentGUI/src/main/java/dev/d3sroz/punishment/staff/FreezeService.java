package dev.d3sroz.punishment.staff;

import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.service.PunishmentService;
import dev.d3sroz.punishment.service.StaffNotifier;
import dev.d3sroz.punishment.storage.FreezeRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Holds players in place while staff check them. {@link FreezeListener} enforces it. */
public final class FreezeService {

    private final FreezeRepository repository;
    private final PunishmentService punishments;
    private final Messages messages;
    private final StaffNotifier staff;
    private final MainThread mainThread;

    /** Online and offline. Concurrent because chat reads it off the main thread. */
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();

    public FreezeService(FreezeRepository repository, PunishmentService punishments, Messages messages,
                         StaffNotifier staff, MainThread mainThread) {
        this.repository = repository;
        this.punishments = punishments;
        this.messages = messages;
        this.staff = staff;
        this.mainThread = mainThread;
        mainThread.whenDone(repository.findAll(), frozen::addAll, () -> { });
    }

    public boolean isFrozen(UUID uuid) {
        return frozen.contains(uuid);
    }

    /** Freezes the player, or lets them go if they are frozen already. */
    public void toggle(Player issuer, PlayerRecord target) {
        if (isFrozen(target.uuid())) {
            unfreeze(issuer, target);
        } else {
            freeze(issuer, target);
        }
    }

    public void unfreeze(Player issuer, PlayerRecord target) {
        if (!release(target.uuid())) {
            messages.send(issuer, "freeze.not-frozen", Messages.value("player", target.name()));
            return;
        }
        Player online = Bukkit.getPlayer(target.uuid());
        if (online != null) {
            online.clearTitle();
            messages.send(online, "freeze.released");
        }
        notifyStaff("freeze.staff-off", issuer, target);
    }

    /** Lets a player go without telling anyone. Returns false if they were not frozen. */
    boolean release(UUID uuid) {
        if (!frozen.remove(uuid)) {
            return false;
        }
        mainThread.logFailure(repository.save(uuid, false));
        return true;
    }

    /** Keeps the instructions on screen. */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isFrozen(player.getUniqueId())) {
                showInstructions(player);
            }
        }
    }

    void warnAboutLogout(Player player) {
        Component alert = messages.get("prefix")
                .append(messages.get("freeze.logged-out", Messages.value("player", player.getName())))
                .clickEvent(ClickEvent.runCommand("/punish " + player.getName()));
        staff.notify(Permissions.FREEZE, alert);
    }

    /** Frozen players talk to staff only. */
    void sendChat(Player player, String text) {
        Component line = messages.get("freeze.chat",
                Messages.value("player", player.getName()), Messages.value("message", text));
        staff.notify(Permissions.FREEZE, line);
        if (!player.hasPermission(Permissions.FREEZE)) {
            player.sendMessage(line);
        }
    }

    private void freeze(Player issuer, PlayerRecord target) {
        Player online = Bukkit.getPlayer(target.uuid());
        if (online == null) {
            messages.send(issuer, "error.not-online", Messages.value("player", target.name()));
            return;
        }
        if (!punishments.canPunish(issuer, target)) {
            return;
        }
        frozen.add(target.uuid());
        mainThread.logFailure(repository.save(target.uuid(), true));
        online.closeInventory();
        online.leaveVehicle();
        messages.send(online, "freeze.started");
        showInstructions(online);
        notifyStaff("freeze.staff-on", issuer, target);
    }

    private void showInstructions(Player player) {
        player.showTitle(Title.title(messages.get("freeze.title"), messages.get("freeze.subtitle"),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(3),
                        Duration.ofMillis(500))));
    }

    private void notifyStaff(String key, Player issuer, PlayerRecord target) {
        staff.notify(Permissions.FREEZE, key, Messages.value("staff", issuer.getName()),
                Messages.value("player", target.name()));
    }
}
