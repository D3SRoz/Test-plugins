package dev.d3sroz.punishment.gui;

import dev.d3sroz.punishment.config.Configuration;
import dev.d3sroz.punishment.gui.menu.AltsMenu;
import dev.d3sroz.punishment.gui.menu.ConfirmMenu;
import dev.d3sroz.punishment.gui.menu.DurationEditorMenu;
import dev.d3sroz.punishment.gui.menu.DurationMenu;
import dev.d3sroz.punishment.gui.menu.EditorMenu;
import dev.d3sroz.punishment.gui.menu.HistoryMenu;
import dev.d3sroz.punishment.gui.menu.PlayerListMenu;
import dev.d3sroz.punishment.gui.menu.PunishMenu;
import dev.d3sroz.punishment.gui.menu.PunishmentMenu;
import dev.d3sroz.punishment.gui.menu.ReasonEditorMenu;
import dev.d3sroz.punishment.gui.menu.ReasonMenu;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.model.PunishmentType;
import dev.d3sroz.punishment.prompt.ChatPrompts;
import dev.d3sroz.punishment.service.AltService;
import dev.d3sroz.punishment.service.ProofService;
import dev.d3sroz.punishment.service.PunishmentService;
import dev.d3sroz.punishment.storage.PunishmentRepository;
import dev.d3sroz.punishment.util.MainThread;
import dev.d3sroz.punishment.util.Permissions;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * Opens every menu: checks permission, loads the data, then shows it.
 * Menus and commands go through here, so the checks live in one place.
 */
public final class Menus {

    private final Configuration config;
    private final PunishmentRepository repository;
    private final PunishmentService punishments;
    private final ProofService proof;
    private final AltService alts;
    private final ChatPrompts prompts;
    private final MainThread mainThread;

    public Menus(Configuration config, PunishmentRepository repository, PunishmentService punishments,
                 ProofService proof, AltService alts, ChatPrompts prompts, MainThread mainThread) {
        this.config = config;
        this.repository = repository;
        this.punishments = punishments;
        this.proof = proof;
        this.alts = alts;
        this.prompts = prompts;
        this.mainThread = mainThread;
    }

    // --- Punishing -------------------------------------------------------

    public void openPlayerList(Player viewer) {
        if (allowed(viewer, Permissions.USE)) {
            new PlayerListMenu(viewer, this).open();
        }
    }

    public void openPunish(Player viewer, PlayerRecord target) {
        if (allowed(viewer, Permissions.USE)) {
            new PunishMenu(viewer, this, target).open();
        }
    }

    /** First step after picking a type: why. */
    public void startDraft(Player viewer, PlayerRecord target, PunishmentType type) {
        if (!allowed(viewer, type.permission()) || !punishments.canPunish(viewer, target)) {
            return;
        }
        openReasons(viewer, new PunishmentDraft(target, type));
    }

    /** Second step, unless the reason already decides how long. */
    public void openDurations(Player viewer, PunishmentDraft draft) {
        String title = draft.type().displayName() + " " + draft.target().name() + ": how long?";
        new DurationMenu(viewer, this, draft.type(), title, viewer.hasPermission(Permissions.CUSTOM_DURATION),
                duration -> {
                    draft.duration(duration);
                    openConfirm(viewer, draft);
                }, () -> openReasons(viewer, draft)).open();
    }

    public void openReasons(Player viewer, PunishmentDraft draft) {
        new ReasonMenu(viewer, this, draft).open();
    }

    public void openConfirm(Player viewer, PunishmentDraft draft) {
        new ConfirmMenu(viewer, this, draft).open();
    }

    // --- Looking things up -------------------------------------------------

    public void openHistory(Player viewer, PlayerRecord target) {
        if (allowed(viewer, Permissions.HISTORY)) {
            load(viewer, repository.findHistory(target.uuid()),
                    history -> new HistoryMenu(viewer, this, target, history).open());
        }
    }

    public void openPunishment(Player viewer, PlayerRecord target, Punishment punishment) {
        if (allowed(viewer, Permissions.HISTORY)) {
            load(viewer, repository.findProof(punishment.id()),
                    links -> new PunishmentMenu(viewer, this, target, punishment, links).open());
        }
    }

    public void openAlts(Player viewer, PlayerRecord target) {
        if (allowed(viewer, Permissions.ALTS)) {
            load(viewer, alts.findAlts(target.uuid()),
                    accounts -> new AltsMenu(viewer, this, target, accounts).open());
        }
    }

    // --- Editing -----------------------------------------------------------

    public void openEditor(Player viewer) {
        if (allowed(viewer, Permissions.EDITOR)) {
            new EditorMenu(viewer, this).open();
        }
    }

    public void openDurationEditor(Player viewer, PunishmentType type) {
        if (allowed(viewer, Permissions.EDITOR)) {
            new DurationEditorMenu(viewer, this, type).open();
        }
    }

    public void openReasonEditor(Player viewer, PunishmentType type) {
        if (allowed(viewer, Permissions.EDITOR)) {
            new ReasonEditorMenu(viewer, this, type).open();
        }
    }

    // --- Services the menus act through --------------------------------------

    public Configuration config() {
        return config;
    }

    public PunishmentService punishments() {
        return punishments;
    }

    public ProofService proof() {
        return proof;
    }

    public ChatPrompts prompts() {
        return prompts;
    }

    /** Checks a permission, telling the player if they lack it. */
    public boolean allowed(Player viewer, String permission) {
        if (viewer.hasPermission(permission)) {
            return true;
        }
        config.messages().send(viewer, "error.no-permission");
        return false;
    }

    private <T> void load(Player viewer, CompletableFuture<T> data, Consumer<T> show) {
        mainThread.whenDone(data, result -> {
            if (viewer.isOnline()) {
                show.accept(result);
            }
        }, () -> config.messages().send(viewer, "error.internal"));
    }
}
