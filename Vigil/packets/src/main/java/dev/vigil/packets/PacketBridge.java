package dev.vigil.packets;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientPluginMessage;
import dev.vigil.core.Engine;
import dev.vigil.core.check.PlayerData;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Listens to PacketEvents and hands each packet to the player it belongs to. The same class serves every platform.
 */
public final class PacketBridge extends PacketListenerAbstract {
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
            user.sendPacket(Pings.packet(data.transactions.allocate(null)));
        }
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
            if (Pings.server263()) {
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
            ClientPackets.brand(message.getChannelName(), message.getData(), data);
            return;
        }
        ClientPackets.handle(event, data, System.currentTimeMillis());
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
        ServerPackets.handle(event, user, data);
    }
}
