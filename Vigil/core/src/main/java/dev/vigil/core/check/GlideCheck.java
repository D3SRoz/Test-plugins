package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Text;
import dev.vigil.core.world.Environment;

/**
 * Elytra flight. The client's next motion follows from its last one and where it looks, so gains the wings cannot
 * give add up here until they are more than any rounding.
 */
final class GlideCheck {
    private static final double SUSPICIOUS = 0.6, MOST_PER_TICK = 0.25;
    /** A rocket pulls towards this speed. */
    private static final double ROCKET_SPEED = 1.7;
    /** The longest a vanilla rocket burns. */
    private static final int ROCKET_TICKS = 55;

    private final PlayerData data;
    private double lastDx, lastDy, lastDz;
    private int rocketUntil = -1000;
    private int ticks;
    private double gained;

    GlideCheck(PlayerData data) {
        this.data = data;
    }

    void reset() {
        ticks = 0;
        gained = 0;
        lastDx = lastDy = lastDz = 0;
    }

    void onUseItem() {
        Environment env = data.env;
        if (env != null && env.gliding && env.rocket) {
            rocketUntil = data.tick + ROCKET_TICKS + env.ping / 50;
        }
    }

    void onTick(Environment env) {
        if (!env.gliding || env.unmodelledOther || env.levitation || env.slowFalling || env.gravity != 0.08
                || env.gravityMax != 0.08 || env.liquid || env.bouncy || env.sticky || env.climb || data.ground
                || data.lastGround || data.velocityPossible() || data.movementExempt()) {
            ticks = 0;
            gained = 0;
        } else if (++ticks > 2 && env.isNear(data.x, data.y, data.z,
                Math.sqrt(data.dx * data.dx + data.dy * data.dy + data.dz * data.dz))) {
            // Far from the server's last look, the player may be in water by now. The next look tells.
            judge();
        }
        lastDx = data.dx;
        lastDy = data.dy;
        lastDz = data.dz;
    }

    private void judge() {
        double speed = Math.hypot(data.dx, data.dz), lastSpeed = Math.hypot(lastDx, lastDz);
        // Clients before 1.18.2 do not report moves under 0.03 blocks.
        double tolerance = data.protocol < Protocol.V1_18_2 && !data.movedPosition ? 0.035 : 0.004;
        double up, forward;
        if (data.tick <= rocketUntil) {
            double last = Math.sqrt(lastSpeed * lastSpeed + lastDy * lastDy);
            up = 0;
            forward = Math.sqrt(speed * speed + data.dy * data.dy) - Math.max(last, ROCKET_SPEED) - 0.1;
        } else {
            double[] wings = glide(lastDx, lastDy, lastDz, data.yaw, data.pitch);
            // The wings may have just opened or closed.
            up = data.dy - Math.max(wings[1], (lastDy - 0.08) * 0.98) - tolerance;
            forward = speed - Math.max(Math.hypot(wings[0], wings[2]), lastSpeed * 0.91 + 0.026) - tolerance;
        }
        double gain = Math.max(0, up) + Math.max(0, forward);
        gained = gain > 0 ? gained + Math.min(MOST_PER_TICK, gain) : Math.max(0, gained - 0.005);
        if (gained > SUSPICIOUS) {
            gained = SUSPICIOUS / 2;
            if (up > forward) {
                data.flag(CheckType.FLY, 1, "gliding, dy " + Text.round(data.dy) + ", limit " + Text.round(data.dy - up));
            } else {
                data.flag(CheckType.SPEED, 1, "gliding " + Text.round(speed) + ", limit " + Text.round(speed - forward));
            }
        }
    }

    /** One tick of vanilla elytra flight. */
    static double[] glide(double vx, double vy, double vz, float yaw, float pitch) {
        double yawRad = Math.toRadians(yaw), pitchRad = Math.toRadians(pitch);
        double lookX = -Math.sin(yawRad), lookZ = Math.cos(yawRad), level = Math.cos(pitchRad);
        double speed = Math.hypot(vx, vz), lift = level * level;
        vy += 0.08 * (-1 + lift * 0.75);
        if (level > 1e-6) {
            if (vy < 0) {
                double pulled = vy * -0.1 * lift;
                vx += lookX * pulled;
                vy += pulled;
                vz += lookZ * pulled;
            }
            if (pitchRad < 0) {
                double climbed = speed * -Math.sin(pitchRad) * 0.04;
                vx -= lookX * climbed;
                vy += climbed * 3.2;
                vz -= lookZ * climbed;
            }
            vx += (lookX * speed - vx) * 0.1;
            vz += (lookZ * speed - vz) * 0.1;
        }
        return new double[]{vx * 0.99, vy * 0.98, vz * 0.99};
    }
}
