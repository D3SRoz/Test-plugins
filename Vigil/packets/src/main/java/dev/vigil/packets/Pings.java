package dev.vigil.packets;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPing;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowConfirmation;
import dev.vigil.core.Protocol;

/** Vigil's own pings, in the packet type the server version has. */
final class Pings {
    private Pings() {
    }

    static PacketWrapper<?> packet(int id) {
        return PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_17)
                ? new WrapperPlayServerPing(id)
                : new WrapperPlayServerWindowConfirmation(0, (short) id, false);
    }

    /** By number, so PacketEvents builds that do not know 26.3 still load this class. */
    static boolean server263() {
        return PacketEvents.getAPI().getServerManager().getVersion().getProtocolVersion() >= Protocol.V26_3;
    }

    /** Writes one ping before the current packet and one after it. */
    static void surround(PacketSendEvent event, int[] ids) {
        User user = event.getUser();
        user.writePacket(packet(ids[0]));
        event.getTasksAfterSend().add(() -> user.sendPacket(packet(ids[1])));
    }
}
