package dev.vigil.core.log;

import dev.vigil.core.Settings;
import dev.vigil.core.Text;
import dev.vigil.core.check.CheckType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** What the /logs menu shows, for the platform to draw: the player on top, one item per failed check below. */
public final class LogMenu {
    public static final int ROWS = 5;
    /** The player's head. Clicking it refreshes the menu. */
    public static final int HEAD_SLOT = 4;
    private static final int FIRST_CHECK_SLOT = 9;

    public static final class Icon {
        public final int slot;
        /** An item id that is the same from 1.8 to today, or null for the player's head. */
        public final String item;
        public final String name;
        public final List<String> lore;

        Icon(int slot, String item, String name, List<String> lore) {
            this.slot = slot;
            this.item = item;
            this.name = Text.color(name);
            this.lore = new ArrayList<>();
            for (String line : lore) {
                this.lore.add(Text.color(line));
            }
        }
    }

    public final UUID player;
    public final String title;
    public final List<Icon> icons = new ArrayList<>();

    /** Null if the player never failed a check. {@code status} is what is known about the player right now, empty if they are offline. */
    public static LogMenu of(FlagLog log, UUID player, String name, List<String> status, Settings settings, long now) {
        List<FlagLog.Entry> entries = log.of(player);
        return entries.isEmpty() ? null : new LogMenu(player, name, status, entries, settings, now);
    }

    private LogMenu(UUID player, String name, List<String> status, List<FlagLog.Entry> entries, Settings settings,
                    long now) {
        this.player = player;
        this.title = "Vigil logs: " + name;
        long total = 0;
        int slot = FIRST_CHECK_SLOT;
        for (FlagLog.Entry entry : entries) {
            total += entry.count;
            icons.add(new Icon(slot++, item(entry.type), "&c&l" + entry.type.id, describe(entry, settings, now)));
        }
        List<String> lore = new ArrayList<>();
        lore.add("&7Checks failed: &f" + entries.size());
        lore.add("&7Flags in total: &f" + total);
        lore.add("");
        lore.addAll(status.isEmpty() ? Collections.singletonList("&8Offline") : status);
        lore.add("");
        lore.add("&eClick to refresh");
        icons.add(0, new Icon(HEAD_SLOT, null, "&f&l" + name, lore));
    }

    private static List<String> describe(FlagLog.Entry entry, Settings settings, long now) {
        List<String> lore = new ArrayList<>();
        lore.add("&7" + entry.type.description);
        lore.add("");
        lore.add("&7Flags: &f" + entry.count);
        lore.add("&7Last flag: &f" + Text.ago(now - entry.last));
        lore.add("&7Score per flag: &f" + Text.round(settings.weight(entry.type)));
        lore.add("");
        lore.add("&7Recent:");
        if (entry.recent.isEmpty()) {
            // Logged by a version that only kept the last detail.
            lore.add("&8- &f" + entry.detail);
        }
        for (FlagLog.Burst burst : entry.recent) {
            lore.add("&8- &f" + burst.detail + " &8(" + Text.ago(now - burst.start)
                    + (burst.ping < 0 ? "" : ", ping " + burst.ping)
                    + (burst.count > 1 ? ", " + burst.count + " flags" : "") + ")");
        }
        return lore;
    }

    private static String item(CheckType type) {
        String id = type.id;
        if (id.startsWith("aim")) {
            return "ender_pearl";
        }
        if (id.startsWith("autoclicker")) {
            return "lever";
        }
        if (id.startsWith("velocity")) {
            return "slime_ball";
        }
        if (id.startsWith("inventory")) {
            return "chest";
        }
        if (id.contains("place") || id.startsWith("break")) {
            return "stone";
        }
        switch (type) {
            case FLY:
            case SPEED:
            case STRAFE:
            case SPRINT:
            case NOSLOW:
            case STEP:
            case GROUND_SPOOF:
                return "feather";
            case TIMER:
            case BLINK:
            case PING_WITHHELD:
                return "compass";
            case VEHICLE:
                return "saddle";
            case BAD_PACKETS:
                return "paper";
            default:
                return "blaze_rod";
        }
    }
}
