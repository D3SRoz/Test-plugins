package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.model.PunishmentDraft;
import dev.d3sroz.punishment.util.Permissions;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Last step: review, attach proof, confirm. */
public final class ConfirmMenu extends Menu {

    private static final int BACK_SLOT = 18;

    private final Menus menus;
    private final PunishmentDraft draft;

    public ConfirmMenu(Player viewer, Menus menus, PunishmentDraft draft) {
        super(viewer, 3, "Confirm " + draft.type().lowerName());
        this.menus = menus;
        this.draft = draft;
    }

    @Override
    protected void draw() {
        set(4, Items.head(draft.target().uuid(), draft.target().name(), summary()));
        set(BACK_SLOT, Items.button(Material.ARROW, "Back"), click -> menus.openReasons(viewer, draft));

        if (viewer.hasPermission(Permissions.PROOF_ADD)) {
            set(11, Items.button(Material.WRITABLE_BOOK, "Add proof link", proofLore()),
                    click -> menus.prompts().ask(viewer, "prompt.proof", this::addProof, this::open));
        }
        if (menus.punishments().needsProof(draft)) {
            set(15, Items.button(Material.GRAY_CONCRETE, "Confirm", Items.warning("Add a proof link first")));
        } else {
            set(15, Items.button(Material.LIME_CONCRETE, "Confirm", Items.hint("Click to issue")), click -> {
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
