package dev.vigil.core.check;

import dev.vigil.core.Protocol;

import static dev.vigil.core.check.Scenario.cheat;
import static dev.vigil.core.check.Scenario.legit;

/** Looting chests by hand and by machine. */
public final class InventoryTest {
    private InventoryTest() {
    }

    public static void run(int protocol) {
        for (int seed = 1; seed <= 10; seed++) {
            legit("looting chests", protocol, seed, c -> {
                c.latency = 40 + c.random.nextInt(300);
                for (int chest = 0; chest < 15; chest++) {
                    open(c);
                    int slot = c.random.nextInt(27);
                    for (int i = 0; i < 14; i++) {
                        int next = c.random.nextInt(27);
                        double far = Math.hypot(next % 9 - slot % 9, next / 9 - slot / 9);
                        slot = next;
                        // A very quick hand: 100 ms and another 35 for each slot crossed.
                        Scenario.run(c, (int) Math.max(1, Math.round(2 + far * 0.7 + c.random.nextGaussian() * 0.8)));
                        click(c, slot);
                    }
                    close(c);
                }
            });
            legit("shift and double click, and dragging across a chest", protocol, seed, c -> {
                for (int chest = 0; chest < 10; chest++) {
                    open(c);
                    click(c, 13);
                    Scenario.run(c, 3);
                    for (int slot = 0; slot < 54; slot += 1 + c.random.nextInt(4)) {
                        click(c, slot);
                    }
                    Scenario.run(c, 8);
                    for (int i = 0; i < 54; i++) {
                        click(c, i / 9 % 2 == 0 ? i : i / 9 * 9 + 8 - i % 9);
                        Scenario.run(c, i % 2);
                    }
                    close(c);
                }
            });
        }
        if (protocol > Protocol.V1_8 && protocol < Protocol.V1_21_2) {
            // Idle, these clients report no ticks to measure a click by.
            return;
        }
        for (int delay : new int[]{1, 2, 4}) {
            cheat("chest stealer every " + delay + " ticks", protocol, CheckType.INVENTORY_STEAL, c -> {
                for (int chest = 0; chest < 4; chest++) {
                    open(c);
                    for (int slot = 0; slot < 54; slot += 2 + c.random.nextInt(5)) {
                        click(c, slot);
                        Scenario.run(c, delay);
                    }
                    close(c);
                }
            });
        }
        cheat("sorting the inventory on the run", protocol, CheckType.INVENTORY_LOOK, c -> {
            for (int i = 0; i < 100; i++) {
                c.mouse(5, 0);
                if (i % 8 == 0) {
                    c.later(t -> c.data.onWindowClick(0, 20, false));
                }
                c.tick();
            }
        });
        cheat("auto armor in a fight", protocol, CheckType.INVENTORY_LOOK, c -> {
            c.forward = 0;
            for (int i = 0; i < 5; i++) {
                c.later(t -> c.data.onWindowClick(0, 6, true));
                c.attack();
                Scenario.run(c, 11);
            }
        });
    }

    private static void open(SimulatedClient c) {
        c.forward = 0;
        c.mouse(20, 0);
        Scenario.run(c, 5);
        c.data.onMenuOpened(true);
        c.ping(c.data.containerOpened());
        Scenario.run(c, 20);
    }

    private static void click(SimulatedClient c, int slot) {
        c.later(t -> c.data.onWindowClick(1, slot, true));
    }

    /** Closed and turned away within the tick of the last click, as fast as anyone could. */
    private static void close(SimulatedClient c) {
        c.later(t -> c.data.onClientCloseWindow());
        c.forward = 1;
        for (int i = 0; i < 10; i++) {
            c.mouse(9, 1);
            c.tick();
        }
    }
}
