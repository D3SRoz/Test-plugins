package dev.vigil.packets;

import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.teleport.RelativeFlag;
import com.github.retrooper.packetevents.util.Vector3d;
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
import dev.vigil.core.check.PlayerData;

/** What the server sends, as far as it changes what the client sees or may do. */
final class ServerPackets {
    private ServerPackets() {
    }

    static void handle(PacketSendEvent event, User user, PlayerData data) {
        PacketTypeCommon type = event.getPacketType();
        if (type == PacketType.Play.Server.PING) {
            data.onPingSent(new WrapperPlayServerPing(event).getId(), System.currentTimeMillis());
        } else if (type == PacketType.Play.Server.WINDOW_CONFIRMATION) {
            data.onPingSent(new WrapperPlayServerWindowConfirmation(event).getActionId(), System.currentTimeMillis());
        } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
            WrapperPlayServerEntityRelativeMove move = new WrapperPlayServerEntityRelativeMove(event);
            if (Pings.server263()) {
                EntityPaths.move(data, move.getEntityId(), move.getDelta());
                return;
            }
            data.entityMoved(move.getEntityId(), move.getDeltaX(), move.getDeltaY(), move.getDeltaZ());
        } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
            WrapperPlayServerEntityRelativeMoveAndRotation move = new WrapperPlayServerEntityRelativeMoveAndRotation(event);
            if (Pings.server263()) {
                EntityPaths.move(data, move.getEntityId(), move.getDelta());
                return;
            }
            data.entityMoved(move.getEntityId(), move.getDeltaX(), move.getDeltaY(), move.getDeltaZ());
        } else if (type == PacketType.Play.Server.ENTITY_TELEPORT) {
            teleportEntity(new WrapperPlayServerEntityTeleport(event), data);
        } else if (type == PacketType.Play.Server.ENTITY_POSITION_SYNC) {
            WrapperPlayServerEntityPositionSync sync = new WrapperPlayServerEntityPositionSync(event);
            if (Pings.server263()) {
                EntityPaths.place(data, sync.getId(), sync.getPosition());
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
            Vector3d v = velocity.getVelocity();
            if (velocity.getEntityId() == user.getEntityId()) {
                Pings.surround(event, data.beginVelocity(v.getX(), v.getY(), v.getZ(), false));
            } else if (v.lengthSquared() > 1e-4) {
                data.onEntityPushed(velocity.getEntityId());
            }
        } else if (type == PacketType.Play.Server.VEHICLE_MOVE) {
            data.onVehicleCorrected();
        } else if (type == PacketType.Play.Server.EXPLOSION) {
            Vector3d v = new WrapperPlayServerExplosion(event).getKnockback();
            if (v != null && (v.getX() != 0 || v.getY() != 0 || v.getZ() != 0)) {
                Pings.surround(event, data.beginVelocity(v.getX(), v.getY(), v.getZ(), true));
            }
        } else if (type == PacketType.Play.Server.PLAYER_POSITION_AND_LOOK) {
            Pings.surround(event, data.beginTeleport());
        } else if (type == PacketType.Play.Server.OPEN_WINDOW || type == PacketType.Play.Server.OPEN_HORSE_WINDOW) {
            int id = data.containerOpened();
            event.getTasksAfterSend().add(() -> user.sendPacket(Pings.packet(id)));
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
}
