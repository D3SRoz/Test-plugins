package dev.vigil.fabric;

import com.github.retrooper.packetevents.PacketEvents;
import dev.vigil.core.Engine;
import dev.vigil.core.Platform;
import dev.vigil.core.Settings;
import dev.vigil.core.check.CheckType;
import dev.vigil.core.log.FlagLog;
import dev.vigil.packets.PacketBridge;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Fabric dedicated servers. The engine and packet code are the same as in the plugin. */
public final class VigilMod implements DedicatedServerModInitializer, Platform {
    private static final Logger LOGGER = LoggerFactory.getLogger("Vigil");
    private final Path config = FabricLoader.getInstance().getConfigDir().resolve("vigil.properties");
    private final Set<UUID> muted = ConcurrentHashMap.newKeySet();
    private final PlayerScanner scanner = new PlayerScanner();
    private volatile MinecraftServer server;
    private Engine engine;

    @Override
    public void onInitializeServer() {
        Settings settings;
        try {
            settings = loadSettings();
        } catch (IOException e) {
            LOGGER.error("Cannot read {}, using defaults", config, e);
            settings = new Settings();
        }
        FlagLog flags = FlagLog.open(config.resolveSibling("vigil-flags.tsv"), LOGGER::warn);
        engine = new Engine(this, settings, flags);
        PacketBridge bridge = new PacketBridge(engine);
        ServerLifecycleEvents.SERVER_STARTING.register(starting -> {
            server = starting;
            PacketEvents.getAPI().getEventManager().registerListener(bridge);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> flags.close());
        ServerTickEvents.END_SERVER_TICK.register(ticking -> {
            for (ServerPlayer player : ticking.getPlayerList().getPlayers()) {
                if (engine.find(player.getUUID()) != null) {
                    engine.update(player.getUUID(), scanner.scan(player));
                    bridge.ping(player.getUUID());
                }
            }
        });
        VigilCommands commands = new VigilCommands(this, engine);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> commands.register(dispatcher));
        LOGGER.info("Watching with {} checks", CheckType.values().length);
    }

    Settings loadSettings() throws IOException {
        return Settings.load(config);
    }

    /** Returns whether the player gets no alerts from now on. */
    boolean toggleAlerts(UUID uuid) {
        return muted.add(uuid) || !muted.remove(uuid);
    }

    // ---- Platform ----------------------------------------------------------------------------------------

    @Override
    public void alert(String message) {
        server.execute(() -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!muted.contains(player.getUUID()) && VigilCommands.isStaff(player.createCommandSourceStack())) {
                    player.sendSystemMessage(Component.literal(message));
                }
            }
        });
    }

    @Override
    public void runCommand(String command) {
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    @Override
    public void setback(UUID uuid, double x, double y, double z) {
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && player.isAlive() && !player.isPassenger() && player.distanceToSqr(x, y, z) < 64 * 64) {
                player.teleportTo(x, y, z);
            }
        });
    }

    @Override
    public void log(String message) {
        LOGGER.info(message);
    }
}
