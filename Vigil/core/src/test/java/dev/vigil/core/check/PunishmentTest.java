package dev.vigil.core.check;

import dev.vigil.core.Results;

/** When a score turns into a punishment. */
public final class PunishmentTest {
    private PunishmentTest() {
    }

    public static void run() {
        SimulatedClient c = new SimulatedClient(47, 99);
        c.engine.settings().punish = true;
        for (int i = 0; i < 200; i++) {
            c.data.flag(CheckType.REACH, 1, "test");
        }
        Results.check("one check alone never punishes", !c.lastLog.startsWith("COMMAND"));
        for (int i = 0; i < 20; i++) {
            c.data.flag(CheckType.VELOCITY_VERTICAL, 1, "test");
        }
        Results.check("two checks together punish", c.lastLog.equals("COMMAND kick Tester Unfair advantage"));
        SimulatedClient off = new SimulatedClient(47, 98);
        off.engine.settings().disable(CheckType.REACH);
        off.data.flag(CheckType.REACH, 1, "test");
        Results.check("disabled check is silent", off.violations().isEmpty());
    }
}
