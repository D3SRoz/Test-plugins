package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Results;
import dev.vigil.core.latency.EntityTracker;
import dev.vigil.core.world.BlockTraits;

import static dev.vigil.core.check.Scenario.attackEvery;
import static dev.vigil.core.check.Scenario.explore;
import static dev.vigil.core.check.Scenario.fight;
import static dev.vigil.core.check.Scenario.legit;
import static dev.vigil.core.check.Scenario.roam;
import static dev.vigil.core.check.Scenario.run;
import static dev.vigil.core.check.Scenario.stand;
import static dev.vigil.core.check.Scenario.teleport;

/** People who do nothing wrong. Every scenario must end without a single flag. */
public final class HonestPlay {
    private HonestPlay() {
    }

    /** Ordinary play on ordinary and on terrible connections. */
    public static void ordinary(int protocol) {
        for (int seed = 1; seed <= 12; seed++) {
            int s = seed;
            legit("sprint-jump and strafe", protocol, seed, c -> roam(c, 2500));
            legit("fight", protocol, seed, c -> fight(c, 3000, false));
            legit("fight on a bad connection", protocol, seed, c -> {
                c.latency = 180 + 20 * s;
                c.jitter = 80;
                c.spike = 900;
                fight(c, 3000, false);
            });
            legit("long fall", protocol, seed, c -> {
                c.y = 180;
                c.ground = false;
                c.data.exemptMovement(20);
                run(c, 200);
            });
            legit("eating while walking", protocol, seed, c -> {
                for (int i = 0; i < 20; i++) {
                    c.using = i % 2 == 0;
                    run(c, 30);
                }
            });
            legit("standing still, then moving", protocol, seed, c -> {
                for (int i = 0; i < 10; i++) {
                    c.forward = i % 2;
                    run(c, 50);
                }
            });
        }
    }

    /** Situations that once flagged, or could easily come to flag, players who did nothing wrong. */
    public static void edgeCases(int protocol) {
        for (int seed = 1; seed <= 6; seed++) {
            if (protocol >= Protocol.V1_21_2) {
                // An older server never sees the end-of-tick packet.
                SimulatedClient c = new SimulatedClient(protocol, seed, true);
                roam(c, 1500);
                fight(c, 2000, false);
                Results.check("legit without tick ends seed=" + seed + " -> " + c.violations(), c.violations().isEmpty());
            }
            legit("8 second outage while walking", protocol, seed, c -> {
                roam(c, 200);
                c.outageUntil = c.now + 8000;
                roam(c, 400);
            });
            legit("knockback and teleport on a bad connection", protocol, seed, c -> {
                c.latency = 400;
                c.jitter = 80;
                c.spike = 900;
                for (int i = 0; i < 10; i++) {
                    c.knockback(0.4, 0.3608, 0);
                    run(c, 40);
                    teleport(c);
                    run(c, 40);
                }
            });
        }
        legit("menu closed before the client saw it open", protocol, 7, c -> {
            stand(c, 2);
            c.ping(c.data.containerOpened());
            c.data.onServerCloseWindow();
            run(c, 20);
            attackEvery(c, 11, 5);
        });
        SimulatedClient c = new SimulatedClient(protocol, 7);
        c.ping(c.data.containerOpened());
        c.data.onServerCloseWindow();
        c.ping(c.data.containerOpened());
        run(c, 20);
        Results.check("menu reopened at once still counts as open protocol=" + protocol, c.data.containersOpen == 1);
    }

    /** Every kind of ground the movement limits make a statement about. */
    public static void terrain(int protocol) {
        for (int seed = 1; seed <= 25; seed++) {
            int s = seed;
            legit("mixed terrain", protocol, seed, c -> {
                c.world = TestWorld.patches(s);
                c.latency = 40 + s * 12;
                explore(c, 3000);
            });
            legit("mixed terrain on a bad connection", protocol, seed, c -> {
                c.world = TestWorld.patches(s);
                c.latency = 250;
                c.jitter = 80;
                c.spike = 900;
                explore(c, 2000);
            });
            legit("mixed terrain with depth strider and speed", protocol, seed, c -> {
                c.waterEfficiency = (s % 3 + 1) / 3.0;
                c.sprintSpeed = 0.13 * 1.4;
                c.jumpPower = 0.62;
                run(c, 40);
                c.world = TestWorld.patches(s);
                explore(c, 2000);
            });
            legit("swimming", protocol, seed, c -> {
                c.world = TestWorld.ocean();
                c.dolphin = s % 4 == 0 && protocol >= Protocol.V1_13;
                run(c, 20);
                explore(c, 2500);
            });
            legit("running on ice", protocol, seed, c -> {
                c.world = TestWorld.floor(BlockTraits.ICE);
                explore(c, 2000);
            });
        }
        legit("climbing a ladder", protocol, 7, c -> {
            c.world = TestWorld.wall(true);
            run(c, 400);
            Results.check("the ladder was climbed", c.y > 80);
            c.forward = -1;
            run(c, 100);
        });
        legit("walking into a wall", protocol, 7, c -> {
            c.world = TestWorld.wall(false);
            run(c, 100);
            Results.check("the wall was reached", Math.abs(c.z - 39.7) < 0.01);
            for (int i = 0; i < 20; i++) {
                c.jump = i % 2 == 0;
                c.yaw = i * 9;
                run(c, 20);
            }
        });
        legit("falling slowly", protocol, 7, c -> {
            c.slowFalling = true;
            run(c, 40);
            c.world = TestWorld.floor(BlockTraits.OTHER);
            c.y = 100;
            c.data.exemptMovement(20);
            run(c, 400);
        });
        legit("eating while sprint-jumping", protocol, 7, c -> {
            c.world = TestWorld.floor(BlockTraits.OTHER);
            c.jump = true;
            run(c, 100);
            c.using = true;
            run(c, 400);
        });
        legit("standing on a block the server refused", protocol, 7, c -> {
            c.latency = 300;
            c.forward = 0;
            run(c, 40);
            c.manual = true;
            c.later(t -> c.data.onPlace(1, (int) Math.floor(c.data.x), 63, (int) Math.floor(c.data.z)));
            double my = 0.42;
            while (my > -0.2) {
                c.packet(0, my, 0, false);
                c.endTick();
                c.tick();
                my = (my - 0.08) * 0.98;
            }
            // Client and server disagree about the block for one round trip.
            for (int i = 0; i < 6; i++) {
                c.packet(0, 65 - c.y, 0, true);
                c.endTick();
                c.tick();
            }
            c.manual = false;
        });
    }

    /** 26.3: the confirmation carries the position, and nothing else excuses the jump. */
    public static void confirmedTeleports() {
        legit("far teleports", 777, 7, c -> {
            for (int i = 0; i < 10; i++) {
                run(c, 40);
                int[] ids = c.data.beginTeleport();
                c.ping(ids[0]);
                c.teleportBy(100, 70);
                c.ping(ids[1]);
            }
        });
        SimulatedClient c = new SimulatedClient(Protocol.V26_3, 7);
        double x = c.data.x;
        c.data.onTeleportConfirm(x + 50, c.data.y, c.data.z, 0, 0);
        Results.check("unasked confirmation is ignored", c.data.x == x);
        c.ping(c.data.beginTeleport()[0]);
        c.forward = 0;
        run(c, 10);
        x = c.data.x;
        c.data.onTeleportConfirm(x + 50, c.data.y, c.data.z, 0, 0);
        Results.check("due confirmation moves the player", c.data.x == x + 50);
    }

    /** 26.3: one packet can hold a path out and back, and the target may be hit anywhere on it. */
    public static void steppedPaths() {
        SimulatedClient c = new SimulatedClient(Protocol.V26_3, 7);
        c.data.entityMoved(SimulatedClient.TARGET, 0, 2, 0, 5);
        c.data.entityMoved(SimulatedClient.TARGET, 0, -2, 0, 10);
        run(c, 7);
        Results.check("path in between still counts", top(c) > SimulatedClient.GROUND + 3.7);
        run(c, 20);
        Results.check("finished path is forgotten", top(c) < SimulatedClient.GROUND + 1.9);
    }

    private static double top(SimulatedClient c) {
        return EntityTracker.possibleBox(c.data.entities.get(SimulatedClient.TARGET), 1).maxY;
    }
}
