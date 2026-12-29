package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Text;
import dev.vigil.core.world.Environment;

/**
 * Where the player steers, not how fast they go: {@link MovementCheck} limits the speed. What a tick adds to the
 * motion kept from the last one is what the keys did, and that is small in the air and points forward in a sprint.
 */
final class DirectionCheck {
    private static final double AIR_FRICTION = 0.91, GROUND_FRICTION = 0.6 * 0.91;
    private static final double AIR_STEERING = 0.026;

    private final PlayerData data;
    private double lastDx, lastDz;
    /** Ticks in a row with nothing around that steers the player, and with every move reported. */
    private int clear;
    private double strafe, sprint;

    DirectionCheck(PlayerData data) {
        this.data = data;
    }

    void reset() {
        clear = 0;
    }

    void onTick(Environment env) {
        clear = data.inTheOpen(env) ? clear + 1 : 0;
        if (clear > 2 && env.covers(data.x, data.y, data.z)) {
            if (!data.lastGround && !data.lastLastGround) {
                air();
            } else if (data.ground && data.lastGround && data.lastLastGround) {
                ground(env);
            }
        }
        lastDx = data.dx;
        lastDz = data.dz;
    }

    /**
     * What the keys added this tick. Hitting, soul sand and the like may have eaten any part of the old motion,
     * so the part that explains the tick best is taken.
     */
    private double[] steering(double friction) {
        double keptX = lastDx * friction, keptZ = lastDz * friction;
        double length = keptX * keptX + keptZ * keptZ;
        double part = length == 0 ? 0 : Math.max(0, Math.min(1, (data.dx * keptX + data.dz * keptZ) / length));
        return new double[]{data.dx - keptX * part, data.dz - keptZ * part};
    }

    private void air() {
        double[] by = steering(AIR_FRICTION);
        double steered = Math.hypot(by[0], by[1]);
        double limit = AIR_STEERING + (data.protocol < Protocol.V1_18_2 ? 0.012 : 0.006);
        if (steered > limit) {
            strafe += Math.min(2, 0.8 + (steered - limit) * 10);
            if (strafe > 5) {
                data.flag(CheckType.STRAFE, 1, "steered " + Text.round(steered) + ", limit " + Text.round(limit));
                strafe = 3;
            }
        } else {
            strafe = Math.max(0, strafe - 0.05);
        }
    }

    private void ground(Environment env) {
        double[] slip = env.terrain.slipperiness(data.x - data.dx, data.y, data.z - data.dz, 0.3 * env.scale);
        double[] by = steering(GROUND_FRICTION);
        double steered = Math.hypot(by[0], by[1]);
        // More than walking can add, so this is a sprint, and a sprint never goes more than 45 degrees sideways.
        if (slip[1] > 0.6 || steered < env.sprintSpeed / 1.3 * 1.08 + 0.004) {
            sprint = Math.max(0, sprint - 0.05);
            return;
        }
        double heading = Math.toDegrees(Math.atan2(-by[0], by[1]));
        double off = Math.abs(((heading - data.yaw) % 360 + 540) % 360 - 180);
        if (off > 65) {
            sprint++;
            if (sprint > 8) {
                data.flag(CheckType.SPRINT, 1, "sprinted " + Math.round(off) + " degrees off");
                sprint = 5;
            }
        } else {
            sprint = Math.max(0, sprint - 0.5);
        }
    }
}
