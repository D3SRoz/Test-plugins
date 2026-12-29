package dev.vigil.core;

import java.util.Map;
import java.util.function.Consumer;

/** Plain main-method tests, so they run with nothing but a JDK: legit play must be silent, cheats must not. */
public final class DetectionTest {
    private static final int[] PROTOCOLS = {47, 340, 763, 776, 777};
    private static int passed, failed;

    public static void main(String[] args) {
        for (int protocol : PROTOCOLS) {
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
            honestEdgeCases(protocol);
            honestTerrain(protocol);
            cheats(protocol);
            disablers(protocol);
            terrainCheats(protocol);
        }
        confirmedTeleports();
        steppedPaths();
        geometry();
        punishment();
        settings();
        flagLog();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---- Scenarios ---------------------------------------------------------------------------------------

    private static void run(SimulatedClient c, int ticks) {
        for (int i = 0; i < ticks; i++) {
            c.tick();
        }
    }

    private static void roam(SimulatedClient c, int ticks) {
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
    private static void fight(SimulatedClient c, int ticks, boolean botAim) {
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
                        .grow(c.protocol <= 47 ? 0.1 : 0);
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

    /** Situations that once flagged, or could easily come to flag, players who did nothing wrong. */
    private static void honestEdgeCases(int protocol) {
        for (int seed = 1; seed <= 6; seed++) {
            if (protocol >= 768) {
                // An older server never sees the end-of-tick packet.
                SimulatedClient c = new SimulatedClient(protocol, seed, true);
                roam(c, 1500);
                fight(c, 2000, false);
                check("legit without tick ends seed=" + seed + " -> " + c.violations(), c.violations().isEmpty());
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
        check("menu reopened at once still counts as open protocol=" + protocol, c.data.containersOpen == 1);
    }

    /** Every kind of ground the movement limits make a statement about. */
    private static void honestTerrain(int protocol) {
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
                c.dolphin = s % 4 == 0 && protocol >= 393;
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
            check("the ladder was climbed", c.y > 80);
            c.forward = -1;
            run(c, 100);
        });
        legit("walking into a wall", protocol, 7, c -> {
            c.world = TestWorld.wall(false);
            run(c, 100);
            check("the wall was reached", Math.abs(c.z - 39.7) < 0.01);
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

    /** Wanders about like a player with no plan: turning, jumping, diving, stopping. */
    private static void explore(SimulatedClient c, int ticks) {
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

    /** Movement cheats near water, ice, ladders, walls and floors, where nothing used to be judged. */
    private static void terrainCheats(int protocol) {
        // LiquidBounce TerrainSpeed, default settings: water 0.44 a tick and 1.0 sprinting, ladders 0.2872.
        for (double perTick : new double[]{0.3, 0.44, 1.0}) {
            steady("water speed " + perTick, protocol, CheckType.SPEED, TestWorld.ocean(), 63.2, 0, perTick, false);
            steady("water speed at depth " + perTick, protocol, CheckType.SPEED, TestWorld.ocean(), 55, 0, perTick, false);
        }
        steady("water speed up 1.0", protocol, CheckType.FLY, TestWorld.ocean(), 51, 1, 0, false);
        steady("walking on water, claiming ground", protocol, CheckType.GROUND_SPOOF, TestWorld.ocean(), 64, 0, 0.2, true);
        steady("walking on water", protocol, CheckType.FLY, TestWorld.ocean(), 64.01, 0, 0.2, false);
        steady("fast ladder", protocol, CheckType.FLY, TestWorld.wall(true), 64, 0.2872, 0, false);
        steady("spider", protocol, CheckType.FLY, TestWorld.wall(false), 64, 0.2, 0, false);
        steady("spider claiming ground", protocol, CheckType.GROUND_SPOOF, TestWorld.wall(false), 65, 0.25, 0, true);
        steady("ice speed", protocol, CheckType.SPEED, TestWorld.floor(BlockTraits.ICE), 64, 0, 0.7, true);
        steady("hovering just above the floor", protocol, CheckType.FLY, TestWorld.floor(0), 64.9, 0, 0.25, false);
        steady("flying up fast", protocol, CheckType.FLY, TestWorld.floor(0), 64, 0.7, 0, false);
        cheat("high jumps", protocol, CheckType.FLY, c -> {
            c.jumpPower = 0.42;
            for (int i = 0; i < 4; i++) {
                run(c, 40);
                c.manual = true;
                double my = 0.9;
                do {
                    my = c.y + my < 64 ? 64 - c.y : my;
                    c.packet(0, my, 0, c.y + my <= 64);
                    c.endTick();
                    c.tick();
                    my = (my - 0.08) * 0.98;
                } while (c.y > 64);
                c.manual = false;
            }
        });
        cheat("running with tiny rises", protocol, CheckType.SPEED, c -> {
            c.manual = true;
            for (int i = 0; i < 200; i++) {
                c.packet(0, i % 40 == 39 ? 64 - c.y : 1 / 64.0, 0.6, true);
                c.endTick();
                c.tick();
            }
        });
        cheat("nofall every other tick", protocol, CheckType.GROUND_SPOOF, c -> {
            c.floor = false;
            c.manual = true;
            c.y = 180;
            c.data.exemptMovement(10);
            double my = 0;
            for (int i = 0; i < 24; i++) {
                my = (my - 0.08) * 0.98;
                c.packet(0, my, 0, i % 2 == 0);
                c.endTick();
                c.tick();
            }
        });
        cheat("noslow while jumping", protocol, CheckType.NOSLOW, c -> {
            c.using = true;
            c.noSlow = true;
            c.jump = true;
            run(c, 200);
        });
    }

    /** The same movement every tick for five seconds, starting at this height. */
    private static void steady(String name, int protocol, CheckType expected, TestWorld world, double y, double up,
                               double forward, boolean ground) {
        cheat(name, protocol, expected, c -> {
            c.forward = 0;
            run(c, 20);
            c.world = world;
            c.manual = true;
            c.packet(0.5 - c.x, y - c.y, 39.5 - c.z, true);
            c.endTick();
            c.data.exemptMovement(10);
            run(c, 5);
            for (int i = 0; i < 100; i++) {
                c.packet(0, up, forward, ground);
                c.endTick();
                c.tick();
            }
        });
    }

    /** Tricks that once switched checks off. */
    private static void disablers(int protocol) {
        cheat("fly with abilities packets", protocol, CheckType.SPEED, c -> {
            c.manual = true;
            for (int i = 0; i < 200; i++) {
                if (i % 4 == 0) {
                    c.later(t -> c.data.onAbilities(false));
                }
                flyTick(c, 0.8);
            }
        });
        cheat("fly, knockback half confirmed", protocol, CheckType.FLY, c -> {
            c.forward = 0;
            run(c, 40);
            int[] ids = c.data.beginVelocity(0.4, 0.3608, 0, false);
            c.muteFrom = ids[1];
            c.ping(ids[0]);
            c.ping(ids[1]);
            run(c, 10);
            c.manual = true;
            // Shorter than the overdue limit, so this is the half-confirmed limit at work.
            for (int i = 0; i < 80; i++) {
                flyTick(c, 0);
            }
        });
        cheat("fly, teleport half confirmed", protocol, CheckType.SPEED, c -> {
            c.forward = 0;
            run(c, 40);
            int[] ids = c.data.beginTeleport();
            c.muteFrom = ids[1];
            c.ping(ids[0]);
            c.ping(ids[1]);
            run(c, 10);
            c.manual = true;
            for (int i = 0; i < 80; i++) {
                flyTick(c, 0.8);
            }
        });
        for (CheckType expected : new CheckType[]{CheckType.PING_WITHHELD, CheckType.VELOCITY_VERTICAL}) {
            if (expected == CheckType.VELOCITY_VERTICAL && protocol > 47 && protocol < 768) {
                // Standing still, these clients tick once a second: too few ticks to measure a push.
                continue;
            }
            cheat("no knockback, no ping answers", protocol, expected, c -> {
                c.muteFrom = 1;
                c.kbHorizontal = c.kbVertical = 0;
                knock(c);
                run(c, 200);
            });
        }
        if (protocol >= 768) {
            for (boolean never : new boolean[]{true, false}) {
                String how = never ? "never sent" : "stopped";
                SimulatedClient fly = new SimulatedClient(protocol, 7, never);
                fly.noTickEnd = true;
                fly.manual = true;
                for (int i = 0; i < 100; i++) {
                    flyTick(fly, 0.8);
                }
                run(fly, 10);
                check("cheat fly, tick end " + how + " got " + fly.violations(), fly.data.level(CheckType.SPEED) > 0);
                SimulatedClient hit = new SimulatedClient(protocol, 7, never);
                hit.noTickEnd = true;
                reach(hit, 4.5);
                run(hit, 40);
                check("cheat reach, tick end " + how + " got " + hit.violations(), hit.data.level(CheckType.REACH) > 0);
            }
            SimulatedClient silent = new SimulatedClient(protocol, 7, true);
            stand(silent, 4.5);
            silent.manual = true;
            attackEvery(silent, 40, 4);
            check("cheat reach without any movement packets got " + silent.violations(), silent.data.level(CheckType.REACH) > 0);
            SimulatedClient mute = new SimulatedClient(protocol, 7, true);
            mute.manual = true;
            mute.muteFrom = 1;
            attackEvery(mute, 40, 10);
            check("cheat sending nothing but attacks got " + mute.violations(), mute.data.level(CheckType.PING_WITHHELD) > 0);
            for (CheckType expected : new CheckType[]{CheckType.TIMER, CheckType.BAD_PACKETS}) {
                cheat("four moves per tick", protocol, expected, c -> {
                    c.manual = true;
                    for (int i = 0; i < 100; i++) {
                        for (int k = 0; k < 4; k++) {
                            c.packet(0, 0, 0.27, true);
                        }
                        c.endTick();
                        c.tick();
                    }
                });
            }
        }
        setbackTarget(protocol);
        noRescue(protocol);
    }

    /** The server never accepted the far position, so a setback must not go there. */
    private static void setbackTarget(int protocol) {
        SimulatedClient c = new SimulatedClient(protocol, 7);
        c.engine.settings().setbacks = true;
        c.forward = 0;
        run(c, 60);
        c.manual = true;
        double z = c.z;
        c.packet(0, 0, 40, true);
        c.endTick();
        c.packet(0, 1, 0, true);
        c.endTick();
        run(c, 5);
        check("setback goes to a real position protocol=" + protocol,
                c.lastSetback != null && Math.abs(c.lastSetback[2] - z) < 1);
    }

    /** Cheating on purpose while falling must not bring anyone back up. */
    private static void noRescue(int protocol) {
        SimulatedClient c = new SimulatedClient(protocol, 7);
        c.engine.settings().setbacks = true;
        c.forward = 0;
        run(c, 60);
        c.floor = false;
        c.manual = true;
        double my = 0;
        for (int i = 0; i < 40; i++) {
            my = (my - 0.08) * 0.98;
            c.packet(0, my, 0, i > 20);
            c.endTick();
            c.tick();
        }
        check("no setback out of a fall protocol=" + protocol + " got " + c.violations(),
                c.data.level(CheckType.GROUND_SPOOF) > 0 && c.lastSetback == null);
    }

    private static void flyTick(SimulatedClient c, double forward) {
        c.packet(0, 0.3, forward, false);
        c.endTick();
        c.tick();
    }

    /** The server moves the player on the spot; the client answers with its position. */
    private static void teleport(SimulatedClient c) {
        int[] ids = c.data.beginTeleport();
        c.ping(ids[0]);
        c.confirmTeleport();
        c.ping(ids[1]);
    }

    private static void cheats(int protocol) {
        boolean accurate = protocol <= 47 || protocol >= 768;
        cheat("hover", protocol, CheckType.FLY, c -> {
            c.y = 80;
            c.data.exemptMovement(10);
            c.hoverDy = 0;
            run(c, 80);
        });
        cheat("glide", protocol, CheckType.FLY, c -> {
            c.y = 90;
            c.data.exemptMovement(10);
            c.hoverDy = -0.1;
            run(c, 80);
        });
        cheat("speed +25%", protocol, CheckType.SPEED, c -> {
            c.speedBoost = 1.25;
            run(c, 100);
        });
        cheat("bunnyhop speed +20%", protocol, CheckType.SPEED, c -> {
            c.jump = true;
            c.speedBoost = 1.2;
            run(c, 200);
        });
        cheat("nofall", protocol, CheckType.GROUND_SPOOF, c -> {
            c.y = 180;
            c.ground = false;
            c.data.exemptMovement(10);
            c.spoofGround = true;
            run(c, 50);
        });
        cheat("noslow", protocol, CheckType.NOSLOW, c -> {
            c.using = true;
            c.noSlow = true;
            run(c, 80);
        });
        cheat("step", protocol, CheckType.STEP, c -> {
            c.extraMove(1.0, true);
            run(c, 10);
        });
        cheat("timer 1.1x", protocol, CheckType.TIMER, c -> {
            for (int i = 0; i < 300; i++) {
                c.tick();
                if (i % 10 == 0) {
                    c.later(t -> {
                        c.data.onMove(true, false, true, c.data.x + 0.05, c.data.y, c.data.z, 0, 0, t);
                        c.data.onTickEnd(t);
                    });
                }
            }
        });
        for (double kept : new double[]{0, 0.6}) {
            cheat("vertical knockback " + (int) (kept * 100) + "%", protocol, CheckType.VELOCITY_VERTICAL, c -> {
                c.kbVertical = kept;
                knock(c);
            });
        }
        cheat("horizontal knockback 0%", protocol, CheckType.VELOCITY_HORIZONTAL, c -> {
            c.kbHorizontal = 0;
            knock(c);
        });
        cheat("reach 3.4", protocol, CheckType.REACH, c -> reach(c, 3.4 + (protocol <= 47 ? 0.1 : 0)));
        cheat("attacking behind", protocol, CheckType.HITBOX, c -> {
            stand(c, 2);
            c.yaw = 180;
            attackEvery(c, 11, 12);
        });
        cheat("no swing", protocol, CheckType.KILLAURA_NOSWING, c -> {
            c.forward = 0;
            c.silentSwing = true;
            attackEvery(c, 11, 5);
        });
        cheat("container aura", protocol, CheckType.KILLAURA_INVENTORY, c -> {
            c.forward = 0;
            c.data.containersOpen = 1;
            attackEvery(c, 11, 2);
        });
        cheat("bot aim", protocol, CheckType.AIM_LOCK, c -> fight(c, 2400, true));
        cheat("no mouse grid", protocol, CheckType.AIM_GCD, c -> fight(c, 900, true));
        cheat("steady clicker", protocol, CheckType.CLICKER_STEADY, c -> {
            c.forward = 0.0;
            attackEvery(c, 2, 120);
        });
        cheat("40 cps", protocol, CheckType.CLICKER_CPS, c -> {
            for (int i = 0; i < 80; i++) {
                c.swing();
                c.swing();
                c.tick();
            }
        });
        cheat("snap aura", protocol, CheckType.AIM_SNAP, c -> {
            c.forward = 0;
            stand(c, 2);
            c.forward = 0.3;
            for (int i = 0; i < 10; i++) {
                c.yaw += i % 2 == 0 ? 90 : -90;
                c.attack();
                run(c, 8);
            }
        });
        cheat("packet criticals", protocol, CheckType.CRITICALS, c -> {
            c.forward = 0.3;
            for (int i = 0; i < 12; i++) {
                c.extraMove(0.0625, false);
                c.extraMove(0, false);
                c.attack();
                run(c, 12);
            }
        });
        cheat("scaffold", protocol, CheckType.PLACE_ROTATION, c -> {
            for (int i = 0; i < 12; i++) {
                c.later(t -> c.data.onPlace(1, (int) Math.floor(c.data.x), 63, (int) Math.floor(c.data.z) - 2));
                run(c, 5);
            }
        });
        cheat("far place", protocol, CheckType.PLACE_REACH, c -> {
            c.later(t -> c.data.onPlace(1, (int) c.data.x + 8, 63, (int) c.data.z));
            run(c, 10);
        });
        cheat("nuker", protocol, CheckType.BREAK_REACH, c -> {
            c.later(t -> c.data.onDig(true, false, false, (int) c.data.x + 8, 63, (int) c.data.z));
            run(c, 10);
        });
        cheat("bad pitch", protocol, CheckType.BAD_PACKETS, c -> {
            c.later(t -> c.data.onMove(false, true, true, 0, 0, 0, 0, 120, t));
            run(c, 10);
        });
        if (accurate) {
            cheat("multi aura", protocol, CheckType.KILLAURA_MULTI, c -> {
                c.attack();
                c.later(t -> c.data.onAttack(78, t));
                run(c, 10);
            });
            cheat("blink", protocol, CheckType.BLINK, c -> {
                c.freezePackets = true;
                run(c, 60);
            });
        }
        if (protocol <= 47) {
            cheat("autoblock", protocol, CheckType.AUTOBLOCK, c -> {
                c.forward = 0;
                for (int i = 0; i < 6; i++) {
                    c.later(t -> c.data.onUseItem());
                    c.attack();
                    run(c, 11);
                }
            });
        }
    }

    private static void knock(SimulatedClient c) {
        c.forward = 0;
        for (int i = 0; i < 8; i++) {
            c.knockback(0.4, 0.3608, 0);
            run(c, 30);
        }
    }

    private static void reach(SimulatedClient c, double distance) {
        stand(c, distance);
        attackEvery(c, 11, 5);
    }

    /** Both players still, facing each other, with this gap between eye and hitbox. */
    private static void stand(SimulatedClient c, double distance) {
        c.forward = 0;
        run(c, 40);
        c.yaw = 0;
        c.pitch = 0;
        c.moveTarget(c.x, c.z + distance + 0.3);
        run(c, 40);
    }

    private static void attackEvery(SimulatedClient c, int ticks, int times) {
        for (int i = 0; i < times; i++) {
            c.attack();
            run(c, ticks);
        }
    }

    // ---- Unit checks -------------------------------------------------------------------------------------

    /** 26.3: the confirmation carries the position, and nothing else excuses the jump. */
    private static void confirmedTeleports() {
        legit("far teleports", 777, 7, c -> {
            for (int i = 0; i < 10; i++) {
                run(c, 40);
                int[] ids = c.data.beginTeleport();
                c.ping(ids[0]);
                c.teleportBy(100, 70);
                c.ping(ids[1]);
            }
        });
        SimulatedClient c = new SimulatedClient(777, 7);
        double x = c.data.x;
        c.data.onTeleportConfirm(x + 50, c.data.y, c.data.z, 0, 0);
        check("unasked confirmation is ignored", c.data.x == x);
        c.ping(c.data.beginTeleport()[0]);
        c.forward = 0;
        run(c, 10);
        x = c.data.x;
        c.data.onTeleportConfirm(x + 50, c.data.y, c.data.z, 0, 0);
        check("due confirmation moves the player", c.data.x == x + 50);
    }

    /** 26.3: one packet can hold a path out and back, and the target may be hit anywhere on it. */
    private static void steppedPaths() {
        SimulatedClient c = new SimulatedClient(777, 7);
        c.data.entityMoved(SimulatedClient.TARGET, 0, 2, 0, 5);
        c.data.entityMoved(SimulatedClient.TARGET, 0, -2, 0, 10);
        run(c, 7);
        check("path in between still counts", top(c) > SimulatedClient.GROUND + 3.7);
        run(c, 20);
        check("finished path is forgotten", top(c) < SimulatedClient.GROUND + 1.9);
    }

    private static double top(SimulatedClient c) {
        return EntityTracker.possibleBox(c.data.entities.get(SimulatedClient.TARGET), 1).maxY;
    }

    private static void geometry() {
        Box box = Box.block(0, 0, 3);
        check("ray distance", Math.abs(box.rayDistance(0.5, 0.5, 0, 0, 0) - 3) < 1e-9);
        check("ray miss", Double.isInfinite(box.rayDistance(0.5, 0.5, 0, 180, 0)));
        check("ray inside", box.rayDistance(0.5, 0.5, 3.5, 90, 0) == 0);
        check("point distance", Math.abs(box.distance(0.5, 0.5, 0) - 3) < 1e-9);
        check("traits", BlockTraits.of("cave_air") == BlockTraits.AIR && BlockTraits.of("STATIONARY_WATER") == BlockTraits.LIQUID
                && (BlockTraits.of("oak_trapdoor") & BlockTraits.CLIMB) != 0 && BlockTraits.of("STONE") == BlockTraits.OTHER);
        check("26.3 blocks", (BlockTraits.of("shelf_mushroom") & BlockTraits.BOUNCY) != 0
                && (BlockTraits.of("straw_bed") & BlockTraits.BOUNCY) != 0
                && BlockTraits.of("poplar_shelf") == BlockTraits.OTHER && BlockTraits.of("red_shrub") == BlockTraits.OTHER);
    }

    private static void punishment() {
        SimulatedClient c = new SimulatedClient(47, 99);
        c.engine.settings().punish = true;
        for (int i = 0; i < 200; i++) {
            c.data.flag(CheckType.REACH, 1, "test");
        }
        check("one check alone never punishes", !c.lastLog.startsWith("COMMAND"));
        for (int i = 0; i < 20; i++) {
            c.data.flag(CheckType.VELOCITY_VERTICAL, 1, "test");
        }
        check("two checks together punish", c.lastLog.equals("COMMAND kick Tester Unfair advantage"));
        SimulatedClient off = new SimulatedClient(47, 98);
        off.engine.settings().disable(CheckType.REACH);
        off.data.flag(CheckType.REACH, 1, "test");
        check("disabled check is silent", off.violations().isEmpty());
    }

    private static void settings() {
        java.util.Properties p = new java.util.Properties();
        try {
            p.load(new java.io.StringReader(Settings.defaultFile()));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        Settings s = Settings.parse(p);
        java.util.Properties custom = new java.util.Properties();
        custom.setProperty("alerts.format", "&c&lVigil &8> &f%player% &7failed &f%check% &7x%vl% &8(&7%detail%&8) &7score &f%score%");
        check("old default alert loses its count", !Settings.parse(custom).alertFormat.contains("%vl%"));
        custom.setProperty("alerts.format", "%player% %vl%");
        check("own alert format is kept", Settings.parse(custom).alertFormat.equals("%player% %vl%"));
        java.util.Properties old = new java.util.Properties();
        old.setProperty("check.place-reach.enabled", "false");
        check("settings under a check's old name still count", !Settings.parse(old).enabled(CheckType.PLACE_REACH)
                && CheckType.byId("place-reach") == CheckType.PLACE_REACH
                && CheckType.byId("block-place-interaction") == CheckType.PLACE_REACH);
        check("default file parses back", s.maxReach == 3.0 && !s.punish && s.setbacks && s.enabled(CheckType.FLY)
                && s.punishCommand.startsWith("kick") && s.blockedBrands.length > 3);
    }

    private static void flagLog() {
        try {
            java.nio.file.Path file = java.nio.file.Files.createTempDirectory("vigil").resolve("flags.tsv");
            java.util.List<String> errors = new java.util.ArrayList<>();
            java.util.UUID uuid = new java.util.UUID(1, 1);
            FlagLog log = FlagLog.open(file, errors::add);
            Engine engine = new Engine(new SimulatedClient(47, 97), new Settings(), log);
            engine.player(uuid, "Tester", 47).flag(CheckType.FLY, 1, "old");
            for (int i = 0; i < 3; i++) {
                engine.find(uuid).flag(CheckType.REACH, 1, "3.4\tblocks");
            }
            engine.settings().disable(CheckType.STEP);
            engine.find(uuid).flag(CheckType.STEP, 1, "disabled");
            engine.remove(uuid);
            check("logs outlive a relog", engine.logs("tester").size() == 3);
            log.close();
            java.nio.file.Files.write(file, "broken line\n".getBytes(), java.nio.file.StandardOpenOption.APPEND);

            log = FlagLog.open(file, errors::add);
            engine = new Engine(new SimulatedClient(47, 97), new Settings(), log);
            java.util.List<String> lines = engine.logs("TESTER");
            String all = String.join("\n", lines).replaceAll("\u00a7.", "");
            check("logs outlive a restart -> " + all, lines.size() == 3
                    && all.startsWith("Tester failed 2 checks, 4 flags in total")
                    && all.contains("reach x3 - ") && all.contains("just now: 3.4 blocks") && all.contains("fly x1 - "));
            LogMenu menu = engine.logMenu("tester");
            check("menu shows the checks and their data", menu.icons.size() == 3 && menu.title.equals("Vigil logs: Tester")
                    && menu.icons.get(0).lore.toString().contains("Offline")
                    && loreOf(menu, "reach").contains("3.4 blocks (just now, 3 flags)"));
            check("menu has room for every check", 9 + CheckType.values().length <= LogMenu.ROWS * 9);
            check("no menu without flags", engine.logMenu("Nobody") == null);
            for (int i = 0; i < 15; i++) {
                log.record(uuid, "Tester", CheckType.SPEED, "moved " + i, 40, 1_000_000L * i);
            }
            FlagLog.Entry speed = log.of(uuid).get(2);
            check("the ten newest bursts are kept", speed.type == CheckType.SPEED && speed.count == 15
                    && speed.recent.size() == 10 && speed.recent.peekFirst().detail.equals("moved 14"));
            check("unknown player has no logs", engine.logs("Nobody").size() == 1);
            engine.player(new java.util.UUID(1, 2), "Tester", 47);
            check("a new owner of the name is not blamed", engine.logs("Tester").size() == 1);
            log.close();
            check("no log errors " + errors, errors.isEmpty());
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        check("ages", Engine.ago(-5).equals("just now") && Engine.ago(59999).equals("59s ago") && Engine.ago(59 * 60000L).equals("59m ago")
                && Engine.ago(47 * 3600000L).equals("47h ago") && Engine.ago(72 * 3600000L).equals("3d ago"));
    }

    private static String loreOf(LogMenu menu, String check) {
        for (LogMenu.Icon icon : menu.icons) {
            if (icon.name.endsWith(check)) {
                return String.join("\n", icon.lore).replaceAll("\u00a7.", "");
            }
        }
        return "";
    }

    // ---- Harness -----------------------------------------------------------------------------------------

    private static void legit(String name, int protocol, int seed, Consumer<SimulatedClient> scenario) {
        SimulatedClient c = new SimulatedClient(protocol, seed);
        scenario.accept(c);
        run(c, 40);
        Map<CheckType, Double> v = c.violations();
        check("legit " + name + " protocol=" + protocol + " seed=" + seed + " -> " + v + " " + c.lastLog, v.isEmpty());
    }

    private static void cheat(String name, int protocol, CheckType expected, Consumer<SimulatedClient> scenario) {
        SimulatedClient c = new SimulatedClient(protocol, 7);
        scenario.accept(c);
        run(c, 20);
        check("cheat " + name + " protocol=" + protocol + " expected " + expected + " got " + c.violations(),
                c.data.level(expected) > 0);
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name);
        }
    }
}
