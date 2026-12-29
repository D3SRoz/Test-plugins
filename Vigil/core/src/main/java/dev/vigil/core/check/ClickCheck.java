package dev.vigil.core.check;

import dev.vigil.core.Text;
import dev.vigil.core.world.Environment;

import java.util.ArrayDeque;

/** Click speed and rhythm. Swings from mining are ignored, since holding the button swings every tick. */
final class ClickCheck {
    private static final int STEADY = 50;
    private static final int LONG = 500;

    private final PlayerData data;
    private final ArrayDeque<Long> lastSecond = new ArrayDeque<>();
    private final double[] intervals = new double[STEADY];
    private int count;
    private int streak;
    private int lastSwingTick = -1000;
    private long lastSwingAt;
    private boolean digging;
    private int lastDigTick = -1000;
    private int clock;
    private double cpsBuffer;

    ClickCheck(PlayerData data) {
        this.data = data;
    }

    void onTick() {
        clock++;
    }

    void onDig(boolean start, boolean finish) {
        digging = start && !finish;
        lastDigTick = clock;
    }

    /** Placing a block swings the arm too, and that is not an attack click. */
    void onPlace() {
        lastDigTick = clock;
    }

    void onSwing(long now) {
        Environment env = data.env;
        if (digging || clock - lastDigTick < 10 || env.adventure || env.creative) {
            count = streak = 0;
            lastSecond.clear();
            lastSwingTick = clock;
            lastSwingAt = now;
            return;
        }
        // Client ticks ignore network jitter. Clients that skip idle ticks fall back to real time.
        double interval = data.tickAccurate() ? clock - lastSwingTick : (now - lastSwingAt) / 50.0;
        lastSwingTick = clock;
        lastSwingAt = now;

        long moment = data.tickAccurate() ? clock * 50L : now;
        lastSecond.add(moment);
        while (moment - lastSecond.peek() >= 1000) {
            lastSecond.poll();
        }
        if (lastSecond.size() > data.settings().maxCps) {
            cpsBuffer++;
            if (cpsBuffer > 10) {
                data.flag(CheckType.CLICKER_CPS, 1, lastSecond.size() + " cps");
                cpsBuffer = 0;
            }
        } else {
            cpsBuffer = Math.max(0, cpsBuffer - 0.25);
        }

        if (interval > 10) {
            count = streak = 0;
            return;
        }
        streak = interval > 5 ? 0 : streak + 1;
        if (streak == LONG && data.tick - data.lastAttackTick < 200) {
            data.flag(CheckType.CLICKER_TIRELESS, 1, LONG + " clicks without a pause");
            streak = 0;
        }
        intervals[count++] = interval;
        if (count == STEADY) {
            count = 0;
            double mean = Stats.mean(intervals, STEADY);
            double deviation = Stats.deviation(intervals, STEADY);
            // One click every tick or two; a hand at this speed always spills into neighbouring ticks.
            if (mean < 3.2 && deviation < 0.25 && data.tick - data.lastAttackTick < 200) {
                data.flag(CheckType.CLICKER_STEADY, 1,
                        Math.round(20 / Math.max(mean, 0.5)) + " cps, deviation " + Text.round(deviation));
            }
        }
    }
}
