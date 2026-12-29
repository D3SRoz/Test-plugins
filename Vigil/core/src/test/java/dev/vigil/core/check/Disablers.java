package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Results;

import static dev.vigil.core.check.Scenario.attackEvery;
import static dev.vigil.core.check.Scenario.cheat;
import static dev.vigil.core.check.Scenario.flyTick;
import static dev.vigil.core.check.Scenario.knock;
import static dev.vigil.core.check.Scenario.reach;
import static dev.vigil.core.check.Scenario.run;
import static dev.vigil.core.check.Scenario.stand;

/** Tricks that once switched checks off. */
public final class Disablers {
    private Disablers() {
    }

    public static void all(int protocol) {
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
            if (expected == CheckType.VELOCITY_VERTICAL && protocol > Protocol.V1_8 && protocol < Protocol.V1_21_2) {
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
        if (protocol >= Protocol.V1_21_2) {
            for (boolean never : new boolean[]{true, false}) {
                String how = never ? "never sent" : "stopped";
                SimulatedClient fly = new SimulatedClient(protocol, 7, never);
                fly.noTickEnd = true;
                fly.manual = true;
                for (int i = 0; i < 100; i++) {
                    flyTick(fly, 0.8);
                }
                run(fly, 10);
                Results.check("cheat fly, tick end " + how + " got " + fly.violations(), fly.data.level(CheckType.SPEED) > 0);
                SimulatedClient hit = new SimulatedClient(protocol, 7, never);
                hit.noTickEnd = true;
                reach(hit, 4.5);
                run(hit, 40);
                Results.check("cheat reach, tick end " + how + " got " + hit.violations(), hit.data.level(CheckType.REACH) > 0);
            }
            SimulatedClient silent = new SimulatedClient(protocol, 7, true);
            stand(silent, 4.5);
            silent.manual = true;
            attackEvery(silent, 40, 4);
            Results.check("cheat reach without any movement packets got " + silent.violations(), silent.data.level(CheckType.REACH) > 0);
            SimulatedClient mute = new SimulatedClient(protocol, 7, true);
            mute.manual = true;
            mute.muteFrom = 1;
            attackEvery(mute, 40, 10);
            Results.check("cheat sending nothing but attacks got " + mute.violations(), mute.data.level(CheckType.PING_WITHHELD) > 0);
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
        Results.check("setback goes to a real position protocol=" + protocol,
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
        Results.check("no setback out of a fall protocol=" + protocol + " got " + c.violations(),
                c.data.level(CheckType.GROUND_SPOOF) > 0 && c.lastSetback == null);
    }
}
