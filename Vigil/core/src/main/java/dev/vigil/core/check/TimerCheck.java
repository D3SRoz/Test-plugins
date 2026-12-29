package dev.vigil.core.check;

/** Counts how much game time the client claims to have played against real time and against its own pings. */
final class TimerCheck {
    private static final double ALLOWED_AHEAD_MS = 150;

    private final PlayerData data;
    private double clientTime = Double.NaN;
    private int pingsWithoutTick;
    private long lastAnswerAt;
    private double blink;

    TimerCheck(PlayerData data) {
        this.data = data;
    }

    void onTick(long now) {
        pingsWithoutTick = 0;
        blink = Math.max(0, blink - 0.002);
        if (Double.isNaN(clientTime)) {
            clientTime = now;
            return;
        }
        // Lag lets the clock fall behind, but only as far as the newest ping the client has answered, so
        // nobody can save up time by freezing. The tiny discount absorbs clocks that run slightly fast.
        clientTime = Math.max(clientTime + 49.95, data.transactions.confirmedSentAt - 100.0);
        if (clientTime > now + ALLOWED_AHEAD_MS) {
            clientTime = now + ALLOWED_AHEAD_MS - 100;
            if (!data.movementExempt()) {
                data.flag(CheckType.TIMER, 1, "more ticks than time passed");
            }
        }
    }

    /** A live client answers pings and ticks on the same thread; answers without ticks mean held packets. */
    void onPingAnswer(long now) {
        if (!data.tickAccurate() || data.movementExempt() || data.env.unmodelled) {
            pingsWithoutTick = 0;
            return;
        }
        // A frozen game or a lag spike answers everything in a burst; a held connection answers steadily.
        if (now - lastAnswerAt >= 20) {
            pingsWithoutTick++;
        }
        lastAnswerAt = now;
        if (pingsWithoutTick >= 15) {
            pingsWithoutTick = 0;
            blink++;
            if (blink > 1) {
                data.flag(CheckType.BLINK, 1, "answered 15 pings without a tick");
            }
        }
    }
}
