package dev.d3sroz.punishment.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** Builds menu icons. All text is literal, so names and reasons cannot inject formatting. */
public final class Items {

    private static final int LORE_WIDTH = 40;

    private Items() {
    }

    public static ItemStack button(Material material, String name, Component... lore) {
        return button(material, name, List.of(lore));
    }

    public static ItemStack button(Material material, String name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(plain(name, NamedTextColor.YELLOW));
            meta.lore(lore);
        });
        return item;
    }

    /** A button whose name uses the menu's accent color. */
    public static ItemStack button(Material material, Theme theme, String name, List<Component> lore) {
        ItemStack item = button(material, name, lore);
        item.editMeta(meta -> meta.displayName(plain(name, theme.accent())));
        return item;
    }

    /** Makes an icon shimmer, to mark something that is active. */
    public static ItemStack glowing(ItemStack item) {
        item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return item;
    }

    /** A decorative pane with no tooltip. */
    public static ItemStack filler(Material material) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.setHideTooltip(true));
        return item;
    }

    public static ItemStack head(UUID uuid, String name, List<Component> lore) {
        ItemStack item = button(Material.PLAYER_HEAD, name, lore);
        item.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid)));
        return item;
    }

    /** A "Label: value" line. */
    public static Component field(String label, String value) {
        return plain(label + ": ", NamedTextColor.GRAY).append(plain(value, NamedTextColor.WHITE));
    }

    /** A "Label: value" entry, continued on more lines if the value is long. */
    public static List<Component> wrappedField(String label, String value) {
        List<Component> lines = new ArrayList<>();
        String rest = value;
        while (rest.length() > LORE_WIDTH) {
            int space = rest.lastIndexOf(' ', LORE_WIDTH);
            int cut = space > 0 ? space : LORE_WIDTH;
            lines.add(wrappedLine(lines.isEmpty(), label, rest.substring(0, cut)));
            rest = rest.substring(cut).stripLeading();
        }
        lines.add(wrappedLine(lines.isEmpty(), label, rest));
        return lines;
    }

    private static Component wrappedLine(boolean first, String label, String text) {
        return first ? field(label, text) : plain("  " + text, NamedTextColor.WHITE);
    }

    /** A line telling the viewer what clicking does. */
    public static Component hint(String text) {
        return plain(text, NamedTextColor.AQUA);
    }

    public static Component warning(String text) {
        return plain(text, NamedTextColor.RED);
    }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
