package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.Punishment;
import dev.d3sroz.punishment.util.Dates;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

/** How a stored punishment looks in every menu that shows one. */
final class PunishmentIcons {

    private PunishmentIcons() {
    }

    /** The punishment as an icon, shimmering while it is active. */
    static ItemStack icon(Punishment punishment, Component... extraLore) {
        List<Component> lore = new ArrayList<>(describe(punishment));
        lore.addAll(List.of(extraLore));
        ItemStack item = Items.button(punishment.type().icon(), Theme.of(punishment.type()), title(punishment), lore);
        return punishment.isActive() ? Items.glowing(item) : item;
    }

    static String title(Punishment punishment) {
        return punishment.type().displayName() + " #" + punishment.id();
    }

    static List<Component> describe(Punishment punishment) {
        List<Component> lore = new ArrayList<>();
        lore.add(Items.field("Status", punishment.status()));
        lore.addAll(Items.wrappedField("Reason", punishment.reason()));
        lore.add(Items.field("By", punishment.issuerName()));
        lore.add(Items.field("Date", Dates.format(punishment.createdAt())));
        if (punishment.type().isTimed()) {
            lore.add(Items.field("Expires", Dates.formatExpiry(punishment.expiresAt())));
        }
        if (punishment.revokedAt() != null) {
            lore.add(Items.field("Lifted by", punishment.revokedBy()));
            lore.addAll(Items.wrappedField("Lift reason", punishment.revokeReason()));
        }
        return lore;
    }
}
