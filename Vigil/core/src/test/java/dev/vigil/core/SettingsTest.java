package dev.vigil.core;

import dev.vigil.core.check.CheckType;

import java.io.IOException;
import java.io.StringReader;
import java.util.Properties;

/** Reading vigil.properties, including files written by earlier versions. */
public final class SettingsTest {
    private SettingsTest() {
    }

    public static void run() {
        Properties p = new Properties();
        try {
            p.load(new StringReader(Settings.defaultFile()));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        Settings s = Settings.parse(p);
        Properties custom = new Properties();
        custom.setProperty("alerts.format", "&c&lVigil &8> &f%player% &7failed &f%check% &7x%vl% &8(&7%detail%&8) &7score &f%score%");
        Results.check("old default alert loses its count", !Settings.parse(custom).alertFormat.contains("%vl%"));
        custom.setProperty("alerts.format", "%player% %vl%");
        Results.check("own alert format is kept", Settings.parse(custom).alertFormat.equals("%player% %vl%"));
        Properties old = new Properties();
        old.setProperty("check.place-reach.enabled", "false");
        Results.check("settings under a check's old name still count", !Settings.parse(old).enabled(CheckType.PLACE_REACH)
                && CheckType.byId("place-reach") == CheckType.PLACE_REACH
                && CheckType.byId("block-place-interaction") == CheckType.PLACE_REACH);
        Results.check("default file parses back", s.maxReach == 3.0 && !s.punish && s.setbacks && s.enabled(CheckType.FLY)
                && s.punishCommand.startsWith("kick") && s.blockedBrands.length > 3);
    }
}
