package dev.vigil.core;

/** One alert for each vein, whatever it is made of. */
final class OreAlertsTest {
    private OreAlertsTest() {
    }

    static void run() {
        OreAlerts ores = new OreAlerts();
        Results.check("no ore, no alert", ores.finished(0, false) == null && ores.finished(0, true) == null);
        for (int i = 0; i < 4; i++) {
            ores.mined(OreAlerts.plainName(i < 2 ? "DIAMOND_ORE" : "DEEPSLATE_DIAMOND_ORE"), 1000 * i);
            Results.check("a vein is not finished yet", ores.finished(1000 * i + 900, false) == null);
        }
        Results.check("one alert for the vein", "4x diamond ore".equals(ores.finished(7000, false)));
        Results.check("only one", ores.finished(20_000, false) == null);
        ores.mined("diamond_ore", 30_000);
        ores.mined("ancient_debris", 30_500);
        Results.check("leaving reports at once", "1x diamond ore, 1x ancient debris".equals(ores.finished(30_600, true)));
        int told = 0;
        for (int t = 0; t < 120_000; t += 1000) {
            ores.mined("diamond_ore", t);
            told += ores.finished(t, false) == null ? 0 : 1;
        }
        Results.check("an ore field is reported now and then, got " + told, told == 3);
    }
}
