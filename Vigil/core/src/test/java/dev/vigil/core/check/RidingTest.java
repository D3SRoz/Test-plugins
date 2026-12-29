package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Results;
import dev.vigil.core.world.BlockTraits;
import dev.vigil.core.world.Environment;

import static dev.vigil.core.check.Scenario.cheat;
import static dev.vigil.core.check.Scenario.legit;

/** Boats, mounts and elytra, honest and not. */
public final class RidingTest {
    /** A sea at 63 with an ice road to its east, ending in a cliff at z = 300 and a deep lake below it. */
    private static final TestWorld COAST = new TestWorld() {
        @Override
        int traits(int x, int y, int z) {
            if (z >= 300) {
                return y < 10 ? SOLID : y < 20 ? WATER : AIR;
            }
            return x >= 20 ? y < 64 ? BlockTraits.BLUE_ICE | SOLID : AIR : y < 50 ? SOLID : y < 64 ? WATER : AIR;
        }
    };

    private RidingTest() {
    }

    public static void run(int protocol) {
        if (protocol <= Protocol.V1_8) {
            // No elytra, and the server moves the boats.
            return;
        }
        for (int seed = 1; seed <= 8; seed++) {
            int s = seed;
            legit("boating over a cliff", protocol, seed, c -> {
                lag(c, s);
                boat(c, s % 2 == 0, 700, 1, 0);
            });
            legit("riding a horse over a cliff", protocol, seed, c -> {
                lag(c, s);
                horse(c, 900, 0.08);
            });
            legit("elytra flight", protocol, seed, c -> {
                lag(c, s);
                glide(c, 1500, s % 2 == 0, 0, 0);
            });
        }
        cheat("boat fly", protocol, CheckType.VEHICLE, c -> hover(c, Environment.BOAT, 0, 0.3));
        cheat("boat fly upwards", protocol, CheckType.VEHICLE, c -> hover(c, Environment.BOAT, 0.4, 0));
        cheat("boat gliding", protocol, CheckType.VEHICLE, c -> hover(c, Environment.BOAT, -0.1, 0.3));
        cheat("horse fly", protocol, CheckType.VEHICLE, c -> hover(c, Environment.MOUNT, 0, 0.5));
        cheat("fast boat", protocol, CheckType.VEHICLE, c -> boat(c, false, 200, 2, 0));
        cheat("light horse", protocol, CheckType.VEHICLE, c -> horse(c, 900, 0.03));
        cheat("elytra hover", protocol, CheckType.FLY, c -> glide(c, 200, false, 1, 0));
        cheat("elytra speed", protocol, CheckType.SPEED, c -> glide(c, 200, false, 0, 1.5));
        cheat("elytra climb without rockets", protocol, CheckType.FLY, c -> glide(c, 200, false, 2, 0));

        SimulatedClient pushed = new SimulatedClient(protocol, 7);
        mount(pushed, Environment.BOAT, 0.5, 150, 0.5);
        double dy = 0;
        for (int i = 0; i < 60; i++) {
            if (i == 20) {
                pushed.data.onEntityPushed(9);
                dy = 1.5;
            }
            dy -= 0.04;
            drive(pushed, 0, dy, 0);
        }
        Results.check("a pushed boat may rise protocol=" + protocol + " got " + pushed.violations(), pushed.violations().isEmpty());
    }

    private static void lag(SimulatedClient c, int seed) {
        c.latency = 40 + seed * 40;
        c.jitter = 10 + seed * 8;
        c.spike = seed > 4 ? 700 : 0;
    }

    private static void mount(SimulatedClient c, int kind, double x, double y, double z) {
        c.forward = 0;
        Scenario.run(c, 20);
        c.world = COAST;
        c.manual = true;
        c.vehicleX = vx = x;
        c.vehicleY = vy = y;
        c.vehicleZ = vz = z;
        c.vehicleKind = kind;
        Scenario.run(c, 20);
    }

    private static double vx, vy, vz;

    /** The rider's client reports where it looks, then where the vehicle is. */
    private static void drive(SimulatedClient c, double dx, double dy, double dz) {
        double x = vx += dx, y = vy += dy, z = vz += dz;
        c.later(t -> c.data.onMove(false, true, false, 0, 0, 0, c.yaw, 0, t));
        c.drive(x, y, z);
        c.endTick();
        c.tick();
    }

    private static void hover(SimulatedClient c, int kind, double up, double forward) {
        mount(c, kind, 0.5, 100, 0.5);
        for (int i = 0; i < 100; i++) {
            drive(c, 0, up, forward);
        }
    }

    private static void boat(SimulatedClient c, boolean ice, int ticks, double boost, double up) {
        mount(c, Environment.BOAT, ice ? 40.5 : 0.5, ice ? 64 : 63.6, 0.5);
        double mx = 0, my = 0, mz = 0, yaw = 0;
        for (int i = 0; i < ticks; i++) {
            boolean water = (COAST.traits((int) Math.floor(vx), (int) Math.floor(vy), (int) Math.floor(vz)) & BlockTraits.LIQUID) != 0;
            boolean land = !water && vy == Math.floor(vy) && COAST.top((int) Math.floor(vx), (int) vy - 1, (int) Math.floor(vz)) > 0;
            double friction = land ? 0.989 : 0.9;
            yaw = yaw * 0.98 + c.random.nextGaussian() * 0.02;
            mx = mx * friction + Math.sin(yaw) * 0.04 * boost;
            mz = mz * friction + Math.cos(yaw) * 0.04 * boost;
            my -= 0.04;
            if (water) {
                double level = vz >= 300 ? 19.6 : 63.6;
                my = (my + Math.max(0, level - vy) * 0.0615) * 0.75;
            }
            if (land) {
                my = Math.max(0, my);
            }
            drive(c, mx, my + up, mz);
        }
    }

    private static void horse(SimulatedClient c, int ticks, double gravity) {
        mount(c, Environment.MOUNT, 40.5, 64, 0.5);
        double my = 0;
        for (int i = 0; i < ticks && vy > 22; i++) {
            boolean ground = vz < 300 && vy <= 64;
            if (ground) {
                my = i % 40 == 0 ? 0.9 : 0;
            }
            double dy = vz < 300 ? Math.max(my, 64 - vy) : my;
            drive(c, 0, dy, 0.5 + c.random.nextDouble() * 0.1);
            my = ground && my == 0 ? 0 : (my - gravity) * 0.98;
        }
    }

    /** {@code how}: 0 flies like vanilla, 1 stays level, 2 climbs. {@code speed} replaces the vanilla speed unless 0. */
    private static void glide(SimulatedClient c, int ticks, boolean rockets, int how, double speed) {
        c.forward = 0;
        Scenario.run(c, 20);
        c.world = TestWorld.ocean();
        c.manual = true;
        c.gliding = true;
        c.rocket = rockets;
        c.y = 300;
        c.data.exemptMovement(20);
        Scenario.run(c, 5);
        double[] v = {0, 0, 0.3};
        int rocket = 0;
        double turn = 0, nose = 0;
        for (int i = 0; i < ticks && c.y > 64; i++) {
            if (i % 30 == 0) {
                turn = c.random.nextGaussian() * 3;
                nose = c.random.nextGaussian() * 2;
            }
            c.mouse(turn, how == 0 ? nose - c.pitch * 0.04 : -c.pitch);
            if (rockets && i % 90 == 40) {
                c.later(t -> c.data.onUseItem());
                rocket = 40 + c.random.nextInt(12);
            }
            v = GlideCheck.glide(v[0], v[1], v[2], c.yaw, c.pitch);
            if (rocket-- > 0) {
                double yaw = Math.toRadians(c.yaw), pitch = Math.toRadians(c.pitch);
                double[] look = {-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)};
                for (int k = 0; k < 3; k++) {
                    v[k] += look[k] * 0.1 + (look[k] * 1.5 - v[k]) * 0.5;
                }
            }
            if (how > 0) {
                v[1] = how == 1 ? 0 : 0.3;
            }
            if (speed > 0) {
                v = new double[]{0, v[1], speed};
            }
            c.glideTo(c.x + v[0], c.y + v[1], c.z + v[2], false);
            c.tick();
        }
        // Into the water, which slows a glider down at once.
        for (int i = 0; c.y <= 64 && how == 0 && speed == 0 && i < 25; i++) {
            for (int k = 0; k < 3; k++) {
                v[k] *= 0.8;
            }
            c.glideTo(c.x + v[0], c.y + v[1], c.z + v[2], false);
            c.tick();
        }
    }
}
