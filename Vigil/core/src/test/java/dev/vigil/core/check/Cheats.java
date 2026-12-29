package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.world.BlockTraits;

import static dev.vigil.core.check.Scenario.attackEvery;
import static dev.vigil.core.check.Scenario.cheat;
import static dev.vigil.core.check.Scenario.fight;
import static dev.vigil.core.check.Scenario.knock;
import static dev.vigil.core.check.Scenario.reach;
import static dev.vigil.core.check.Scenario.run;
import static dev.vigil.core.check.Scenario.stand;

/** Cheats every check must catch. */
public final class Cheats {
    private Cheats() {
    }

    public static void all(int protocol) {
        boolean accurate = protocol <= Protocol.V1_8 || protocol >= Protocol.V1_21_2;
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
        cheat("strafing in the air", protocol, CheckType.STRAFE, c -> {
            c.jump = true;
            c.airStrafe = true;
            for (int i = 0; i < 200; i++) {
                c.mouse(8, 0);
                c.tick();
            }
        });
        cheat("sprinting backwards", protocol, CheckType.SPRINT, c -> {
            c.omniSprint = true;
            c.forward = -1;
            run(c, 100);
        });
        cheat("sprinting sideways", protocol, CheckType.SPRINT, c -> {
            c.omniSprint = true;
            c.forward = 0;
            c.strafe = 1;
            run(c, 100);
        });
        cheat("aura while eating", protocol, CheckType.KILLAURA_USING, c -> {
            stand(c, 2);
            // Since 1.9 an idle client reports no ticks to judge by.
            c.forward = 0.3;
            c.using = true;
            run(c, 20);
            attackEvery(c, 11, 6);
        });
        cheat("placing on air", protocol, CheckType.PLACE_AIR, c -> {
            c.forward = 0.3;
            c.pitch = 0;
            run(c, 20);
            for (int i = 0; i < 5; i++) {
                c.later(t -> c.data.onPlace(1, (int) Math.floor(c.data.x), 65, (int) Math.floor(c.data.z) + 1));
                run(c, 30);
            }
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
        cheat("reach 3.4", protocol, CheckType.REACH, c -> reach(c, 3.4 + (protocol <= Protocol.V1_8 ? 0.1 : 0)));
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
        if (protocol <= Protocol.V1_8) {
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

    /** Movement cheats near water, ice, ladders, walls and floors, where nothing used to be judged. */
    public static void onTerrain(int protocol) {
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

    /** Gains too small to see in a single tick. Ten seconds in the open must be enough. */
    public static void subtle(int protocol) {
        cheat("speed +5%", protocol, CheckType.SPEED, c -> {
            c.speedBoost = 1.05;
            run(c, 200);
        });
        cheat("bunnyhop speed +5%", protocol, CheckType.SPEED, c -> {
            c.jump = true;
            c.speedBoost = 1.05;
            run(c, 200);
        });
        cheat("noslow at half speed", protocol, CheckType.NOSLOW, c -> {
            c.forward = 0;
            run(c, 20);
            c.using = true;
            run(c, 20);
            c.manual = true;
            for (int i = 0; i < 100; i++) {
                c.packet(0, 0, 0.11, true);
                c.endTick();
                c.tick();
            }
        });
        hops("low gravity", protocol, 0.42, 0.07, false);
        hops("jumping a little higher", protocol, 0.44, 0.08, false);
        hops("dropping out of a jump", protocol, 0.42, 0.08, true);
    }

    private static void hops(String name, int protocol, double jump, double gravity, boolean drop) {
        cheat(name, protocol, CheckType.FLY, c -> {
            c.manual = true;
            for (int i = 0; i < 12; i++) {
                double my = jump;
                do {
                    double dy = Math.max(drop && my < 0 ? -3 : my, 64 - c.y);
                    c.packet(0, dy, 0.1, c.y + dy <= 64);
                    c.endTick();
                    c.tick();
                    my = (my - gravity) * 0.98;
                } while (c.y > 64);
            }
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
}
