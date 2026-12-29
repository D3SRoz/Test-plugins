package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Results;
import dev.vigil.core.world.Box;

import java.util.Map;
import java.util.function.Consumer;

/** Runs one simulated player and says what they do. Shared by the honest and the cheating scenarios. */
public final class Scenario {
    private Scenario() {
    }

    static void legit(String name, int protocol, int seed, Consumer<SimulatedClient> scenario) {
        SimulatedClient c = new SimulatedClient(protocol, seed);
        scenario.accept(c);
        run(c, 40);
        Map<CheckType, Double> v = c.violations();
        Results.check("legit " + name + " protocol=" + protocol + " seed=" + seed + " -> " + v + " " + c.lastLog, v.isEmpty());
    }

    static void cheat(String name, int protocol, CheckType expected, Consumer<SimulatedClient> scenario) {
        SimulatedClient c = new SimulatedClient(protocol, 7);
        scenario.accept(c);
        run(c, 20);
        Results.check("cheat " + name + " protocol=" + protocol + " expected " + expected + " got " + c.violations(),
                c.data.level(expected) > 0);
    }

    static void run(SimulatedClient c, int ticks) {
        for (int i = 0; i < ticks; i++) {
            c.tick();
        }
    }

    static void roam(SimulatedClient c, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (i % 15 == 0) {
                c.jump = c.random.nextBoolean();
                c.strafe = c.random.nextInt(3) - 1;
                c.forward = c.random.nextInt(5) == 0 ? 0 : 1;
            }
            c.mouse(c.random.nextGaussian() * 8, c.random.nextGaussian() * 2 - c.pitch * 0.05);
            c.tick();
        }
    }

    /** A human-ish 1v1: imperfect tracking, uneven clicks, knockback both ways. */
    static void fight(SimulatedClient c, int ticks, boolean botAim) {
        double angle = 0;
        double errorYaw = 0;
        int nextClick = 0;
        for (int i = 0; i < ticks; i++) {
            angle += 0.06 + 0.04 * Math.sin(i / 23.0);
            c.moveTarget(0.5 + 6 * Math.cos(angle), 0.5 + 6 * Math.sin(angle));
            double dist = Math.hypot(c.tx - c.x, c.tz - c.z);
            c.forward = dist > 2.4 ? 1 : 0;
            c.jump = i % 60 < 8;
            if (botAim) {
                c.yaw = (float) (c.yaw + c.offsetTo(c.yawToTarget()) + c.random.nextGaussian() * 0.05);
                c.pitch = (float) (12 + c.random.nextGaussian());
            } else {
                errorYaw = errorYaw * 0.85 + c.random.nextGaussian() * 2.5;
                c.mouse(c.offsetTo(c.yawToTarget() + errorYaw) * (0.35 + 0.3 * c.random.nextDouble()),
                        (12 - c.pitch) * 0.2 + c.random.nextGaussian());
            }
            if (i >= nextClick) {
                nextClick = i + 1 + (int) Math.round(Math.abs(c.random.nextGaussian()) * 1.4)
                        + (c.random.nextInt(25) == 0 ? 7 : 0);
                Box box = new Box(c.tx - 0.3, c.ty, c.tz - 0.3, c.tx + 0.3, c.ty + 1.8, c.tz + 0.3)
                        .grow(c.protocol <= Protocol.V1_8 ? 0.1 : 0);
                // The vanilla client only sends an attack when its own ray hits within three blocks.
                if (box.rayDistance(c.x, c.y + 1.62, c.z, c.yaw, c.pitch) <= 3) {
                    c.attack();
                } else {
                    c.swing();
                }
            }
            if (i % 45 == 20) {
                double away = Math.toRadians(c.yaw);
                c.knockback(Math.sin(away) * 0.42, 0.3608, -Math.cos(away) * 0.42);
            }
            c.tick();
        }
    }

    /** Wanders about like a player with no plan: turning, jumping, diving, stopping. */
    static void explore(SimulatedClient c, int ticks) {
        double turn = 0;
        for (int i = 0; i < ticks; i++) {
            if (i % 20 == 0) {
                c.jump = c.random.nextInt(3) > 0;
                c.strafe = c.random.nextInt(3) - 1;
                c.forward = c.random.nextInt(6) == 0 ? -1 : 1;
                turn = c.random.nextGaussian() * 4;
            }
            c.mouse(turn + c.random.nextGaussian() * 3, c.random.nextGaussian() * 6 - c.pitch * 0.03);
            c.tick();
        }
    }

    /** Both players still, facing each other, with this gap between eye and hitbox. */
    static void stand(SimulatedClient c, double distance) {
        c.forward = 0;
        run(c, 40);
        c.yaw = 0;
        c.pitch = 0;
        c.moveTarget(c.x, c.z + distance + 0.3);
        run(c, 40);
    }

    static void attackEvery(SimulatedClient c, int ticks, int times) {
        for (int i = 0; i < times; i++) {
            c.attack();
            run(c, ticks);
        }
    }

    static void reach(SimulatedClient c, double distance) {
        stand(c, distance);
        attackEvery(c, 11, 5);
    }

    static void knock(SimulatedClient c) {
        c.forward = 0;
        for (int i = 0; i < 8; i++) {
            c.knockback(0.4, 0.3608, 0);
            run(c, 30);
        }
    }

    /** The server moves the player on the spot; the client answers with its position. */
    static void teleport(SimulatedClient c) {
        int[] ids = c.data.beginTeleport();
        c.ping(ids[0]);
        c.confirmTeleport();
        c.ping(ids[1]);
    }

    static void flyTick(SimulatedClient c, double forward) {
        c.packet(0, 0.3, forward, false);
        c.endTick();
        c.tick();
    }
}
