package dev.vigil.fabric;

import com.github.retrooper.packetevents.PacketEvents;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.vigil.core.BlockTraits;
import dev.vigil.core.CheckType;
import dev.vigil.core.Engine;
import dev.vigil.core.Environment;
import dev.vigil.core.FlagLog;
import dev.vigil.core.Platform;
import dev.vigil.core.Settings;
import dev.vigil.packets.PacketBridge;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Fabric dedicated servers. The engine and packet code are the same as in the plugin. */
public final class VigilMod implements DedicatedServerModInitializer, Platform {
    private static final Logger LOGGER = LoggerFactory.getLogger("Vigil");
    private final Path config = FabricLoader.getInstance().getConfigDir().resolve("vigil.properties");
    private final Set<UUID> muted = ConcurrentHashMap.newKeySet();
    private final Map<Block, Integer> traits = new ConcurrentHashMap<>();
    private volatile MinecraftServer server;
    private Engine engine;

    @Override
    public void onInitializeServer() {
        Settings settings;
        try {
            settings = Settings.load(config);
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
                    engine.update(player.getUUID(), scan(player));
                    bridge.ping(player.getUUID());
                }
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            dispatcher.register(Commands.literal("logs").requires(VigilMod::isStaff).then(logs()));
            dispatcher.register(Commands.literal("vigil").requires(VigilMod::isStaff)
                        .then(Commands.literal("alerts").executes(c -> {
                            UUID uuid = c.getSource().getPlayerOrException().getUUID();
                            boolean nowMuted = muted.add(uuid) || !muted.remove(uuid);
                            return reply(c.getSource(), "Alerts " + (nowMuted ? "off" : "on"));
                        }))
                        .then(Commands.literal("info").then(Commands.argument("player", StringArgumentType.word())
                                .executes(c -> {
                                    String name = StringArgumentType.getString(c, "player");
                                    ServerPlayer target = c.getSource().getServer().getPlayerList().getPlayerByName(name);
                                    return reply(c.getSource(), target == null ? "No such player online"
                                            : name + ": " + engine.describe(target.getUUID()));
                                })))
                        .then(Commands.literal("logs").then(logs()))
                        .then(Commands.literal("checks").executes(c -> {
                            for (CheckType type : CheckType.values()) {
                                reply(c.getSource(), (engine.settings().enabled(type) ? "[on] " : "[off] ")
                                        + type.id + " - " + type.description);
                            }
                            return 1;
                        }))
                        .then(Commands.literal("reload").executes(c -> {
                            try {
                                engine.settings(Settings.load(config));
                                return reply(c.getSource(), "Reloaded");
                            } catch (IOException e) {
                                return reply(c.getSource(), "Reload failed: " + e.getMessage());
                            }
                        })));
        });
        LOGGER.info("Watching with {} checks", CheckType.values().length);
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> logs() {
        return Commands.argument("player", StringArgumentType.word())
                .suggests((c, builder) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), builder))
                .executes(c -> {
                    String name = StringArgumentType.getString(c, "player");
                    if (c.getSource().getEntity() instanceof ServerPlayer viewer && LogScreen.open(viewer, engine, name)) {
                        return 1;
                    }
                    for (String line : engine.logs(name)) {
                        // The console would print the color codes.
                        reply(c.getSource(), c.getSource().isPlayer() ? line : line.replaceAll("\u00a7.", ""));
                    }
                    return 1;
                });
    }

    private static boolean isStaff(CommandSourceStack source) {
        return source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR);
    }

    private static int reply(CommandSourceStack to, String message) {
        to.sendSuccess(() -> Component.literal("Vigil > " + message), false);
        return 1;
    }

    private Environment scan(ServerPlayer player) {
        Environment env = new Environment();
        env.entityId = player.getId();
        env.creative = player.isCreative();
        env.adventure = !player.getAbilities().mayBuild;
        env.canFly = player.getAbilities().mayfly;
        env.unmodelled = player.isPassenger() || player.getAbilities().flying || player.isDeadOrDying()
                || player.isSleeping() || player.isSpectator() || player.isFallFlying() || player.isAutoSpinAttack();
        env.usingItem = player.isUsingItem();
        env.spear = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).getPath().endsWith("_spear");
        env.levitation = player.hasEffect(MobEffects.LEVITATION);
        env.slowFalling = player.hasEffect(MobEffects.SLOW_FALLING);
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        env.sprintSpeed = player.isSprinting() ? speed : speed * 1.3;
        env.entityReach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        env.blockReach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        env.scale = player.getAttributeValue(Attributes.SCALE);
        env.gravity = player.getAttributeValue(Attributes.GRAVITY);
        env.stepHeight = player.getAttributeValue(Attributes.STEP_HEIGHT);
        MobEffectInstance jumpBoost = player.getEffect(MobEffects.JUMP_BOOST);
        env.jumpPower = player.getAttributeValue(Attributes.JUMP_STRENGTH)
                + (jumpBoost == null ? 0 : 0.1 * (jumpBoost.getAmplifier() + 1));
        env.waterEfficiency = player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY);
        env.dolphin = player.hasEffect(MobEffects.DOLPHINS_GRACE);
        ServerLevel level = player.level();
        env.scan((x, y, z) -> level.hasChunk(x >> 4, z >> 4) ? traits(level.getBlockState(new BlockPos(x, y, z)))
                : BlockTraits.OTHER, player.getX(), player.getY(), player.getZ());
        return env;
    }

    private int traits(BlockState state) {
        int found = traits.computeIfAbsent(state.getBlock(),
                block -> BlockTraits.of(BuiltInRegistries.BLOCK.getKey(block).getPath()));
        FluidState fluid = state.getFluidState();
        return fluid.isEmpty() ? found : found | BlockTraits.LIQUID | (fluid.isSource() ? 0 : BlockTraits.FLOWING);
    }

    // ---- Platform ----------------------------------------------------------------------------------------

    @Override
    public void alert(String message) {
        server.execute(() -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!muted.contains(player.getUUID()) && isStaff(player.createCommandSourceStack())) {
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
