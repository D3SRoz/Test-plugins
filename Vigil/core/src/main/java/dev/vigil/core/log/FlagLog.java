package dev.vigil.core.log;

import dev.vigil.core.check.CheckType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Every check each player has ever failed, for /logs. Unlike the score this never decays, and it survives relogs
 * and restarts. One tab-separated line per player and check, written by a thread of its own: uuid, name, check, flags,
 * time and detail of the last one, then count, time, ping and detail of each recent burst.
 */
public final class FlagLog {
    private static final int BURSTS = 10;
    private static final long BURST_MS = 5000;

    /** Flags in quick succession. A cheat fails several times a second, and that must not push out what came before. */
    static final class Burst {
        final long start;
        long count;
        int ping;
        String detail;

        Burst(long start, long count, int ping, String detail) {
            this.start = start;
            this.count = count;
            this.ping = ping;
            this.detail = detail;
        }
    }

    static final class Entry {
        final CheckType type;
        long count;
        long last;
        String detail;
        /** Newest first. */
        final Deque<Burst> recent = new ArrayDeque<>();

        Entry(CheckType type, long count, long last, String detail) {
            this.type = type;
            this.count = count;
            this.last = last;
            this.detail = detail;
        }

        Entry copy() {
            Entry copy = new Entry(type, count, last, detail);
            for (Burst burst : recent) {
                copy.recent.add(new Burst(burst.start, burst.count, burst.ping, burst.detail));
            }
            return copy;
        }
    }

    private static final class History {
        String name;
        final Map<CheckType, Entry> entries = new EnumMap<>(CheckType.class);

        long last() {
            long last = 0;
            for (Entry entry : entries.values()) {
                last = Math.max(last, entry.last);
            }
            return last;
        }
    }

    /** Null keeps everything in memory only. */
    private final Path file;
    private final Consumer<String> errors;
    private final Map<UUID, History> players = new HashMap<>();
    private boolean dirty;
    private ScheduledExecutorService writer;

    private FlagLog(Path file, Consumer<String> errors) {
        this.file = file;
        this.errors = errors;
    }

    public static FlagLog inMemory() {
        return new FlagLog(null, message -> { });
    }

    /** Reads the file if there is one, and saves changes every 30 seconds until {@link #close}. */
    public static FlagLog open(Path file, Consumer<String> errors) {
        FlagLog log = new FlagLog(file, errors);
        try {
            if (Files.exists(file)) {
                // Decoded leniently: one damaged line must not cost the rest.
                for (String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\n")) {
                    log.read(line);
                }
            }
        } catch (IOException e) {
            errors.accept("Cannot read " + file + ", so new flags will not be saved: " + e);
            return new FlagLog(null, errors);
        }
        log.writer = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "Vigil flag log");
            thread.setDaemon(true);
            return thread;
        });
        log.writer.scheduleWithFixedDelay(log::save, 30, 30, TimeUnit.SECONDS);
        return log;
    }

    public void close() {
        if (writer != null) {
            writer.shutdown();
            try {
                writer.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            save();
        }
    }

    /** Called from network threads. */
    public synchronized void record(UUID uuid, String name, CheckType type, String detail, int ping, long now) {
        History history = players.computeIfAbsent(uuid, id -> new History());
        history.name = name;
        Entry entry = history.entries.computeIfAbsent(type, t -> new Entry(t, 0, 0, ""));
        entry.count++;
        entry.last = now;
        entry.detail = detail;
        Burst burst = entry.recent.peekFirst();
        if (burst != null && Math.abs(now - burst.start) < BURST_MS) {
            burst.count++;
            burst.ping = ping;
            burst.detail = detail;
        } else {
            entry.recent.addFirst(new Burst(now, 1, ping, detail));
            if (entry.recent.size() > BURSTS) {
                entry.recent.removeLast();
            }
        }
        dirty = true;
    }

    /** The player who last used this name, or null if nobody by that name was ever flagged. */
    public synchronized UUID find(String name) {
        UUID found = null;
        long latest = -1;
        for (Map.Entry<UUID, History> player : players.entrySet()) {
            History history = player.getValue();
            if (name.equalsIgnoreCase(history.name) && history.last() > latest) {
                found = player.getKey();
                latest = history.last();
            }
        }
        return found;
    }

    public synchronized String name(UUID uuid) {
        History history = players.get(uuid);
        return history == null ? null : history.name;
    }

    /** Copies, most recently failed first. */
    synchronized List<Entry> of(UUID uuid) {
        List<Entry> out = new ArrayList<>();
        History history = players.get(uuid);
        if (history != null) {
            for (Entry entry : history.entries.values()) {
                out.add(entry.copy());
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.last, a.last));
        return out;
    }

    private void read(String line) {
        String[] part = line.split("\t", -1);
        CheckType type = part.length < 6 ? null : CheckType.byId(part[2]);
        if (type == null) {
            return;
        }
        try {
            UUID uuid = UUID.fromString(part[0]);
            Entry entry = new Entry(type, Long.parseLong(part[3]), Long.parseLong(part[4]), part[5].trim());
            for (int i = 6; i + 3 < part.length; i += 4) {
                entry.recent.addLast(new Burst(Long.parseLong(part[i + 1]), Long.parseLong(part[i]),
                        Integer.parseInt(part[i + 2]), part[i + 3].trim()));
            }
            History history = players.computeIfAbsent(uuid, id -> new History());
            history.name = part[1];
            history.entries.put(type, entry);
        } catch (IllegalArgumentException ignored) {
            // A damaged line.
        }
    }

    private synchronized String takeChanges() {
        if (!dirty) {
            return null;
        }
        dirty = false;
        StringBuilder out = new StringBuilder();
        for (Map.Entry<UUID, History> player : players.entrySet()) {
            for (Entry entry : player.getValue().entries.values()) {
                out.append(player.getKey()).append('\t').append(clean(player.getValue().name)).append('\t')
                        .append(entry.type.id).append('\t').append(entry.count).append('\t').append(entry.last)
                        .append('\t').append(clean(entry.detail));
                for (Burst burst : entry.recent) {
                    out.append('\t').append(burst.count).append('\t').append(burst.start).append('\t')
                            .append(burst.ping).append('\t').append(clean(burst.detail));
                }
                out.append('\n');
            }
        }
        return out.toString();
    }

    private void save() {
        String content = takeChanges();
        if (content == null) {
            return;
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            // Written beside the old file and swapped in, so a crash cannot leave half a log.
            Path next = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(next, content.getBytes(StandardCharsets.UTF_8));
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            synchronized (this) {
                dirty = true;
            }
            errors.accept("Cannot save " + file + ": " + e);
        }
    }

    private static String clean(String text) {
        return String.valueOf(text).replaceAll("[\t\r\n]", " ");
    }
}
