package dev.vigil.packets;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientEntityAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerAbilities;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPong;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientVehicleMove;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientWindowConfirmation;
import dev.vigil.core.check.PlayerData;

import java.nio.charset.StandardCharsets;

/** What the client sends. */
final class ClientPackets {
    private ClientPackets() {
    }

    static void handle(PacketReceiveEvent event, PlayerData data, long now) {
        PacketTypeCommon type = event.getPacketType();
        if (WrapperPlayClientPlayerFlying.isFlying(type)) {
            WrapperPlayClientPlayerFlying move = new WrapperPlayClientPlayerFlying(event);
            Location at = move.getLocation();
            data.onMove(move.hasPositionChanged(), move.hasRotationChanged(), move.isOnGround(),
                    at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch(), now);
        } else if (type == PacketType.Play.Client.TELEPORT_CONFIRM) {
            if (Pings.server263()) {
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
        } else if (type == PacketType.Play.Client.VEHICLE_MOVE) {
            Vector3d at = new WrapperPlayClientVehicleMove(event).getPosition();
            data.onVehicleMove(at.getX(), at.getY(), at.getZ());
        } else if (type == PacketType.Play.Client.ENTITY_ACTION) {
            if (new WrapperPlayClientEntityAction(event).getAction()
                    == WrapperPlayClientEntityAction.Action.START_FLYING_WITH_ELYTRA) {
                data.onGlideStart();
            }
        } else if (type == PacketType.Play.Client.PLAYER_ABILITIES) {
            data.onAbilities(new WrapperPlayClientPlayerAbilities(event).isFlying());
        } else if (type == PacketType.Play.Client.CLICK_WINDOW) {
            WrapperPlayClientClickWindow click = new WrapperPlayClientClickWindow(event);
            data.onWindowClick(click.getWindowId(), click.getSlot(),
                    click.getWindowClickType() == WrapperPlayClientClickWindow.WindowClickType.QUICK_MOVE);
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

    static void brand(String channel, byte[] raw, PlayerData data) {
        if (channel == null || !channel.equals("MC|Brand") && !channel.equals("minecraft:brand")) {
            return;
        }
        // The first byte is the length prefix of a short string.
        if (raw != null && raw.length > 1 && raw.length < 256) {
            data.onBrand(new String(raw, 1, raw.length - 1, StandardCharsets.UTF_8));
        }
    }
}
