package dev.vigil.fabric;

import dev.vigil.core.Engine;
import dev.vigil.core.log.LogMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;

/** The /logs menu: a chest that ignores every click except the one that refreshes it. */
final class LogScreen extends ChestMenu {
    private final Engine engine;
    private final String name;

    private LogScreen(int id, Inventory inventory, Engine engine, String name) {
        super(MenuType.GENERIC_9x5, id, inventory, new SimpleContainer(LogMenu.ROWS * 9), LogMenu.ROWS);
        this.engine = engine;
        this.name = name;
    }

    /** Returns false if there is nothing to show. */
    static boolean open(ServerPlayer viewer, Engine engine, String name) {
        LogMenu menu = engine.logMenu(name);
        if (menu == null) {
            return false;
        }
        viewer.openMenu(new SimpleMenuProvider((id, inventory, player) -> {
            LogScreen screen = new LogScreen(id, inventory, engine, name);
            screen.fill(viewer, menu);
            return screen;
        }, Component.literal(menu.title)));
        return true;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (slot == LogMenu.HEAD_SLOT) {
            LogMenu menu = engine.logMenu(name);
            if (menu != null) {
                fill((ServerPlayer) player, menu);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private void fill(ServerPlayer viewer, LogMenu menu) {
        getContainer().clearContent();
        for (LogMenu.Icon icon : menu.icons) {
            ItemStack item = new ItemStack(icon.item == null ? Items.PLAYER_HEAD
                    : BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(icon.item)));
            if (icon.item == null) {
                ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(menu.player);
                if (online != null) {
                    item.set(DataComponents.PROFILE, ResolvableProfile.createResolved(online.getGameProfile()));
                }
            }
            item.set(DataComponents.CUSTOM_NAME, text(icon.name));
            List<Component> lore = new ArrayList<>();
            for (String line : icon.lore) {
                lore.add(text(line));
            }
            item.set(DataComponents.LORE, new ItemLore(lore));
            getContainer().setItem(icon.slot, item);
        }
    }

    /** Names and lore are italic unless told otherwise. */
    private static Component text(String line) {
        return Component.literal(line).withStyle(style -> style.withItalic(false));
    }
}
