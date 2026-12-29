package dev.vigil.bukkit;

import com.github.retrooper.packetevents.PacketEvents;
import dev.vigil.core.CheckType;
import dev.vigil.core.Engine;
import dev.vigil.core.FlagLog;
import dev.vigil.core.Platform;
import dev.vigil.core.Settings;
import dev.vigil.packets.PacketBridge;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Spigot, Paper and Folia from 1.8.8 on, in one jar. */
public final class VigilPlugin extends JavaPlugin implements Listener, Platform {
    private final Set<UUID> muted = ConcurrentHashMap.newKeySet();
    private Tasks tasks;
    private PlayerScanner scanner;
    private Engine engine;
    private FlagLog flags;
    private LogMenus menus;
    private PacketBridge bridge;

    @Override
    public void onEnable() {
        Settings settings;
        try {
            settings = loadSettings();
        } catch (IOException e) {
            getLogger().severe("Cannot read vigil.properties, using defaults: " + e);
            settings = new Settings();
        }
        tasks = new Tasks(this);
        scanner = new PlayerScanner();
        flags = FlagLog.open(getDataFolder().toPath().resolve("flags.tsv"), getLogger()::warning);
        engine = new Engine(this, settings, flags);
        bridge = new PacketBridge(engine);
        PacketEvents.getAPI().getEventManager().registerListener(bridge);
        Bukkit.getPluginManager().registerEvents(this, this);
        menus = new LogMenus(engine);
        Bukkit.getPluginManager().registerEvents(menus, this);
        if (tasks.isFolia()) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                tasks.everyTickFolia(player, () -> tick(player));
            }
        } else {
            Bukkit.getScheduler().runTaskTimer(this, () -> {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    tick(player);
                }
            }, 1L, 1L);
        }
        getLogger().info("Watching with " + CheckType.values().length + " checks" + (tasks.isFolia() ? " on Folia" : "")
                + (settings.punish ? "" : "; punishments are off, see vigil.properties"));
    }

    @Override
    public void onDisable() {
        if (bridge != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(bridge);
        }
        // Folia only disables plugins when it stops, and then this is not every player's own thread.
        if (menus != null && !tasks.isFolia()) {
            menus.closeAll();
        }
        if (flags != null) {
            flags.close();
        }
    }

    private Settings loadSettings() throws IOException {
        return Settings.load(getDataFolder().toPath().resolve("vigil.properties"));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (tasks.isFolia()) {
            Player player = event.getPlayer();
            tasks.everyTickFolia(player, () -> tick(player));
        }
    }

    private void tick(Player player) {
        UUID uuid = player.getUniqueId();
        if (engine.find(uuid) != null) {
            engine.update(uuid, scanner.scan(player));
            bridge.ping(uuid);
        }
    }

    // ---- Platform ----------------------------------------------------------------------------------------

    @Override
    public void alert(String message) {
        tasks.global(() -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.hasPermission("vigil.alerts") && !muted.contains(player.getUniqueId())) {
                    player.sendMessage(message);
                }
            }
        });
    }

    @Override
    public void runCommand(String command) {
        tasks.global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
    }

    @Override
    public void setback(UUID uuid, double x, double y, double z) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            tasks.forPlayer(player, () -> {
                Location at = player.getLocation();
                // Far away means the player has legitimately changed place since.
                if (!player.isDead() && !player.isInsideVehicle()
                        && at.distanceSquared(new Location(at.getWorld(), x, y, z)) < 64 * 64) {
                    tasks.teleport(player, new Location(at.getWorld(), x, y, z, at.getYaw(), at.getPitch()));
                }
            });
        }
    }

    @Override
    public void log(String message) {
        getLogger().info(message);
    }

    // ---- /vigil and /logs ------------------------------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("logs")) {
            if (args.length == 0) {
                reply(sender, "/logs <player>");
            } else {
                logs(sender, args[0]);
            }
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase();
        if (action.equals("alerts") && sender instanceof Player) {
            UUID uuid = ((Player) sender).getUniqueId();
            boolean nowMuted = muted.add(uuid) || !muted.remove(uuid);
            reply(sender, "Alerts " + (nowMuted ? "off" : "on"));
        } else if (action.equals("info") && args.length > 1) {
            Player target = Bukkit.getPlayer(args[1]);
            reply(sender, target == null ? "No such player online"
                    : target.getName() + ": " + engine.describe(target.getUniqueId()));
        } else if (action.equals("logs") && args.length > 1) {
            logs(sender, args[1]);
        } else if (action.equals("checks")) {
            for (CheckType type : CheckType.values()) {
                reply(sender, (engine.settings().enabled(type) ? ChatColor.GREEN : ChatColor.RED) + type.id
                        + ChatColor.GRAY + " - " + type.description);
            }
        } else if (action.equals("reload")) {
            try {
                engine.settings(loadSettings());
                reply(sender, "Reloaded");
            } catch (IOException e) {
                reply(sender, "Reload failed: " + e.getMessage());
            }
        } else {
            reply(sender, "/vigil alerts | info <player> | logs <player> | checks | reload");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1 || command.getName().equals("logs")) {
            // Null offers the names of online players.
            return null;
        }
        List<String> out = new ArrayList<>();
        for (String option : new String[]{"alerts", "info", "logs", "checks", "reload"}) {
            if (option.startsWith(args[0].toLowerCase())) {
                out.add(option);
            }
        }
        return out;
    }

    private void logs(CommandSender to, String player) {
        if (to instanceof Player && menus.open((Player) to, player)) {
            return;
        }
        for (String line : engine.logs(player)) {
            reply(to, line);
        }
    }

    private static void reply(CommandSender to, String message) {
        to.sendMessage(ChatColor.RED + "Vigil " + ChatColor.DARK_GRAY + "> " + ChatColor.WHITE + message);
    }
}
