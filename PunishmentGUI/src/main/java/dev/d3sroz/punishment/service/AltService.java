package dev.d3sroz.punishment.service;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.AltAccount;
import dev.d3sroz.punishment.storage.PlayerRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.net.InetAddress;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.bukkit.entity.Player;

/** Links accounts by connection. Addresses are fingerprinted here and go no further. */
public final class AltService {

    private final PlayerRepository players;
    private final AddressHasher hasher;
    private final Configuration config;
    private final StaffNotifier staff;
    private final MainThread mainThread;

    public AltService(PlayerRepository players, AddressHasher hasher, Configuration config,
                      StaffNotifier staff, MainThread mainThread) {
        this.players = players;
        this.hasher = hasher;
        this.config = config;
        this.staff = staff;
        this.mainThread = mainThread;
    }

    public void recordLogin(UUID uuid, String name, InetAddress address) {
        boolean ignored = config.settings().ignoreLocalAddresses() && AddressHasher.isLocal(address);
        mainThread.logFailure(players.recordLogin(uuid, name, ignored ? null : hasher.fingerprint(address)));
    }

    public CompletableFuture<List<AltAccount>> findAlts(UUID uuid) {
        return players.findAlts(uuid);
    }

    /** Tells staff if the player shares a connection with a banned account. */
    public void warnAboutBannedAlts(Player player) {
        if (!config.settings().notifyAltsOnJoin()) {
            return;
        }
        mainThread.whenDone(findAlts(player.getUniqueId()), alts -> {
            String banned = alts.stream().filter(AltAccount::banned).map(AltAccount::name)
                    .collect(Collectors.joining(", "));
            if (!banned.isEmpty()) {
                staff.notify(Permissions.ALTS, "staff.alt-of-banned",
                        Messages.value("player", player.getName()), Messages.value("alts", banned));
            }
        }, () -> { });
    }
}
