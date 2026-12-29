package dev.vigil.packets;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.vector.positionpath.PositionPath;
import com.github.retrooper.packetevents.protocol.vector.positionpath.SteppedPositionPath;
import com.github.retrooper.packetevents.protocol.vector.vecdelta.VecDelta;
import com.github.retrooper.packetevents.util.Vector3d;
import dev.vigil.core.check.PlayerData;

/**
 * 26.3 servers send a path the client follows step by step, not just its end, and the entity may be hit
 * anywhere along it. A class of its own because PacketEvents before 2.14 lacks these types.
 */
final class EntityPaths {
    private EntityPaths() {
    }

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
