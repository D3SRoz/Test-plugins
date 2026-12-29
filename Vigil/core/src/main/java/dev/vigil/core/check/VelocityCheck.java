package dev.vigil.core.check;

import dev.vigil.core.Text;
import dev.vigil.core.world.Environment;

/** Did the player actually take the knockback the server sent, once their client is known to have it? */
final class VelocityCheck {
    private final class Push {
        final double vx, vy, vz;
        final boolean additive;
        /** The client may have it (first ping answered) and must have it (second ping answered). */
        boolean started, certain;
        int ticksCertain;
        int ticksStarted;
        int attacks;
        double bestVertical = -10, bestHorizontal = -10;
        boolean verticalValid = true, horizontalValid = true;

        Push(double vx, double vy, double vz, boolean additive) {
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.additive = additive;
        }

        /** The two pings leave together, so a long gap between their answers is not lag and earns no leeway. */
        boolean excuses() {
            return certain || ticksStarted <= PlayerData.MAX_UNCERTAIN_TICKS;
        }
    }

    private final PlayerData data;
    private final java.util.ArrayDeque<Push> pushes = new java.util.ArrayDeque<>();
    private double verticalBuffer, horizontalBuffer;

    VelocityCheck(PlayerData data) {
        this.data = data;
    }

    int[] begin(double vx, double vy, double vz, boolean additive) {
        Push push = new Push(vx, vy, vz, additive);
        int before = data.transactions.allocate(() -> {
            push.started = true;
            pushes.add(push);
        });
        int after = data.transactions.allocate(() -> push.certain = true);
        return new int[]{before, after};
    }

    void clear() {
        pushes.clear();
    }

    boolean possible() {
        for (Push p : pushes) {
            if (p.excuses()) {
                return true;
            }
        }
        return false;
    }

    double horizontalAllowance() {
        double most = 0;
        for (Push p : pushes) {
            if (p.excuses()) {
                most += Math.hypot(p.vx, p.vz);
            }
        }
        return most;
    }

    /** The most a player may rise this tick, given what they could have done without the pushes. */
    double verticalLimit(double most) {
        double added = 0;
        for (Push p : pushes) {
            if (p.excuses()) {
                if (p.additive) {
                    added += Math.max(0, p.vy);
                } else {
                    most = Math.max(most, p.vy);
                }
            }
        }
        return most + added;
    }

    void onAttack() {
        for (Push p : pushes) {
            p.attacks++;
        }
    }

    void onTick(Environment env) {
        boolean overlapping = pushes.size() > 1;
        boolean hazard = env.unmodelled || env.climb || env.sticky || env.bouncy || env.liquid || env.levitation
                || env.slowFalling || data.movementExempt() || !env.covers(data.x, data.y, data.z);
        for (Push p : pushes) {
            if (overlapping || hazard || p.additive) {
                p.verticalValid = p.horizontalValid = false;
                continue;
            }
            p.verticalValid &= !env.headBlocked;
            p.horizontalValid &= !env.wallNear;
            p.bestVertical = Math.max(p.bestVertical, data.dy);
            double strength = Math.hypot(p.vx, p.vz);
            if (strength > 0) {
                p.bestHorizontal = Math.max(p.bestHorizontal, (data.dx * p.vx + data.dz * p.vz) / strength);
            }
        }
    }

    /** Judges a push once the client has had it for two whole ticks. */
    void endTick() {
        java.util.Iterator<Push> it = pushes.iterator();
        while (it.hasNext()) {
            Push p = it.next();
            p.ticksStarted++;
            if (p.certain && ++p.ticksCertain >= 3) {
                it.remove();
                if (data.active()) {
                    judge(p, data.env);
                }
            }
        }
    }

    private void judge(Push p, Environment env) {
        if (p.verticalValid && p.vy > 0.12) {
            // Jumping on the same tick replaces the push with a 0.42 jump.
            double needed = Math.min(p.vy, 0.41) * 0.95 - 0.02;
            if (p.bestVertical < needed) {
                verticalBuffer++;
                if (verticalBuffer > 1) {
                    data.flag(CheckType.VELOCITY_VERTICAL, 1, "took " + percent(p.bestVertical, p.vy) + " of " + Text.round(p.vy));
                }
            } else {
                verticalBuffer = Math.max(0, verticalBuffer - 0.25);
            }
        }
        double strength = Math.hypot(p.vx, p.vz);
        if (p.horizontalValid && strength > 0.25) {
            // Holding forward resists by one tick of acceleration; each sprint hit multiplies motion by 0.6.
            double needed = strength * 0.98 * Math.pow(0.6, p.attacks) - env.sprintSpeed * 1.05 - 0.02;
            if (needed > 0.02 && p.bestHorizontal < needed) {
                horizontalBuffer++;
                if (horizontalBuffer > 2) {
                    data.flag(CheckType.VELOCITY_HORIZONTAL, 1, "took " + percent(p.bestHorizontal, strength) + " of " + Text.round(strength));
                }
            } else {
                horizontalBuffer = Math.max(0, horizontalBuffer - 0.35);
            }
        }
    }

    private static String percent(double got, double sent) {
        return Math.max(0, Math.round(got / sent * 100)) + "%";
    }
}
