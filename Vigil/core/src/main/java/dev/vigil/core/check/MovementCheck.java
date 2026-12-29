package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Text;
import dev.vigil.core.world.BlockTraits;
import dev.vigil.core.world.Environment;
import dev.vigil.core.world.Terrain;

/**
 * Compares each tick with the most a vanilla client could do from the previous one. It bounds the motion instead
 * of simulating every collision: falling needs no block data at all, because a client that is not on the ground
 * must fall, and a client that says it is on the ground must have something under it.
 */
final class MovementCheck {
    /** Swimming straight up while holding jump levels off just below this; hopping out of water starts lower. */
    private static final double SWIM_UP = 0.48;
    private static final double CLIMB_UP = 0.2;
    /** No climbing, swimming or stepping is faster than this. For places the server has not looked at yet. */
    private static final double UNKNOWN_UP = 0.6;

    private final PlayerData data;
    private double lastHorizontal;
    /** Vertical speed the client may carry into the next tick. */
    private double momentum;
    private int usingTicks;
    private boolean lastMoved = true;
    private boolean wasWater;
    /** Whether last tick may have begun or ended in a liquid, whose weak pull then still sets this tick's speed. */
    private boolean wasLiquid;
    private double lastSlip = 0.6;
    private double fly, speed, noSlow, spoof;
    /** Ticks in a row in which every move was reported and nothing but the keys and gravity had a say. */
    private int openTicks;
    /** Whether that has gone on long enough, and the server has looked here lately. */
    private boolean open;
    /** Blocks gained beyond what is possible while in the open, too small to notice in a single tick. */
    private double drift, lift;
    private double drops;
    private int hopTick = -1000;
    private double hopHeight;
    private double hops;

    MovementCheck(PlayerData data) {
        this.data = data;
    }

    void reset() {
        lastHorizontal = 0;
        momentum = 0;
        usingTicks = 0;
        wasWater = false;
        wasLiquid = true;
        openTicks = 0;
    }

    void onTick(Environment env) {
        openTicks = data.inTheOpen(env) ? openTicks + 1 : 0;
        open = openTicks > 3 && env.covers(data.x, data.y, data.z);
        double horizontal = Math.hypot(data.dx, data.dz);
        double half = 0.3 * env.scale, height = 1.8 * env.scale;
        double startX = data.x - data.dx, startY = data.y - data.dy, startZ = data.z - data.dz;
        // Until 1.13 a player had to be 0.4 deep before water counted.
        double depth = data.protocol < Protocol.V1_13 ? 0.4 : 0;
        boolean water = env.terrain.certainlyWater(startX, startY + depth, startZ, half);
        double[] slip = env.terrain.slipperiness(startX, startY, startZ, half);
        if (!env.unmodelled && !data.movementExempt() && !env.bouncy) {
            boolean maybeLiquid = env.terrain.maybeLiquid(startX, startY, startZ, half, height)
                    || env.terrain.maybeLiquid(data.x, data.y, data.z, half, height);
            if (!env.sticky) {
                ground(env, half);
                vertical(env, half, height, maybeLiquid);
                if (!maybeLiquid) {
                    criticals(env);
                }
            } else {
                momentum = data.dy;
            }
            wasLiquid = maybeLiquid;
            horizontal(env, horizontal, water, maybeLiquid, slip,
                    env.terrain.knowsFloor(startX, startY, startZ, half));
        } else {
            momentum = data.dy;
            usingTicks = 0;
        }
        wasWater = water;
        lastSlip = slip[1];
        // These clients keep moves under 0.03 blocks to themselves and add them to the next one they send.
        boolean hidden = !data.movedPosition && data.protocol < Protocol.V1_18_2;
        lastHorizontal = hidden ? 0.03 : horizontal;
        lastMoved = data.movedPosition;
    }

    private void vertical(Environment env, double half, double height, boolean maybeLiquid) {
        boolean ground = data.ground, lastGround = data.lastGround;
        if (ground && lastGround && data.dy > env.stepHeight + 0.01 && !data.velocityPossible() && !env.levitation) {
            data.flag(CheckType.STEP, 1, "rose " + Text.round(data.dy));
        }
        double falling = (momentum - (env.slowFalling ? Math.min(env.gravity, 0.01) : env.gravity)) * 0.98;
        double carried = data.dy;
        double most = falling;
        if (lastGround) {
            // In the open there is nothing to step up onto.
            most = open && !ground ? env.jumpPower : Math.max(env.jumpPower, env.stepHeight);
            // Hopping onto a step can rise further than the jump, but keeps only the jump's speed.
            carried = Math.min(carried, env.jumpPower);
        } else if (ground) {
            most = Math.max(falling, env.stepHeight);
        }
        int touched = env.terrain.touched(data.x - data.dx, data.y - data.dy, data.z - data.dz, half + 0.05, height)
                | env.terrain.touched(data.x, data.y, data.z, half + 0.05, height);
        if ((touched & BlockTraits.CLIMB) != 0) {
            most = Math.max(most, CLIMB_UP);
        }
        if (maybeLiquid || wasLiquid) {
            most = Math.max(most, SWIM_UP);
        }
        if ((touched & Terrain.UNKNOWN) != 0) {
            most = Math.max(most, UNKNOWN_UP);
        }
        if (data.velocityPossible()) {
            most = data.velocityRise(most);
        }
        double before = momentum;
        // A client that hides moves under 0.03 blocks reports nothing for ticks in which it went on falling.
        momentum = data.movedPosition || lastGround || ground ? carried : Math.max(falling, -0.1);
        if (env.levitation || data.entities.standableNear(data.x, data.y, data.z)) {
            return;
        }
        if (openTicks > 3 && !env.slowFalling && !env.spear) {
            if (open) {
                rise(data.dy - most);
            }
            boolean headroom = (env.terrain.touched(data.x - data.dx, data.y - data.dy + height, data.z - data.dz, half, 0.6)
                    & (BlockTraits.OTHER | Terrain.UNKNOWN)) == 0;
            drop(env, before, headroom);
        }
        double tolerance = data.protocol < Protocol.V1_18_2 ? 0.036 : 0.01;
        double excess = data.dy - most;
        if (excess > tolerance) {
            fly += Math.min(3.5, 1 + excess * 2);
            // One illegal launch must not make the rest of the flight legal.
            momentum = Math.min(momentum, (data.dy + most) / 2);
            if (fly > 4) {
                data.flag(CheckType.FLY, 1, "dy " + Text.round(data.dy) + ", limit " + Text.round(most));
                fly = 2;
            }
        } else {
            fly = Math.max(0, fly - 0.1);
        }
    }

    /** Gravity is exact, so any lift is too much. */
    private void rise(double excess) {
        if (excess > 0.001) {
            lift += Math.min(0.02, excess);
            if (lift > 0.06) {
                data.flag(CheckType.FLY, 1, "dy " + Text.round(data.dy) + ", limit " + Text.round(data.dy - excess));
                lift = 0.03;
            }
        } else {
            lift = Math.max(0, lift - 0.0005);
        }
    }

    /** Nothing pulls a player down faster than gravity, wherever they fall to. */
    private void drop(Environment env, double before, boolean headroom) {
        double fall = ((data.lastGround ? 0 : before) - env.gravityMax) * 0.98;
        if (data.protocol < Protocol.V1_18_2 && Math.abs(fall) < 0.03) {
            // The top of a jump is too small a move to report. The next one holds both.
            fall += (fall - env.gravityMax) * 0.98;
        }
        if (data.dy < fall - 0.03 && (fall < 0 || headroom)) {
            drops++;
            if (drops > 2) {
                data.flag(CheckType.FLY, 1, "fell " + Text.round(-data.dy) + ", limit " + Text.round(-fall));
                drops = 1;
            }
        } else {
            drops = Math.max(0, drops - 0.01);
        }
    }

    private void horizontal(Environment env, double horizontal, boolean water, boolean maybeLiquid, double[] slip,
                            boolean floorKnown) {
        usingTicks = env.usingItem && !env.spear && data.tick - data.lastSlotChangeTick > 10 ? usingTicks + 1 : 0;
        if (!data.movedPosition) {
            return;
        }
        // Friction kept from last tick depends on where that tick began; new acceleration on where this one did.
        double friction = data.lastLastGround ? lastSlip * 0.91 : 0.91;
        double grip = 0.6 / slip[0];
        double acceleration = data.lastGround ? env.sprintSpeed * grip * grip * grip : 0.026;
        double slack = 0.005;
        if (maybeLiquid) {
            // Depth strider moves both towards their values on land, by half as much off the ground.
            double waterFriction = data.protocol < Protocol.V1_13 ? 0.8 : 0.9;
            waterFriction += (0.546 - waterFriction) * env.waterEfficiencyMin * (data.lastLastGround ? 1 : 0.5);
            waterFriction = env.dolphin ? 0.96 : waterFriction;
            double waterAcceleration = 0.02 + Math.max(0, env.sprintSpeed - 0.02) * env.waterEfficiency
                    * (data.lastGround ? 1 : 0.5);
            friction = wasWater ? waterFriction : Math.max(friction, waterFriction);
            acceleration = water ? waterAcceleration : Math.max(acceleration, waterAcceleration);
            slack = water && wasWater ? 0.003 : slack;
            if (env.flowing) {
                slack += 0.014;
            }
        }
        double carried = lastHorizontal * friction;
        double exact = carried + acceleration;
        double limit = exact + slack;
        if (data.protocol < Protocol.V1_18_2) {
            limit += lastMoved ? 0.007 : 0.037;
        }
        // Sprint jumps push forward. Without a ceiling in the way, only a full jump is a jump.
        boolean lowCeiling = env.headBlocked || !floorKnown
                || (env.terrain.touched(data.x, data.y + 1.8 * env.scale, data.z, 0.3 * env.scale, 0.5) & Terrain.UNKNOWN) != 0;
        double jump = data.lastGround && !data.ground && data.dy >= (lowCeiling ? 0 : env.jumpPower * 0.95 - 0.001)
                || data.lastGround && !data.ground && data.velocityPossible() ? 0.2 : 0;
        limit += jump;
        if (open && floorKnown && !maybeLiquid && !env.spear) {
            drift(horizontal, exact + jump);
        }
        if (data.velocityPossible()) {
            limit += data.velocityAllowance();
        }
        double excess = horizontal - limit;
        if (excess > 0 && data.protocol > Protocol.V1_8) {
            // Since 1.9 players and mobs push each other.
            excess -= Math.min(0.3, 0.06 * data.entities.touching(data.x, data.y, data.z));
        }
        if (excess > 0.001) {
            // Floors the server had no time to look at may have been ice.
            speed += Math.min(4, 0.8 + excess * 10) * (floorKnown ? 1 : 0.3);
            if (speed > 6) {
                data.flag(CheckType.SPEED, 1, (water ? "swam " : "moved ") + Text.round(horizontal) + ", limit "
                        + Text.round(limit));
                speed = 3;
            }
        } else {
            speed = Math.max(0, speed - 0.06);
        }

        if (usingTicks > 5 && !maybeLiquid && !data.velocityPossible() && slip[1] < 0.7 && lastSlip < 0.7) {
            // Sprinting may go on, and with it the push from a sprint jump, but the keys count for a fifth.
            double slowed = carried + jump + (data.lastGround ? env.sprintSpeed * 0.28 + 0.005 : 0.026 * 0.28 + 0.003)
                    + (data.protocol < Protocol.V1_18_2 ? 0.004 : 0);
            if (horizontal > slowed) {
                noSlow++;
                if (noSlow > 8) {
                    data.flag(CheckType.NOSLOW, 1, "moved " + Text.round(horizontal) + ", limit " + Text.round(slowed));
                    noSlow = 5;
                }
            } else {
                noSlow = Math.max(0, noSlow - 0.5);
            }
        }
    }

    /** A few percent too fast is nothing in one tick, but blocks after a while. */
    private void drift(double horizontal, double limit) {
        double excess = horizontal - limit;
        if (excess > 0.0005) {
            drift += Math.min(0.02, excess);
            if (drift > 0.08) {
                data.flag(CheckType.SPEED, 1, "moved " + Text.round(horizontal) + ", limit " + Text.round(limit));
                drift = 0.04;
            }
        } else {
            drift = Math.max(0, drift - 0.0005);
        }
    }

    private void ground(Environment env, double half) {
        boolean unsupported = false;
        if (data.ground && !data.velocityPossible() && !data.entities.standableNear(data.x, data.y, data.z)) {
            // The floor is found before moving sideways, so what was under the start of the tick counts as well.
            int support = env.terrain.support(data.x, data.y, data.z, half, data.movedPosition ? 0 : 0.04)
                    | env.terrain.support(data.x - data.dx, data.y, data.z - data.dz, half, lastMoved ? 0 : 0.04);
            if (!data.movedPosition) {
                support |= env.terrain.support(data.x, data.y - 0.03, data.z, half, 0.04);
            }
            if ((support & Terrain.UNKNOWN) != 0) {
                // Block tops sit on a 1/64 grid; a claim to stand anywhere else needs no block lookup.
                unsupported = Math.abs(data.y * 64 - Math.rint(data.y * 64)) > 0.001 && data.dy != 0;
            } else {
                unsupported = (support & BlockTraits.OTHER) == 0 && !data.placedUnder(half);
            }
        }
        if (unsupported) {
            spoof += 1.5;
            if (spoof > 4) {
                data.flag(CheckType.GROUND_SPOOF, 1, env.liquid ? "standing on liquid" : "standing on air");
                spoof = 2;
            }
        } else {
            spoof = Math.max(0, spoof - 0.1);
        }
    }

    /** A real jump rises 0.42. Forced criticals use hops too small to be one. */
    private void criticals(Environment env) {
        if (data.lastGround && !data.ground && data.dy > 0 && data.dy < 0.2 && env.covers(data.x, data.y, data.z)
                && !env.headBlocked && !data.velocityPossible() && !env.levitation) {
            hopTick = data.tick;
            hopHeight = data.dy;
        }
    }

    void onAttack() {
        if (data.tick - hopTick <= 2) {
            hopTick = -1000;
            hops++;
            if (hops > 2) {
                data.flag(CheckType.CRITICALS, 1, "hop of " + Text.round(hopHeight));
            }
        } else {
            hops = Math.max(0, hops - 0.1);
        }
    }
}
