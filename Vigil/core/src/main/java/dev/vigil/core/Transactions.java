package dev.vigil.core;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Pings the client must answer in order. An answer proves the client has processed everything sent before it,
 * which is how the checks know what the player could see, whatever their latency.
 */
public final class Transactions {
    private static final int FIRST = -20000;
    private static final int LAST = -29999;

    private static final class Sent {
        final int id;
        final long at;

        Sent(int id, long at) {
            this.id = id;
            this.at = at;
        }
    }

    private int nextId = FIRST;
    private final Map<Integer, Runnable> callbacks = new HashMap<>();
    private final ArrayDeque<Sent> pending = new ArrayDeque<>();
    /** How many have been written to the client, and how many of those it has answered. */
    long sent;
    long confirmed;
    /** Send time of the newest answered ping: the client cannot be living earlier than this. */
    long confirmedSentAt;
    /** Latest measured latency, read by the server thread. */
    volatile int roundTrip;

    /** Reserves an id. The callback runs on the network thread once the client answers. */
    public synchronized int allocate(Runnable onConfirm) {
        int id = nextId;
        nextId = nextId == LAST ? FIRST : nextId - 1;
        if (onConfirm != null) {
            callbacks.put(id, onConfirm);
        }
        return id;
    }

    public static boolean isOurs(int id) {
        return id <= FIRST && id >= LAST;
    }

    void onSent(int id, long now) {
        if (isOurs(id)) {
            pending.add(new Sent(id, now));
            sent++;
        }
    }

    /** Returns true if this answered one of our pings. */
    boolean onAnswer(int id, long now) {
        boolean known = false;
        for (Sent s : pending) {
            if (s.id == id) {
                known = true;
                break;
            }
        }
        if (!known) {
            return false;
        }
        Sent head;
        do {
            head = pending.poll();
            confirmed++;
            confirmedSentAt = head.at;
            roundTrip = (int) Math.min(30_000, Math.max(0, now - head.at));
            Runnable callback;
            synchronized (this) {
                callback = callbacks.remove(head.id);
            }
            if (callback != null) {
                callback.run();
            }
        } while (head.id != id);
        return true;
    }
}
