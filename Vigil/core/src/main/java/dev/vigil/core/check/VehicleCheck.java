package dev.vigil.core.check;

import dev.vigil.core.Text;
import dev.vigil.core.world.BlockTraits;
import dev.vigil.core.world.Environment;

/**
 * Boats and mounts, which the driver's client moves since 1.9. Either must fall when there is nothing around it,
 * and a boat gains little speed from its paddles. How fast a mount may run is not judged.
 */
final class VehicleCheck {
    private static final double SUSPICIOUS = 0.6, MOST_PER_TICK = 0.25;
    private static final double PADDLES = 0.04, TOLERANCE = 0.005;

    private final PlayerData data;
    private int vehicle = -1;
    private double x, y, z, lastDy, lastSpeed;
    private int moves;
    private int lastTick = -1000, excusedUntil;
    /** Blocks gained beyond what is possible, upwards and forwards. */
    private double lifted, pushed;

    VehicleCheck(PlayerData data) {
        this.data = data;
    }

    /** The server moved or pushed the vehicle itself. */
    void excuse(int ping) {
        excusedUntil = data.tick + 20 + ping / 50;
    }

    void reset() {
        vehicle = -1;
    }

    void onMove(double nx, double ny, double nz, Environment env) {
        double dx = nx - x, dy = ny - y, dz = nz - z, speed = Math.hypot(dx, dz);
        x = nx;
        y = ny;
        z = nz;
        if (env.vehicle != vehicle || env.vehicleKind == Environment.NO_VEHICLE || data.tick < excusedUntil) {
            vehicle = env.vehicleKind == Environment.NO_VEHICLE ? -1 : env.vehicle;
            moves = 0;
            lifted = pushed = 0;
        } else if (++moves > 3) {
            judge(env, dy, speed);
        }
        lastTick = data.tick;
        lastDy = dy;
        lastSpeed = speed;
    }

    private void judge(Environment env, double dy, double speed) {
        int seen = env.vehicleSeen;
        if (seen != BlockTraits.AIR) {
            lifted = 0;
        }
        if ((seen & (BlockTraits.BOUNCY | BlockTraits.STICKY)) != 0) {
            pushed = 0;
            return;
        }
        // Delayed packets can carry it far from where the server last looked, to the ground or onto ice.
        if (!env.isNearVehicle(x, y, z, speed + Math.abs(dy))) {
            return;
        }
        boolean boat = env.vehicleKind == Environment.BOAT;
        String name = boat ? "boat " : "mount ";
        if (seen == BlockTraits.AIR) {
            double limit = boat ? lastDy - 0.04 : (lastDy - 0.08) * 0.98;
            lifted = add(lifted, dy - limit - TOLERANCE);
            if (lifted > SUSPICIOUS) {
                lifted = SUSPICIOUS / 2;
                data.flag(CheckType.VEHICLE, 1, name + "dy " + Text.round(dy) + ", limit " + Text.round(limit));
            }
        }
        boolean twice = data.tick == lastTick && data.tickAccurate();
        double limit = lastSpeed * ((seen & (BlockTraits.ICE | BlockTraits.BLUE_ICE)) != 0 ? 0.989 : 0.9) + PADDLES
                + ((seen & BlockTraits.LIQUID) != 0 ? 0.02 : 0) + Math.min(0.3, 0.06 * data.entities.touching(x, y, z));
        pushed = add(pushed, twice ? 0.1 : boat ? speed - limit - TOLERANCE : 0);
        if (pushed > SUSPICIOUS) {
            pushed = SUSPICIOUS / 2;
            data.flag(CheckType.VEHICLE, 1, name + "moved " + Text.round(speed)
                    + (twice ? " twice in a tick" : ", limit " + Text.round(limit)));
        }
    }

    private static double add(double sum, double gain) {
        return gain > 0 ? sum + Math.min(MOST_PER_TICK, gain) : Math.max(0, sum - 0.005);
    }
}
