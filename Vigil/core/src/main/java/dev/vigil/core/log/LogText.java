package dev.vigil.core.log;

import dev.vigil.core.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What /logs prints where there is no menu, such as in the console. */
public final class LogText {
    private LogText() {
    }

    public static List<String> of(FlagLog log, UUID player, String name, long now) {
        List<FlagLog.Entry> entries = log.of(player);
        List<String> lines = new ArrayList<>();
        if (entries.isEmpty()) {
            lines.add("&f" + name + " &7has not failed any checks");
        } else {
            long total = 0;
            for (FlagLog.Entry entry : entries) {
                total += entry.count;
            }
            lines.add("&f" + name + " &7failed &f" + entries.size() + (entries.size() == 1 ? " check" : " checks")
                    + "&7, &f" + total + (total == 1 ? " flag" : " flags") + " &7in total");
            for (FlagLog.Entry entry : entries) {
                lines.add("&c" + entry.type.id + " &fx" + entry.count + " &8- &7" + entry.type.description
                        + " &8(&7" + Text.ago(now - entry.last) + ": " + entry.detail + "&8)");
            }
        }
        lines.replaceAll(Text::color);
        return lines;
    }
}
