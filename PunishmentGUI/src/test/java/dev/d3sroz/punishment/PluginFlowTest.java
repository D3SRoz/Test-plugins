package dev.d3sroz.punishment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.d3sroz.punishment.gui.Menu;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Drives the real plugin the way staff do: commands, clicks and chat. */
class PluginFlowTest {

    private static final String SHARED_IP = "203.0.113.77";

    private ServerMock server;
    private PunishmentPlugin plugin;
    private PlayerMock staff;

    @BeforeEach
    void start() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(PunishmentPlugin.class);
        staff = server.addPlayer("Staff");
        staff.setOp(true);
    }

    @AfterEach
    void stop() {
        MockBukkit.unmock();
    }

    @Test
    void bansWithProofThenBlocksLoginThenLiftsIt() throws Exception {
        PlayerMock target = server.addPlayer("Griefer");
        UUID id = target.getUniqueId();

        staff.performCommand("punish Griefer");
        click("Ban", ClickType.LEFT);
        click("Griefing", ClickType.LEFT);
        click("Add proof link", ClickType.LEFT);
        chat("https://imgur.com/a/proof");
        awaitTitle("Confirm ban");
        click("Confirm", ClickType.LEFT);
        await("target is kicked", () -> !target.isOnline());

        AsyncPlayerPreLoginEvent login = login(id, "Griefer", "198.51.100.1");
        assertEquals(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, login.getLoginResult());
        assertTrue(text(login.kickMessage()).contains("Griefing"));

        staff.performCommand("history griefer");
        awaitTitle("History of Griefer");
        click("Ban #1", ClickType.LEFT);
        awaitTitle("Ban #1 proof");
        assertTrue(menuText().contains("https://imgur.com/a/proof"));

        staff.performCommand("unban Griefer appealed");
        await("ban is lifted", () -> login(id, "Griefer", "198.51.100.1").getLoginResult()
                == AsyncPlayerPreLoginEvent.Result.ALLOWED);
    }

    @Test
    void mutesBlockChatAndMessagingCommands() {
        PlayerMock target = server.addPlayer("Loud");
        staff.performCommand("punish Loud");
        click("Mute", ClickType.LEFT);
        click("Advertising", ClickType.LEFT);
        click("10 minutes", ClickType.LEFT);
        click("Confirm", ClickType.LEFT);
        await("chat is blocked", () -> chatAs(target, "hello").isCancelled());

        PlayerCommandPreprocessEvent whisper = new PlayerCommandPreprocessEvent(target, "/minecraft:msg Staff hi");
        server.getPluginManager().callEvent(whisper);
        assertTrue(whisper.isCancelled());
        PlayerCommandPreprocessEvent harmless = new PlayerCommandPreprocessEvent(target, "/spawn");
        server.getPluginManager().callEvent(harmless);
        assertFalse(harmless.isCancelled());

        staff.performCommand("unmute Loud");
        await("chat works again", () -> !chatAs(target, "hello").isCancelled());
    }

    @Test
    void editorAddsChangesAndRemovesDurations() throws Exception {
        Path file = plugin.getDataFolder().toPath().resolve("durations.yml");
        staff.performCommand("punisheditor");
        click("Ban durations", ClickType.LEFT);

        click("Add duration", ClickType.LEFT);
        chat("2d12h");
        awaitTitle("Edit ban durations");
        assertTrue(menuText().contains("2 days 12 hours"));
        assertTrue(Files.readString(file).contains("2d12h"));

        click("2 days 12 hours", ClickType.LEFT);
        chat("5d");
        awaitTitle("Edit ban durations");
        assertTrue(menuText().contains("5 days"));
        assertFalse(menuText().contains("2 days 12 hours"));

        click("5 days", ClickType.SHIFT_RIGHT);
        await("5 days is removed", () -> !menuText().contains("5 days"));
        assertFalse(Files.readString(file).contains("5d"));

        click("Add duration", ClickType.LEFT);
        chat("banana");
        awaitTitle("Edit ban durations");
        assertFalse(Files.readString(file).contains("banana"));
    }

    @Test
    void reasonAddedInTheEditorSetsTheBanDuration() throws Exception {
        PlayerMock target = server.addPlayer("Hacker");
        Path file = plugin.getDataFolder().toPath().resolve("reasons.yml");
        staff.performCommand("punisheditor");
        click("Ban reasons", ClickType.LEFT);
        click("Add reason", ClickType.LEFT);
        chat("X-ray texture pack");
        click("14 days", ClickType.LEFT);
        awaitTitle("Edit ban reasons");
        assertTrue(menuText().contains("X-ray texture pack\nDuration: 14 days"));

        staff.performCommand("punisheditor reload"); // Proves it was saved, not just remembered.
        staff.performCommand("punish Hacker");
        click("Ban", ClickType.LEFT);
        click("X-ray texture pack", ClickType.LEFT);
        awaitTitle("Confirm ban");
        assertTrue(menuText().contains("Duration: 14 days"));
        click("Confirm", ClickType.LEFT);
        await("target is kicked", () -> !target.isOnline());

        staff.performCommand("punisheditor");
        click("Ban reasons", ClickType.LEFT);
        click("X-ray texture pack", ClickType.LEFT);
        chat("X-ray");
        awaitTitle("Edit ban reasons");
        click("X-ray", ClickType.RIGHT);
        click("Let staff choose", ClickType.LEFT);
        awaitTitle("Edit ban reasons");
        assertTrue(menuText().contains("X-ray\nDuration: Staff choose"));
        click("X-ray", ClickType.SHIFT_RIGHT);
        await("reason is removed", () -> !menuText().contains("X-ray"));
        assertFalse(Files.readString(file).contains("X-ray"));
    }

    @Test
    void reasonsFromTheOldConfigAreKept() throws Exception {
        Path folder = plugin.getDataFolder().toPath();
        Files.delete(folder.resolve("reasons.yml"));
        Files.writeString(folder.resolve("config.yml"), "reasons:\n  BAN: [My own rule]\n");
        staff.performCommand("punisheditor reload");
        staff.performCommand("punisheditor reload");
        staff.performCommand("punisheditor");
        click("Ban reasons", ClickType.LEFT);
        assertTrue(menuText().contains("My own rule"));
        assertFalse(menuText().contains("Griefing"));
    }

    @Test
    void messagesMissingFromAnOlderFileUseTheDefaults() throws Exception {
        Files.writeString(plugin.getDataFolder().toPath().resolve("messages.yml"), "prefix: \"[Mine] \"\n");
        staff.performCommand("punisheditor reload");
        String last = null;
        for (Component next = staff.nextComponentMessage(); next != null; next = staff.nextComponentMessage()) {
            last = text(next);
        }
        assertEquals("[Mine] Configuration reloaded.", last);
    }

    @Test
    void altsAreLinkedWithoutRevealingOrStoringAddresses() throws Exception {
        PlayerMock main = server.addPlayer("MainAcc");
        login(main.getUniqueId(), "MainAcc", SHARED_IP);
        login(UUID.randomUUID(), "SecondAcc", SHARED_IP);
        login(UUID.randomUUID(), "Stranger", "198.51.100.200");

        staff.performCommand("alts MainAcc");
        awaitTitle("Alts of MainAcc");
        String shown = menuText();
        assertTrue(shown.contains("SecondAcc"));
        assertFalse(shown.contains("Stranger"));
        assertFalse(shown.contains(SHARED_IP));

        try (Stream<Path> files = Files.walk(plugin.getDataFolder().toPath())) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String content = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                assertFalse(content.contains(SHARED_IP), file + " contains the address");
            }
        }
    }

    @Test
    void playersWithoutPermissionGetNothing() {
        PlayerMock nobody = server.addPlayer("Nobody");
        for (String command : new String[] {"punish Staff", "alts Staff", "history Staff", "punisheditor"}) {
            nobody.performCommand(command);
        }
        settle();
        Inventory open = nobody.getOpenInventory().getTopInventory();
        assertFalse(open != null && open.getHolder() instanceof Menu);
    }

    @Test
    void banNeedsProofWhenConfigured() throws Exception {
        plugin.getConfig().set("proof.required-for", List.of("BAN"));
        plugin.saveConfig();
        staff.performCommand("punisheditor reload");
        PlayerMock target = server.addPlayer("Cheater");
        staff.performCommand("punish Cheater");
        click("Ban", ClickType.LEFT);
        click("Ban evasion", ClickType.LEFT);
        click("Confirm", ClickType.LEFT);
        settle();
        assertTrue(target.isOnline());
        assertTrue(menuText().contains("Add a proof link first"));
    }

    // --- Helpers -----------------------------------------------------------

    /** Clicks the menu item with this name, waiting for it to appear. */
    private void click(String name, ClickType type) {
        await("button '" + name + "'", () -> slotOf(name) >= 0);
        staff.simulateInventoryClick(staff.getOpenInventory(), type, slotOf(name));
        server.getScheduler().performTicks(2);
    }

    private int slotOf(String name) {
        Inventory menu = staff.getOpenInventory().getTopInventory();
        if (menu == null) {
            return -1;
        }
        for (int slot = 0; slot < menu.getSize(); slot++) {
            ItemStack item = menu.getItem(slot);
            if (item != null && item.hasItemMeta() && item.getItemMeta().hasDisplayName()
                    && text(item.getItemMeta().displayName()).equals(name)) {
                return slot;
            }
        }
        return -1;
    }

    private String menuText() {
        StringBuilder out = new StringBuilder();
        if (staff.getOpenInventory().getTopInventory() == null) {
            return "";
        }
        for (ItemStack item : staff.getOpenInventory().getTopInventory().getContents()) {
            if (item != null && item.hasItemMeta()) {
                out.append(text(item.getItemMeta().displayName())).append('\n');
                if (item.getItemMeta().lore() != null) {
                    item.getItemMeta().lore().forEach(line -> out.append(text(line)).append('\n'));
                }
            }
        }
        return out.toString();
    }

    private void awaitTitle(String title) {
        await("menu '" + title + "'", () -> text(staff.getOpenInventory().title()).equals(title));
    }

    private void chat(String message) {
        assertTrue(chatAs(staff, message).isCancelled(), "prompt answers must not reach public chat");
        server.getScheduler().performTicks(2);
    }

    private AsyncChatEvent chatAs(PlayerMock player, String message) {
        Component text = Component.text(message);
        AsyncChatEvent event = new AsyncChatEvent(true, player, new HashSet<>(Set.of(staff)),
                ChatRenderer.defaultRenderer(), text, text,
                SignedMessage.system(message, text));
        CompletableFuture.runAsync(() -> server.getPluginManager().callEvent(event)).join();
        return event;
    }

    private AsyncPlayerPreLoginEvent login(UUID id, String name, String ip) {
        try {
            InetAddress address = InetAddress.getByName(ip);
            AsyncPlayerPreLoginEvent event = new AsyncPlayerPreLoginEvent(name, address, address, id, false,
                    server.createProfile(id, name));
            CompletableFuture.runAsync(() -> server.getPluginManager().callEvent(event)).join();
            return event;
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void settle() {
        for (int i = 0; i < 10; i++) {
            pause();
        }
    }

    private void await(String what, BooleanSupplier condition) {
        for (int i = 0; i < 150; i++) {
            if (condition.getAsBoolean()) {
                return;
            }
            pause();
        }
        throw new AssertionError("Timed out waiting for " + what + "; menu shows:\n" + menuText());
    }

    private void pause() {
        server.getScheduler().performOneTick();
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String text(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component);
    }
}
