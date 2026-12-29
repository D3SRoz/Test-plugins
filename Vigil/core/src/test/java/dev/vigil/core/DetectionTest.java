package dev.vigil.core;

import dev.vigil.core.check.Cheats;
import dev.vigil.core.check.Disablers;
import dev.vigil.core.check.HonestPlay;
import dev.vigil.core.check.InventoryTest;
import dev.vigil.core.check.PunishmentTest;
import dev.vigil.core.check.RidingTest;
import dev.vigil.core.log.FlagLogTest;
import dev.vigil.core.world.GeometryTest;

/** Plain main-method tests, so they run with nothing but a JDK: legit play must be silent, cheats must not. */
public final class DetectionTest {
    private static final int[] PROTOCOLS = {47, 340, 763, 776, 777};

    public static void main(String[] args) {
        for (int protocol : PROTOCOLS) {
            HonestPlay.ordinary(protocol);
            HonestPlay.edgeCases(protocol);
            HonestPlay.terrain(protocol);
            Cheats.all(protocol);
            Disablers.all(protocol);
            Cheats.onTerrain(protocol);
            Cheats.subtle(protocol);
            InventoryTest.run(protocol);
            RidingTest.run(protocol);
        }
        HonestPlay.confirmedTeleports();
        HonestPlay.steppedPaths();
        GeometryTest.run();
        PunishmentTest.run();
        OreAlertsTest.run();
        SettingsTest.run();
        FlagLogTest.run();
        if (!Results.allPassed()) {
            System.exit(1);
        }
    }
}
