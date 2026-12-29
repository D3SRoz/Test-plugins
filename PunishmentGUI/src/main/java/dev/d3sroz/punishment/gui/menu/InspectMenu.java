package dev.d3sroz.punishment.gui.menu;

import dev.d3sroz.punishment.gui.Items;
import dev.d3sroz.punishment.gui.Menu;
import dev.d3sroz.punishment.gui.Menus;
import dev.d3sroz.punishment.gui.Theme;
import dev.d3sroz.punishment.model.PlayerRecord;
import dev.d3sroz.punishment.util.Permissions;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** A live look at what a player carries and how they are doing. Nothing can be taken. */
public final class InspectMenu extends Menu {

    private static final int STORAGE_SIZE = 27;
    private static final int HOTBAR_SIZE = 9;
    private static final int ARMOR_START = 36;
    private static final int OFF_HAND_SLOT = 41;

    private final Menus menus;
    private final PlayerRecord target;

    public InspectMenu(Player viewer, Menus menus, PlayerRecord target) {
        super(viewer, 6, Theme.NEUTRAL, "Inspecting " + target.name());
        this.menus = menus;
        this.target = target;
    }

    /** Shows the latest items, or closes if the player left. */
    public void refresh() {
        if (Bukkit.getPlayer(target.uuid()) == null) {
            viewer.closeInventory();
        } else {
            redraw();
        }
    }

    @Override
    protected void drawFrame() {
        for (int slot = ARMOR_START; slot < 54; slot++) {
            set(slot, Items.filler(Material.GRAY_STAINED_GLASS_PANE));
        }
    }

    @Override
    protected void draw() {
        Player player = Bukkit.getPlayer(target.uuid());
        if (player == null) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < STORAGE_SIZE; i++) {
            set(i, inventory.getItem(HOTBAR_SIZE + i));
        }
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            set(STORAGE_SIZE + i, inventory.getItem(i));
        }
        showWorn(ARMOR_START, inventory.getHelmet());
        showWorn(ARMOR_START + 1, inventory.getChestplate());
        showWorn(ARMOR_START + 2, inventory.getLeggings());
        showWorn(ARMOR_START + 3, inventory.getBoots());
        showWorn(OFF_HAND_SLOT, inventory.getItemInOffHand());

        drawButtons(player);
    }

    private void drawButtons(Player player) {
        Location at = player.getLocation();
        set(47, Items.button(Material.ENDER_CHEST, "Ender chest", Items.hint("Click to look inside")),
                click -> new ItemsMenu(viewer, "Ender chest of " + target.name(),
                        player.getEnderChest().getContents()).open());
        set(49, Items.head(target.uuid(), target.name(), List.of(
                Items.field("Health", String.format(Locale.ROOT, "%.1f", player.getHealth())),
                Items.field("Food", String.valueOf(player.getFoodLevel())),
                Items.field("Level", String.valueOf(player.getLevel())),
                Items.field("Game mode", player.getGameMode().name().toLowerCase(Locale.ROOT)),
                Items.field("Ping", player.getPing() + " ms"),
                Items.field("Position", at.getWorld().getName() + " " + at.getBlockX() + " " + at.getBlockY() + " "
                        + at.getBlockZ()))));
        if (viewer.hasPermission(Permissions.USE)) {
            set(51, Items.button(Material.BLAZE_ROD, "Punish", Items.hint("Click to open their page")),
                    click -> menus.openPunish(viewer, target));
        }
    }

    private void showWorn(int slot, ItemStack item) {
        if (item != null && !item.isEmpty()) {
            set(slot, item);
        }
    }
}
