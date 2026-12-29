package dev.vigil.core.latency;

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
    private static final long OVERDUE_MS = 5000;
    private static final long OVERDUE_GRACE_MS = 2000;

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
    private long overdueSince = -1;
    private boolean withholding;
    /** How many have been written to the client, and how many of those it has answered. */
    long sent;
    long confirmed;
    /** Send time of the newest answered ping: the client cannot be living earlier than this. */
    public long confirmedSentAt;
    /** Latest measured latency, read by the server thread. */
    public volatile int roundTrip;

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

    public void onSent(int id, long now) {
        if (isOurs(id)) {
            pending.add(new Sent(id, now));
            sent++;
        }
    }

    /**
     * Treats overdue pings as answered when the client goes on playing without answering them, so holding answers
     * back cannot suspend the checks. Call when the client acts. Returns true if any were given up on.
     *
     * <p>After an outage, movement from before it arrives ahead of the answers, hence the grace period.
     */
    public boolean expireOverdue(long now) {
        Sent oldest = pending.peek();
        if (oldest == null || now - oldest.at <= OVERDUE_MS) {
            if (!withholding) {
                overdueSince = -1;
            }
            return false;
        }
        if (overdueSince < 0) {
            overdueSince = now;
        }
        if (!withholding && now - overdueSince <= OVERDUE_GRACE_MS) {
            return false;
        }
        withholding = true;
        while (!pending.isEmpty() && now - pending.peek().at > OVERDUE_MS) {
            confirm(pending.poll(), now);
        }
        return true;
    }

    /** Returns true if this answered one of our pings. */
    public boolean onAnswer(int id, long now) {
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
        withholding = false;
        Sent head;
        do {
            head = pending.poll();
            confirm(head, now);
        } while (head.id != id);
        return true;
    }

    private void confirm(Sent ping, long now) {
        confirmed++;
        confirmedSentAt = ping.at;
        roundTrip = (int) Math.min(30_000, Math.max(0, now - ping.at));
        Runnable callback;
        synchronized (this) {
            callback = callbacks.remove(ping.id);
        }
        if (callback != null) {
            callback.run();
        }
    }
}
