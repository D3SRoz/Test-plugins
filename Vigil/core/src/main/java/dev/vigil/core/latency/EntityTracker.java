package dev.vigil.core.latency;

import dev.vigil.core.world.Box;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/** Where this client may currently see each entity, given what has been sent and what it has confirmed. */
public final class EntityTracker {
    /** Vanilla smooths entity movement over three ticks, unless a 26.3 server says otherwise. */
    public static final int INTERPOLATION = 3;
    private static final int MAX_INTERPOLATION = 20;
    /** Clients that are idle, or hide their ticks, have certainly caught up after this long. */
    private static final long INTERPOLATION_LIMIT_MS = 2000;
    private static final int MAX_SAMPLES = 200;

    private static final class Sample {
        final double x, y, z;
        final long sentIndex;
        /** Client ticks from receiving this position to showing it. */
        final int ticks;
        long confirmedIndex = -1;
        long confirmedAt;
        int confirmedTick;

        Sample(double x, double y, double z, long sentIndex, int ticks) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.sentIndex = sentIndex;
            this.ticks = Math.max(INTERPOLATION, Math.min(MAX_INTERPOLATION, ticks));
        }
    }

    public static final class Tracked {
        public final boolean player;
        final boolean standable;
        final ArrayDeque<Sample> samples = new ArrayDeque<>();

        Tracked(boolean player, boolean standable) {
            this.player = player;
            this.standable = standable;
        }
    }

    private final Map<Integer, Tracked> entities = new HashMap<>();
    private final Transactions transactions;

    public EntityTracker(Transactions transactions) {
        this.transactions = transactions;
    }

    public void spawn(int id, String type, double x, double y, double z) {
        String t = type.toUpperCase(Locale.ROOT);
        boolean standable = t.contains("BOAT") || t.contains("RAFT") || t.contains("SHULKER") || t.contains("GHAST")
                || t.contains("MINECART") || t.contains("CUBE") || t.contains("SLIME");
        Tracked e = new Tracked(t.endsWith("PLAYER"), standable);
        e.samples.add(new Sample(x, y, z, transactions.sent, INTERPOLATION));
        entities.put(id, e);
    }

    public void moveBy(int id, double dx, double dy, double dz, int ticks) {
        Tracked e = entities.get(id);
        if (e != null) {
            Sample last = e.samples.getLast();
            e.samples.add(new Sample(last.x + dx, last.y + dy, last.z + dz, transactions.sent, ticks));
        }
    }

    public void moveTo(int id, double x, double y, double z, int ticks) {
        Tracked e = entities.get(id);
        if (e != null) {
            e.samples.add(new Sample(x, y, z, transactions.sent, ticks));
        }
    }

    public void remove(int id) {
        entities.remove(id);
    }

    public void clear() {
        entities.clear();
    }

    public Tracked get(int id) {
        return entities.get(id);
    }

    /** Drops positions the client can no longer be showing. Runs whenever pings are answered. */
    public void prune(long now, int clientTick) {
        for (Tracked e : entities.values()) {
            for (Sample s : e.samples) {
                if (s.confirmedIndex < 0 && transactions.confirmed > s.sentIndex) {
                    s.confirmedIndex = transactions.confirmed;
                    s.confirmedAt = now;
                    s.confirmedTick = clientTick;
                }
            }
            while (e.samples.size() > 1) {
                Iterator<Sample> it = e.samples.iterator();
                it.next();
                Sample second = it.next();
                // Keep old positions a little longer than the smoothing takes. After a stall many pings are
                // answered in one client tick, so ticks have to pass as well.
                if (e.samples.size() > MAX_SAMPLES || second.confirmedIndex >= 0
                        && transactions.confirmed - second.confirmedIndex >= second.ticks + 2
                        && now - second.confirmedAt >= (second.ticks + 2) * 50L
                        && (clientTick - second.confirmedTick >= second.ticks + 1
                        || now - second.confirmedAt >= INTERPOLATION_LIMIT_MS)) {
                    e.samples.poll();
                } else {
                    break;
                }
            }
        }
    }

    /** Smallest box containing every place the entity's hitbox may be on the client's screen. */
    public static Box possibleBox(Tracked e, double scale) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Sample s : e.samples) {
            minX = Math.min(minX, s.x);
            minY = Math.min(minY, s.y);
            minZ = Math.min(minZ, s.z);
            maxX = Math.max(maxX, s.x);
            maxY = Math.max(maxY, s.y);
            maxZ = Math.max(maxZ, s.z);
        }
        double half = 0.3 * scale;
        return new Box(minX - half, minY, minZ - half, maxX + half, maxY + 1.8 * scale, maxZ + half);
    }

    public boolean standableNear(double x, double y, double z) {
        for (Tracked e : entities.values()) {
            if (e.standable && possibleBox(e, 1).distance(x, y, z) < 4) {
                return true;
            }
        }
        return false;
    }

    /** Entities close enough to shove the player. */
    public int touching(double x, double y, double z) {
        int count = 0;
        for (Tracked e : entities.values()) {
            if (possibleBox(e, 1).distance(x, y + 0.9, z) < 1.2) {
                count++;
            }
        }
        return count;
    }
}
