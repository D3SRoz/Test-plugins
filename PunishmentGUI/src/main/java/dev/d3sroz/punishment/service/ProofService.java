package dev.d3sroz.punishment.service;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.config.Messages;
import dev.d3sroz.punishment.model.Actor;
import dev.d3sroz.punishment.model.Proof;
import dev.d3sroz.punishment.storage.PunishmentRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;

/** Checks, stores and shows proof links. */
public final class ProofService {

    private final PunishmentRepository punishments;
    private final Configuration config;
    private final Messages messages;
    private final MainThread mainThread;

    public ProofService(PunishmentRepository punishments, Configuration config, MainThread mainThread) {
        this.punishments = punishments;
        this.config = config;
        this.messages = config.messages();
        this.mainThread = mainThread;
    }

    /** Returns the link if it is acceptable; otherwise tells the sender what is allowed. */
    public Optional<String> check(CommandSender sender, String input) {
        List<String> hosts = config.settings().allowedProofHosts();
        Optional<String> link = ProofValidator.validate(input, hosts);
        if (link.isEmpty()) {
            String sites = hosts.isEmpty() ? "" : " to " + String.join(", ", hosts);
            messages.send(sender, "error.bad-proof", Messages.value("sites", sites));
        }
        return link;
    }

    /** Attaches a link to an existing punishment, then runs {@code afterwards} on the main thread. */
    public void add(CommandSender sender, long punishmentId, String input, Runnable afterwards) {
        if (!sender.hasPermission(Permissions.PROOF_ADD)) {
            messages.send(sender, "error.no-permission");
            return;
        }
        Optional<String> link = check(sender, input);
        if (link.isEmpty()) {
            afterwards.run();
            return;
        }
        mainThread.whenDone(punishments.findById(punishmentId), punishment -> {
            if (punishment.isEmpty()) {
                messages.send(sender, "error.punishment-not-found");
                return;
            }
            mainThread.whenDone(punishments.addProof(punishmentId, link.get(), Actor.of(sender)), done -> {
                messages.send(sender, "info.proof-added", Messages.value("id", punishmentId));
                afterwards.run();
            }, () -> messages.send(sender, "error.internal"));
        }, () -> messages.send(sender, "error.internal"));
    }

    public void remove(CommandSender sender, Proof proof, Runnable afterwards) {
        if (!sender.hasPermission(Permissions.PROOF_REMOVE)) {
            messages.send(sender, "error.no-permission");
            return;
        }
        mainThread.whenDone(punishments.removeProof(proof.id()), done -> {
            messages.send(sender, "info.proof-removed");
            afterwards.run();
        }, () -> messages.send(sender, "error.internal"));
    }

    /** Menus cannot open links, so the link is sent as clickable chat. */
    public void sendLink(CommandSender sender, Proof proof) {
        messages.send(sender, "info.proof-link", Placeholder.component("link",
                Component.text(proof.url()).clickEvent(ClickEvent.openUrl(proof.url()))));
    }
}
