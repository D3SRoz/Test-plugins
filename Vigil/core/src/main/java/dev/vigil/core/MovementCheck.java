package dev.vigil.core;

/**
 * Compares each tick with the most a vanilla client could do from the previous one. It bounds the motion
 * instead of simulating every block collision, and steps aside in water, webs, on slime and so on.
 */
final class MovementCheck {
    private final PlayerData data;
    private double lastHorizontal;
    private double lastDy;
    private int airTicks;
    private boolean covered;
    private int usingTicks;
    private double fly, speed, noSlow, spoof;
    private int hopTick = -1000;
    private double hopHeight;
    private double hops;

    MovementCheck(PlayerData data) {
        this.data = data;
    }

    void reset() {
        lastHorizontal = 0;
        lastDy = 0;
        airTicks = 0;
        usingTicks = 0;
    }

    void onTick(Environment env) {
        double horizontal = Math.hypot(data.dx, data.dz);
        covered = env.covers(data.x, data.y, data.z);
        boolean modelled = !env.unmodelled && !data.movementExempt() && !env.climb && !env.sticky && !env.bouncy;
        if (modelled) {
            ground(env);
            if (!env.liquid) {
                vertical(env);
                horizontal(env, horizontal);
                criticals(env);
            }
        } else {
            airTicks = 0;
            usingTicks = 0;
        }
        lastHorizontal = horizontal;
        lastDy = data.dy;
    }

    private void vertical(Environment env) {
        boolean step = data.ground && data.lastGround && data.dy > env.stepHeight + 0.01;
        if (step && !data.velocityPossible() && !env.levitation) {
            data.flag(CheckType.STEP, 1, "rose " + PlayerData.round(data.dy));
        }
        if (!covered || !env.airClear || data.velocityPossible() || env.levitation || env.slowFalling
                || data.entities.standableNear(data.x, data.y, data.z)) {
            airTicks = 0;
            return;
        }
        airTicks++;
        if (airTicks < 3) {
            return;
        }
        double expected = (lastDy - env.gravity) * 0.98;
        double excess = data.dy - expected;
        // Clients before 1.18.2 hide movements under 0.03 blocks.
        double tolerance = data.protocol < PlayerData.PROTOCOL_1_18_2 ? 0.036 : 0.01;
        if (excess > tolerance) {
            fly += Math.min(2, 1 + excess);
            if (fly > 4) {
                data.flag(CheckType.FLY, 1, "dy " + PlayerData.round(data.dy) + ", expected " + PlayerData.round(expected));
                fly = 2;
            }
        } else {
            fly = Math.max(0, fly - 0.1);
        }
    }

    private void horizontal(Environment env, double horizontal) {
        usingTicks = env.usingItem && !env.spear && data.tick - data.lastSlotChangeTick > 10 ? usingTicks + 1 : 0;
        if (!data.movedPosition) {
            return;
        }
        // Friction kept from last tick depends on where that tick began; new acceleration on where this one did.
        // Where the floor is unknown, assume the most slippery case.
        double friction = data.lastLastGround && covered ? env.slipperiness * 0.91 : 0.91;
        double carried = lastHorizontal * friction;
        double acceleration = data.lastGround ? env.sprintSpeed : 0.026;
        double limit = carried + acceleration + 0.005;
        if (data.protocol < PlayerData.PROTOCOL_1_18_2) {
            limit += 0.007;
        }
        if (data.lastGround && data.dy > 0) {
            limit += 0.2;
        }
        if (data.velocityPossible()) {
            limit += data.velocityAllowance();
        }
        double excess = horizontal - limit;
        if (excess > 0 && data.protocol > PlayerData.PROTOCOL_1_8) {
            // Since 1.9 players and mobs push each other.
            excess -= Math.min(0.3, 0.06 * data.entities.touching(data.x, data.y, data.z));
        }
        if (excess > 0.001) {
            speed += Math.min(4, 1 + excess * 10);
            if (speed > 6) {
                data.flag(CheckType.SPEED, 1, "moved " + PlayerData.round(horizontal) + ", limit " + PlayerData.round(limit));
                speed = 3;
            }
        } else {
            speed = Math.max(0, speed - 0.06);
        }

        boolean steadyGround = data.ground && data.lastGround && data.lastLastGround;
        if (usingTicks > 5 && covered && steadyGround && !data.velocityPossible() && env.slipperiness < 0.7) {
            double slowed = carried + env.sprintSpeed * 0.35 + 0.02;
            if (horizontal > slowed) {
                noSlow++;
                if (noSlow > 8) {
                    data.flag(CheckType.NOSLOW, 1, "moved " + PlayerData.round(horizontal) + ", limit " + PlayerData.round(slowed));
                    noSlow = 5;
                }
            } else {
                noSlow = Math.max(0, noSlow - 0.5);
            }
        }
    }

    private void ground(Environment env) {
        // Block tops sit on a 1/64 grid; a claim to stand anywhere else needs no block lookup.
        boolean offGrid = Math.abs(data.y * 64 - Math.rint(data.y * 64)) > 0.001 && data.dy != 0;
        if (data.ground && data.lastGround && (covered ? env.noSolid : offGrid) && !data.velocityPossible()
                && !data.entities.standableNear(data.x, data.y, data.z)) {
            spoof++;
            if (spoof > 4) {
                data.flag(CheckType.GROUND_SPOOF, 1, env.liquid ? "standing on liquid" : "standing on air");
                spoof = 2;
            }
        } else {
            spoof = Math.max(0, spoof - 0.2);
        }
    }

    /** A real jump rises 0.42. Forced criticals use hops too small to be one. */
    private void criticals(Environment env) {
        if (data.lastGround && !data.ground && data.dy > 0 && data.dy < 0.2 && covered && !env.headBlocked
                && !data.velocityPossible() && !env.levitation) {
            hopTick = data.tick;
            hopHeight = data.dy;
        }
    }

    void onAttack() {
        if (data.tick - hopTick <= 2) {
            hopTick = -1000;
            hops++;
            if (hops > 2) {
                data.flag(CheckType.CRITICALS, 1, "hop of " + PlayerData.round(hopHeight));
            }
        } else {
            hops = Math.max(0, hops - 0.1);
        }
    }
}
