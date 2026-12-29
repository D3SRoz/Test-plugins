package dev.vigil.core.check;

import dev.vigil.core.Text;
import dev.vigil.core.latency.EntityTracker;
import dev.vigil.core.world.Box;

/** Statistical aim checks. They only watch players who are currently fighting. */
final class AimCheck {
    /** The lowest sensitivity turns 0.0096 degrees per mouse count; nothing smaller is possible with a mouse. */
    private static final double SMALLEST_STEP = 0.0085;
    private static final int LOCK_SAMPLES = 25;

    private final PlayerData data;
    private double lastPitchStep;
    private double gcdBuffer, snapBuffer, lockBuffer;
    private double yawBefore, yawMiddle;
    private boolean attackedMiddle;
    private int rounded;
    private final double[] offsets = new double[LOCK_SAMPLES];
    private int offsetCount;

    AimCheck(PlayerData data) {
        this.data = data;
    }

    void reset() {
        lastPitchStep = 0;
        yawBefore = yawMiddle = 1000;
        offsetCount = 0;
        rounded = 0;
    }

    void onTick(boolean rotated) {
        double yawStep = rotated ? Math.abs(data.yaw - data.lastYaw) : 0;
        double pitchStep = rotated ? Math.abs(data.pitch - data.lastPitch) : 0;
        if (data.tick - data.lastAttackTick > 40 || data.env.unmodelled) {
            reset();
            return;
        }
        gcd(pitchStep);
        snap(yawStep);
        round(yawStep);
        lock(yawStep);
    }

    private void gcd(double pitchStep) {
        if (pitchStep < 0.01 || pitchStep > 8 || Math.abs(data.pitch) > 89.9) {
            return;
        }
        double previous = lastPitchStep;
        lastPitchStep = pitchStep;
        double big = Math.max(previous, pitchStep), small = Math.min(previous, pitchStep);
        // Float rounding ruins the division when one step is hundreds of times the other.
        if (small < 0.01 || big / small > 80) {
            return;
        }
        double a = big, b = small;
        while (b > 0.002) {
            double r = a % b;
            a = b;
            // A remainder of almost b is a rounded-down exact multiple.
            b = Math.min(r, b - r);
        }
        if (a < SMALLEST_STEP) {
            gcdBuffer++;
            if (gcdBuffer > 20) {
                data.flag(CheckType.AIM_GCD, 1, "step " + Text.round(a));
                gcdBuffer = 10;
            }
        } else {
            gcdBuffer = Math.max(0, gcdBuffer - 1.5);
        }
    }

    private void snap(double yawStep) {
        boolean attacked = data.tick - data.lastAttackTick <= 1;
        if (yawMiddle > 35 && yawMiddle < 320 && yawBefore < 1.5 && yawStep < 1.5 && (attackedMiddle || attacked)) {
            snapBuffer++;
            if (snapBuffer > 2) {
                data.flag(CheckType.AIM_SNAP, 1, Text.round(yawMiddle) + " degrees in one tick");
            }
        } else {
            snapBuffer = Math.max(0, snapBuffer - 0.004);
        }
        yawBefore = yawMiddle;
        yawMiddle = yawStep;
        attackedMiddle = attacked;
    }

    private void round(double yawStep) {
        if (yawStep < 0.4) {
            return;
        }
        double off = Math.abs(yawStep * 2 - Math.rint(yawStep * 2));
        // Floats lose precision as yaw grows, so far-spun players cannot be judged.
        if (off < 2e-4 && Math.abs(data.yaw) < 2000) {
            rounded++;
            if (rounded > 7) {
                data.flag(CheckType.AIM_ROUND, 1, "turned exactly " + Text.round(yawStep));
                rounded = 4;
            }
        } else {
            rounded = 0;
        }
    }

    /** Humans trail and overshoot a moving target by degrees. A bot's error barely changes. */
    private void lock(double yawStep) {
        EntityTracker.Tracked target = data.entities.get(data.lastTarget);
        if (target == null || !target.player || yawStep < 1.5) {
            return;
        }
        Box box = EntityTracker.possibleBox(target, 1);
        double tx = (box.minX + box.maxX) / 2 - data.x;
        double tz = (box.minZ + box.maxZ) / 2 - data.z;
        if (tx * tx + tz * tz < 1) {
            return;
        }
        double offset = (data.yaw - Math.toDegrees(Math.atan2(-tx, tz))) % 360;
        offset = offset > 180 ? offset - 360 : offset < -180 ? offset + 360 : offset;
        offsets[offsetCount++] = offset;
        if (offsetCount == LOCK_SAMPLES) {
            offsetCount = 0;
            double deviation = Stats.deviation(offsets, LOCK_SAMPLES);
            if (deviation < 1.3 && Math.abs(Stats.mean(offsets, LOCK_SAMPLES)) < 25) {
                lockBuffer++;
                if (lockBuffer > 1) {
                    data.flag(CheckType.AIM_LOCK, 1, "error varies by only " + Text.round(deviation));
                }
            } else {
                lockBuffer = Math.max(0, lockBuffer - 0.3);
            }
        }
    }
}
