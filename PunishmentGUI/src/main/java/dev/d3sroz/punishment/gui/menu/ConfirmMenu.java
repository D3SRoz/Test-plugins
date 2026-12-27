package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Last step: review, attach proof, choose who is told, confirm. */
public final class ConfirmMenu extends Menu {

    private static final int SUMMARY_SLOT = 13;
    private static final int PROOF_SLOT = 20;
    private static final int CONFIRM_SLOT = 22;
    private static final int ANNOUNCE_SLOT = 24;
    private static final int BACK_SLOT = 36;

    private final Menus menus;
    private final PunishmentDraft draft;

    public ConfirmMenu(Player viewer, Menus menus, PunishmentDraft draft) {
        super(viewer, 5, Theme.of(draft.type()), "Confirm " + draft.type().lowerName());
        this.menus = menus;
        this.draft = draft;
    }

    @Override
    protected void draw() {
        set(SUMMARY_SLOT, Items.head(draft.target().uuid(), draft.target().name(), summary()));
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openReasons(viewer, draft));
        set(ANNOUNCE_SLOT, Items.button(draft.announced() ? Material.BELL : Material.GRAY_DYE,
                draft.announced() ? "Announced to everyone" : "Silent",
                Items.field("Who is told", draft.announced() ? "The whole server" : "Staff only"),
                Items.hint("Click to switch")), click -> {
            draft.announced(!draft.announced());
            redraw();
        });

        if (viewer.hasPermission(Permissions.PROOF_ADD)) {
            set(PROOF_SLOT, Items.button(Material.WRITABLE_BOOK, "Add proof link", proofLore()),
                    click -> menus.prompts().ask(viewer, "prompt.proof", this::addProof, this::open));
        }
        if (menus.punishments().needsProof(draft)) {
            set(CONFIRM_SLOT, Items.button(Material.GRAY_CONCRETE, "Confirm", Items.warning("Add a proof link first")));
        } else {
            set(CONFIRM_SLOT, Items.button(Material.LIME_CONCRETE, "Confirm", Items.hint("Click to issue")), click -> {
                viewer.closeInventory();
                menus.punishments().issue(viewer, draft);
            });
        }
    }

    private void addProof(String input) {
        menus.proof().check(viewer, input).ifPresent(draft::addProof);
        open();
    }

    private List<Component> summary() {
        List<Component> lore = new ArrayList<>();
        lore.add(Items.field("Type", draft.type().displayName()));
        if (draft.type().isTimed()) {
            lore.add(Items.field("Duration", draft.duration().toDisplayString()));
        }
        lore.addAll(Items.wrappedField("Reason", draft.reason()));
        lore.add(Items.field("Proof links", String.valueOf(draft.proofLinks().size())));
        return lore;
    }

    private List<Component> proofLore() {
        List<Component> lore = new ArrayList<>();
        draft.proofLinks().forEach(link -> lore.addAll(Items.wrappedField("Link", link)));
        lore.add(Items.hint("Click to paste a link in chat"));
        return lore;
    }
}
