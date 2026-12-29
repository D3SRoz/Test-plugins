package dev.vigil.core.log;

import dev.vigil.core.Engine;
import dev.vigil.core.Results;
import dev.vigil.core.Settings;
import dev.vigil.core.Text;
import dev.vigil.core.check.CheckType;
import dev.vigil.core.check.SimulatedClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The flag log on disk, and what /logs shows of it. */
public final class FlagLogTest {
    private FlagLogTest() {
    }

    public static void run() {
        try {
            Path file = Files.createTempDirectory("vigil").resolve("flags.tsv");
            List<String> errors = new ArrayList<>();
            UUID uuid = new UUID(1, 1);
            FlagLog log = FlagLog.open(file, errors::add);
            Engine engine = new Engine(new SimulatedClient(47, 97), new Settings(), log);
            SimulatedClient.flag(engine.player(uuid, "Tester", 47), CheckType.FLY, "old");
            for (int i = 0; i < 3; i++) {
                SimulatedClient.flag(engine.find(uuid), CheckType.REACH, "3.4\tblocks");
            }
            engine.settings().disable(CheckType.STEP);
            SimulatedClient.flag(engine.find(uuid), CheckType.STEP, "disabled");
            engine.remove(uuid);
            Results.check("logs outlive a relog", engine.logs("tester").size() == 3);
            log.close();
            Files.write(file, "broken line\n".getBytes(), StandardOpenOption.APPEND);

            log = FlagLog.open(file, errors::add);
            engine = new Engine(new SimulatedClient(47, 97), new Settings(), log);
            List<String> lines = engine.logs("TESTER");
            String all = String.join("\n", lines).replaceAll("\u00a7.", "");
            Results.check("logs outlive a restart -> " + all, lines.size() == 3
                    && all.startsWith("Tester failed 2 checks, 4 flags in total")
                    && all.contains("reach x3 - ") && all.contains("just now: 3.4 blocks") && all.contains("fly x1 - "));
            LogMenu menu = engine.logMenu("tester");
            Results.check("menu shows the checks and their data", menu.icons.size() == 3 && menu.title.equals("Vigil logs: Tester")
                    && menu.icons.get(0).lore.toString().contains("Offline")
                    && loreOf(menu, "reach").contains("3.4 blocks (just now, 3 flags)"));
            Results.check("menu has room for every check", 9 + CheckType.values().length <= LogMenu.ROWS * 9);
            Results.check("no menu without flags", engine.logMenu("Nobody") == null);
            for (int i = 0; i < 15; i++) {
                log.record(uuid, "Tester", CheckType.SPEED, "moved " + i, 40, 1_000_000L * i);
            }
            FlagLog.Entry speed = log.of(uuid).get(2);
            Results.check("the ten newest bursts are kept", speed.type == CheckType.SPEED && speed.count == 15
                    && speed.recent.size() == 10 && speed.recent.peekFirst().detail.equals("moved 14"));
            Results.check("unknown player has no logs", engine.logs("Nobody").size() == 1);
            engine.player(new UUID(1, 2), "Tester", 47);
            Results.check("a new owner of the name is not blamed", engine.logs("Tester").size() == 1);
            log.close();
            Results.check("no log errors " + errors, errors.isEmpty());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        Results.check("ages", Text.ago(-5).equals("just now") && Text.ago(59999).equals("59s ago") && Text.ago(59 * 60000L).equals("59m ago")
                && Text.ago(47 * 3600000L).equals("47h ago") && Text.ago(72 * 3600000L).equals("3d ago"));
    }

    private static String loreOf(LogMenu menu, String check) {
        for (LogMenu.Icon icon : menu.icons) {
            if (icon.name.endsWith(check)) {
                return String.join("\n", icon.lore).replaceAll("\u00a7.", "");
            }
        }
        return "";
    }
}
