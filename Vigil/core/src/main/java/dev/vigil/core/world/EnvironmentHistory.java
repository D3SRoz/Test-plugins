package dev.vigil.core.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** The last few snapshots of one player, merged so latency always counts in their favour. */
public final class EnvironmentHistory {
    private final ArrayDeque<Environment> history = new ArrayDeque<>();

    /** Adds a snapshot, whose ping must be set, and returns the merged one the checks should use. */
    public synchronized Environment add(Environment now) {
        history.addLast(now);
        int stateTicks = Math.min(60, 10 + now.ping / 50);
        while (history.size() > stateTicks) {
            history.pollFirst();
        }
        Environment merged = now.copy();
        int age = history.size();
        // The client may still see what was there one round trip ago.
        int worldTicks = 5 + now.ping / 50;
        List<Environment> recent = new ArrayList<>();
        for (Environment old : history) {
            age--;
            merged.mergeState(old);
            if (age < worldTicks) {
                merged.mergeWorld(old);
                recent.add(0, old);
            }
        }
        merged.terrain = new Terrain(recent);
        return merged;
    }
}
