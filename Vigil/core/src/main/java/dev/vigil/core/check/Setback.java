package dev.vigil.core.check;

import dev.vigil.core.world.Environment;

/** The last place the server itself accepted, and sending a player back there. */
final class Setback {
    private final PlayerData data;
    private boolean known;
    private double x, y, z;
    private int lastFlagTick = -1000;
    private int lastTick = -1000;

    Setback(PlayerData data) {
        this.data = data;
    }

    void forget() {
        known = false;
    }

    /** Only what the server saw itself: the client's own claims must not choose where a setback goes. */
    void remember() {
        Environment e = data.env;
        if (e.covers(data.x, data.y, data.z) && data.ground && data.lastGround && !e.noSolid && !e.unmodelled
                && !data.movementExempt() && data.tick - lastFlagTick > 20) {
            known = true;
            x = e.scanX;
            y = e.scanY;
            z = e.scanZ;
        }
    }

    void onFlag(Environment e) {
        lastFlagTick = data.tick;
        // Never upwards: falling into the void and cheating on purpose must not be a way out.
        if (data.settings().setbacks && known && (e == null || y <= e.scanY + 2) && data.tick - lastTick > 10) {
            lastTick = data.tick;
            data.engine.platform.setback(data.uuid, x, y, z);
        }
    }
}
