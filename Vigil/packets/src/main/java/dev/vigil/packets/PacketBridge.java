package dev.vigil.packets;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.teleport.RelativeFlag;
import com.github.retrooper.packetevents.protocol.vector.positionpath.PositionPath;
import com.github.retrooper.packetevents.protocol.vector.positionpath.SteppedPositionPath;
import com.github.retrooper.packetevents.protocol.vector.vecdelta.VecDelta;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerAbilities;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPong;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientWindowConfirmation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerExplosion;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPing;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnPlayer;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowConfirmation;
import dev.vigil.core.Engine;
import dev.vigil.core.PlayerData;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Turns PacketEvents packets into engine calls. The same class serves every platform. */
public final class PacketBridge extends PacketListenerAbstract {
    private static final int PROTOCOL_26_3 = 777;

    private final Engine engine;
    private final Map<UUID, User> users = new ConcurrentHashMap<>();

    public PacketBridge(Engine engine) {
        // Late enough to see what other plugins cancelled or changed.
        super(PacketListenerPriority.HIGHEST);
        this.engine = engine;
    }

    /** Call once per server tick for each player. */
    public void ping(UUID uuid) {
        PlayerData data = engine.find(uuid);
        User user = users.get(uuid);
        if (data != null && user != null) {
            user.sendPacket(pingPacket(data.transactions.allocate(null)));
        }
    }

    private static PacketWrapper<?> pingPacket(int id) {
        return PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_17)
                ? new WrapperPlayServerPing(id)
                : new WrapperPlayServerWindowConfirmation(0, (short) id, false);
    }

    /** By number, so PacketEvents builds that do not know 26.3 still load this class. */
    private static boolean server263() {
        return PacketEvents.getAPI().getServerManager().getVersion().getProtocolVersion() >= PROTOCOL_26_3;
    }

    /** The state for this connection. Null if untracked, or if a newer connection has taken over the player. */
    private PlayerData data(User user, boolean joining) {
        UUID uuid = user == null ? null : user.getUUID();
        if (uuid == null) {
            return null;
        }
        User known = users.get(uuid);
        if (known == user) {
            return engine.find(uuid);
        }
        if (known != null) {
            if (!joining) {
                return null;
            }
            engine.remove(uuid);
        }
        PlayerData data = engine.player(uuid, user.getName(), user.getClientVersion().getProtocolVersion());
        if (data != null) {
            if (server263()) {
                data.expectPositionInConfirm();
            }
            users.put(uuid, user);
        }
        return data;
    }

    @Override
    public void onUserDisconnect(UserDisconnectEvent event) {
        UUID uuid = event.getUser().getUUID();
        // A quick rejoin may already have replaced this connection.
        if (uuid != null && users.remove(uuid, event.getUser())) {
            engine.remove(uuid);
        }
    }

    // ---- From the client ---------------------------------------------------------------------------------

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        PacketTypeCommon type = event.getPacketType();
        boolean earlyBrand = type == PacketType.Configuration.Client.PLUGIN_MESSAGE;
        if (!earlyBrand && !(type instanceof PacketType.Play.Client)) {
            return;
        }
        PlayerData data = data(event.getUser(), false);
        if (data == null) {
            return;
        }
        if (earlyBrand) {
            // Since 1.20.2 the brand arrives before the player is in the world.
            WrapperConfigClientPluginMessage message = new WrapperConfigClientPluginMessage(event);
            brand(message.getChannelName(), message.getData(), data);
            return;
        }
        long now = System.currentTimeMillis();
        if (WrapperPlayClientPlayerFlying.isFlying(type)) {
            WrapperPlayClientPlayerFlying move = new WrapperPlayClientPlayerFlying(event);
            Location at = move.getLocation();
            data.onMove(move.hasPositionChanged(), move.hasRotationChanged(), move.isOnGround(),
                    at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch(), now);
        } else if (type == PacketType.Play.Client.TELEPORT_CONFIRM) {
            if (server263()) {
                WrapperPlayClientTeleportConfirm at = new WrapperPlayClientTeleportConfirm(event);
                data.onTeleportConfirm(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
            }
        } else if (type == PacketType.Play.Client.CLIENT_TICK_END) {
            data.onTickEnd(now);
        } else if (type == PacketType.Play.Client.PONG) {
            if (data.onPingAnswer(new WrapperPlayClientPong(event).getId(), now)) {
                event.setCancelled(true);
            }
        } else if (type == PacketType.Play.Client.WINDOW_CONFIRMATION) {
            if (data.onPingAnswer(new WrapperPlayClientWindowConfirmation(event).getActionId(), now)) {
                event.setCancelled(true);
            }
        } else if (type == PacketType.Play.Client.ATTACK) {
            // 26.1 and newer send attacks separately from other interactions.
            attack(event, data, new WrapperPlayClientAttack(event).getEntityId(), now);
        } else if (type == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity use = new WrapperPlayClientInteractEntity(event);
            if (use.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                attack(event, data, use.getEntityId(), now);
            }
        } else if (type == PacketType.Play.Client.ANIMATION) {
            data.onSwing(now);
        } else if (type == PacketType.Play.Client.PLAYER_DIGGING) {
            dig(new WrapperPlayClientPlayerDigging(event), data);
        } else if (type == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            WrapperPlayClientPlayerBlockPlacement place = new WrapperPlayClientPlayerBlockPlacement(event);
            Vector3i at = place.getBlockPosition();
            data.onPlace(place.getFaceId(), at.getX(), at.getY(), at.getZ());
        } else if (type == PacketType.Play.Client.USE_ITEM) {
            data.onUseItem();
        } else if (type == PacketType.Play.Client.HELD_ITEM_CHANGE) {
            data.onHeldSlot(new WrapperPlayClientHeldItemChange(event).getSlot());
        } else if (type == PacketType.Play.Client.PLAYER_ABILITIES) {
            data.onAbilities(new WrapperPlayClientPlayerAbilities(event).isFlying());
        } else if (type == PacketType.Play.Client.CLOSE_WINDOW) {
            data.onClientCloseWindow();
        } else if (type == PacketType.Play.Client.PLUGIN_MESSAGE) {
            WrapperPlayClientPluginMessage message = new WrapperPlayClientPluginMessage(event);
            brand(message.getChannelName(), message.getData(), data);
        } else if ("PUNCH".equals(type.getName())) {
            // 26.3 renamed the swing packet. Matched by name so older PacketEvents builds still load this class.
            data.onSwing(now);
        }
    }

    private static void attack(PacketReceiveEvent event, PlayerData data, int target, long now) {
        if (data.onAttack(target, now)) {
            event.setCancelled(true);
        }
    }

    private static void dig(WrapperPlayClientPlayerDigging dig, PlayerData data) {
        Vector3i at = dig.getBlockPosition();
        switch (dig.getAction()) {
            case START_DIGGING:
                data.onDig(true, false, false, at.getX(), at.getY(), at.getZ());
                break;
            case FINISHED_DIGGING:
                data.onDig(false, true, false, at.getX(), at.getY(), at.getZ());
                break;
            case CANCELLED_DIGGING:
                data.onDigCancelled();
                break;
            case RELEASE_USE_ITEM:
                data.onDig(false, false, true, 0, 0, 0);
                break;
            default:
                break;
        }
    }

    private static void brand(String channel, byte[] raw, PlayerData data) {
        if (channel == null || !channel.equals("MC|Brand") && !channel.equals("minecraft:brand")) {
            return;
        }
        // The first byte is the length prefix of a short string.
        if (raw != null && raw.length > 1 && raw.length < 256) {
            data.onBrand(new String(raw, 1, raw.length - 1, StandardCharsets.UTF_8));
        }
    }

    // ---- To the client -----------------------------------------------------------------------------------

    @Override
    public void onPacketSend(PacketSendEvent event) {
        PacketTypeCommon type = event.getPacketType();
        if (!(type instanceof PacketType.Play.Server) || event.isCancelled()) {
            return;
        }
        User user = event.getUser();
        PlayerData data = data(user, type == PacketType.Play.Server.JOIN_GAME);
        if (data == null) {
            return;
        }
        if (type == PacketType.Play.Server.PING) {
            data.onPingSent(new WrapperPlayServerPing(event).getId(), System.currentTimeMillis());
        } else if (type == PacketType.Play.Server.WINDOW_CONFIRMATION) {
            data.onPingSent(new WrapperPlayServerWindowConfirmation(event).getActionId(), System.currentTimeMillis());
        } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
            WrapperPlayServerEntityRelativeMove move = new WrapperPlayServerEntityRelativeMove(event);
            if (server263()) {
                Paths.move(data, move.getEntityId(), move.getDelta());
                return;
            }
            data.entityMoved(move.getEntityId(), move.getDeltaX(), move.getDeltaY(), move.getDeltaZ());
        } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
            WrapperPlayServerEntityRelativeMoveAndRotation move = new WrapperPlayServerEntityRelativeMoveAndRotation(event);
            if (server263()) {
                Paths.move(data, move.getEntityId(), move.getDelta());
                return;
            }
            data.entityMoved(move.getEntityId(), move.getDeltaX(), move.getDeltaY(), move.getDeltaZ());
        } else if (type == PacketType.Play.Server.ENTITY_TELEPORT) {
            teleportEntity(new WrapperPlayServerEntityTeleport(event), data);
        } else if (type == PacketType.Play.Server.ENTITY_POSITION_SYNC) {
            WrapperPlayServerEntityPositionSync sync = new WrapperPlayServerEntityPositionSync(event);
            if (server263()) {
                Paths.place(data, sync.getId(), sync.getPosition());
                return;
            }
            Vector3d at = sync.getValues().getPosition();
            data.entityPlaced(sync.getId(), at.getX(), at.getY(), at.getZ());
        } else if (type == PacketType.Play.Server.SPAWN_PLAYER) {
            WrapperPlayServerSpawnPlayer spawn = new WrapperPlayServerSpawnPlayer(event);
            Vector3d at = spawn.getPosition();
            data.entitySpawned(spawn.getEntityId(), "PLAYER", at.getX(), at.getY(), at.getZ());
        } else if (type == PacketType.Play.Server.SPAWN_ENTITY) {
            WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(event);
            Vector3d at = spawn.getPosition();
            String name = spawn.getEntityType() == null ? "UNKNOWN" : spawn.getEntityType().getName().getKey();
            data.entitySpawned(spawn.getEntityId(), name, at.getX(), at.getY(), at.getZ());
        } else if (type == PacketType.Play.Server.DESTROY_ENTITIES) {
            for (int id : new WrapperPlayServerDestroyEntities(event).getEntityIds()) {
                data.entityRemoved(id);
            }
        } else if (type == PacketType.Play.Server.ENTITY_VELOCITY) {
            WrapperPlayServerEntityVelocity velocity = new WrapperPlayServerEntityVelocity(event);
            if (velocity.getEntityId() == user.getEntityId()) {
                Vector3d v = velocity.getVelocity();
                surround(event, data.beginVelocity(v.getX(), v.getY(), v.getZ(), false));
            }
        } else if (type == PacketType.Play.Server.EXPLOSION) {
            Vector3d v = new WrapperPlayServerExplosion(event).getKnockback();
            if (v != null && (v.getX() != 0 || v.getY() != 0 || v.getZ() != 0)) {
                surround(event, data.beginVelocity(v.getX(), v.getY(), v.getZ(), true));
            }
        } else if (type == PacketType.Play.Server.PLAYER_POSITION_AND_LOOK) {
            surround(event, data.beginTeleport());
        } else if (type == PacketType.Play.Server.OPEN_WINDOW || type == PacketType.Play.Server.OPEN_HORSE_WINDOW) {
            int id = data.containerOpened();
            event.getTasksAfterSend().add(() -> user.sendPacket(pingPacket(id)));
        } else if (type == PacketType.Play.Server.CLOSE_WINDOW) {
            data.onServerCloseWindow();
        } else if (type == PacketType.Play.Server.HELD_ITEM_CHANGE) {
            data.onServerSlot();
        } else if (type == PacketType.Play.Server.RESPAWN || type == PacketType.Play.Server.JOIN_GAME) {
            data.onWorldChange();
        } else if ("ADD_ENTITY_MOTION".equals(type.getName())) {
            // 26.4 can push players this way. Not modelled, so give the benefit of the doubt.
            data.onUnknownPush();
        }
    }

    private static void teleportEntity(WrapperPlayServerEntityTeleport teleport, PlayerData data) {
        Vector3d at = teleport.getPosition();
        RelativeFlag flags = teleport.getRelativeFlags();
        boolean relative = flags != null && (flags.has(RelativeFlag.X) || flags.has(RelativeFlag.Y) || flags.has(RelativeFlag.Z));
        if (relative) {
            data.entityRemoved(teleport.getEntityId());
        } else {
            data.entityPlaced(teleport.getEntityId(), at.getX(), at.getY(), at.getZ());
        }
    }

    /**
     * 26.3 servers send a path the client follows step by step, not just its end, and the entity may be hit
     * anywhere along it. A class of its own because PacketEvents before 2.14 lacks these types.
     */
    private static final class Paths {
        static void move(PlayerData data, int id, VecDelta delta) {
            PositionPath path = delta.applyAsPath(Vector3d.zero());
            if (!(path instanceof SteppedPositionPath)) {
                Vector3d by = path.getEndPosition();
                data.entityMoved(id, by.getX(), by.getY(), by.getZ());
                return;
            }
            Vector3d from = Vector3d.zero();
            int ticks = 0;
            for (SteppedPositionPath.Step step : ((SteppedPositionPath) path).getSteps()) {
                Vector3d to = step.position();
                ticks += step.tickOffset();
                data.entityMoved(id, to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ(), ticks);
                from = to;
            }
        }

        static void place(PlayerData data, int id, PositionPath path) {
            if (!(path instanceof SteppedPositionPath)) {
                Vector3d at = path.getEndPosition();
                data.entityPlaced(id, at.getX(), at.getY(), at.getZ());
                return;
            }
            int ticks = 0;
            for (SteppedPositionPath.Step step : ((SteppedPositionPath) path).getSteps()) {
                ticks += step.tickOffset();
                data.entityPlaced(id, step.x(), step.y(), step.z(), ticks);
            }
        }
    }

    /** Writes one ping before the current packet and one after it. */
    private static void surround(PacketSendEvent event, int[] ids) {
        User user = event.getUser();
        user.writePacket(pingPacket(ids[0]));
        event.getTasksAfterSend().add(() -> user.sendPacket(pingPacket(ids[1])));
    }
}
