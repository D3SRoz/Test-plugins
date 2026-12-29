package dev.vigil.core.check;

import dev.vigil.core.Text;

/** Clicks no hand could make: with the camera turning behind the open menu, or all over a chest at once. */
final class InventoryCheck {
    private static final int MOVES = 10, RHYTHM = 12;
    /** Chest slots a very quick hand covers per tick, aiming included, is about one. */
    private static final double SLOTS_PER_TICK = 1.6;

    private final PlayerData data;
    private int clickTick = -1000, turnTick = -1000;
    private double lookBuffer, rhythmBuffer;

    /** The last item shift-clicked out of the current chest. */
    private int lastSlot = -1, lastTick = -1000;
    private double distance, ticks;
    private int moves;
    private final double[] gaps = new double[RHYTHM];
    private int gapCount;

    InventoryCheck(PlayerData data) {
        this.data = data;
    }

    void onOpen() {
        lastSlot = -1;
        distance = ticks = moves = gapCount = 0;
    }

    void onClick(int slot, boolean shift, boolean chest) {
        clickTick = data.tick;
        if (chest && shift && slot >= 0 && data.tickAccurate()) {
            take(slot);
        }
    }

    /**
     * An open menu holds the camera still. Turning both before and after a click means there was no menu, though
     * closing one and turning within the same tick is possible once in a while.
     */
    void onTurn() {
        if (clickTick == data.tick && turnTick == data.tick - 1 && data.tickAccurate()) {
            lookedAway("clicked while looking around");
        }
        turnTick = data.tick;
    }

    void onAttack() {
        if (clickTick == data.tick && data.tickAccurate()) {
            lookedAway("clicked while attacking");
        }
    }

    void endTick() {
        lookBuffer = Math.max(0, lookBuffer - 0.005);
    }

    private void lookedAway(String detail) {
        lookBuffer++;
        if (lookBuffer > 2) {
            data.flag(CheckType.INVENTORY_LOOK, 1, detail);
            lookBuffer = 1.5;
        }
    }

    private void take(int slot) {
        int gap = data.tick - lastTick;
        double far = Math.hypot(slot % 9 - lastSlot % 9, slot / 9 - lastSlot / 9);
        boolean first = lastSlot < 0;
        // Shift and a double click take everything of a kind in the same tick, and end here.
        if (!first && gap == 0) {
            lastSlot = slot;
            return;
        }
        lastSlot = slot;
        lastTick = data.tick;
        if (first || far == 0 || gap > 10) {
            distance = ticks = moves = gapCount = 0;
            return;
        }
        // Some honest mods take whatever the mouse is dragged across, one neighbour after the other.
        if (far >= 2.5) {
            distance += far;
            ticks += gap;
            if (++moves == MOVES) {
                if (distance / ticks > SLOTS_PER_TICK) {
                    data.flag(CheckType.INVENTORY_STEAL, 1, Text.round(distance / ticks) + " slots a tick");
                }
                distance = ticks = moves = 0;
            }
        }
        if (gap < 2) {
            gapCount = 0;
            return;
        }
        gaps[gapCount++] = gap;
        if (gapCount == RHYTHM) {
            gapCount = 0;
            if (Stats.deviation(gaps, RHYTHM) < 0.3) {
                rhythmBuffer++;
                if (rhythmBuffer > 1) {
                    data.flag(CheckType.INVENTORY_STEAL, 1, "a click every " + Math.round(gaps[0]) + " ticks");
                }
            } else {
                rhythmBuffer = Math.max(0, rhythmBuffer - 0.5);
            }
        }
    }
}
