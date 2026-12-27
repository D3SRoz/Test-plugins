package dev.d3sroz.punishment.model;

import java.util.ArrayList;
import java.util.List;

/** A punishment being put together in the menus, before staff confirm it. */
public final class PunishmentDraft {

    private final PlayerRecord target;
    private final PunishmentType type;
    private final List<String> proofLinks = new ArrayList<>();
    private PunishmentDuration duration = PunishmentDuration.PERMANENT;
    private String reason = "";
    private boolean announced;

    public PunishmentDraft(PlayerRecord target, PunishmentType type) {
        this.target = target;
        this.type = type;
    }

    public PlayerRecord target() {
        return target;
    }

    public PunishmentType type() {
        return type;
    }

    public PunishmentDuration duration() {
        return duration;
    }

    public void duration(PunishmentDuration duration) {
        this.duration = duration;
    }

    public String reason() {
        return reason;
    }

    public void reason(String reason) {
        this.reason = reason;
    }

    /** Whether everyone on the server is told, not just staff. */
    public boolean announced() {
        return announced;
    }

    public void announced(boolean announced) {
        this.announced = announced;
    }

    public List<String> proofLinks() {
        return List.copyOf(proofLinks);
    }

    public void addProof(String url) {
        if (!proofLinks.contains(url)) {
            proofLinks.add(url);
        }
    }
}
