package dev.vigil.core.world;

import java.util.List;

/**
 * The blocks around a player over the last moments, asked at the exact position the client reports. Whatever the
 * client may still have seen counts in its favour; cells nobody looked at are {@link #UNKNOWN}.
 */
public final class Terrain {
    public static final int UNKNOWN = 1 << 16;
    /** Still water reaches 8/9 of its block unless there is more above it. */
    private static final double WATER_TOP = 0.89;
    private static final double EDGE = 1e-5;

    /** Newest first. */
    private final List<Environment> recent;

    Terrain(List<Environment> recent) {
        this.recent = recent;
    }

    /** Everything one cell was lately. */
    private int cell(int x, int y, int z) {
        int seen = 0;
        for (Environment e : recent) {
            seen |= e.traitsAt(x, y, z);
        }
        // Moving away from a cell does not make it unknown; never having looked does.
        return seen == 0 ? UNKNOWN : seen;
    }

    /** Whether every recent look at this cell found nothing a crosshair could rest on. */
    public boolean certainlyEmpty(int x, int y, int z) {
        return (cell(x, y, z) & ~(BlockTraits.AIR | BlockTraits.LIQUID | BlockTraits.FLOWING)) == 0;
    }

    private int layer(double x, int y, double z, double half) {
        int seen = 0;
        for (int bx = floor(x - half); bx <= floor(x + half); bx++) {
            for (int bz = floor(z - half); bz <= floor(z + half); bz++) {
                seen |= cell(bx, y, bz);
            }
        }
        return seen;
    }

    /** All traits a body standing here touches. */
    public int touched(double x, double y, double z, double half, double height) {
        int seen = 0;
        for (int by = floor(y); by <= floor(y + height); by++) {
            seen |= layer(x, by, z, half);
        }
        return seen;
    }

    /** Whether a body standing here may be in a liquid; false only when that is certain. */
    public boolean maybeLiquid(double x, double y, double z, double half, double height) {
        int feet = floor(y);
        int here = layer(x, feet, z, half);
        int above = layer(x, feet + 1, z, half);
        if ((here & UNKNOWN) != 0 || (above & (UNKNOWN | BlockTraits.LIQUID)) != 0
                || (here & BlockTraits.LIQUID) != 0 && y - feet < WATER_TOP + 0.01) {
            return true;
        }
        for (int by = feet + 2; by <= floor(y + height); by++) {
            if ((layer(x, by, z, half) & BlockTraits.LIQUID) != 0) {
                return true;
            }
        }
        return false;
    }

    /** Whether a body here is in still water in every recent look at the place, the newest included. */
    public boolean certainlyWater(double x, double y, double z, double half) {
        int by = floor(y);
        boolean first = true;
        for (Environment e : recent) {
            boolean known = true, water = false;
            for (int bx = floor(x - half + 0.01); bx <= floor(x + half - 0.01); bx++) {
                for (int bz = floor(z - half + 0.01); bz <= floor(z + half - 0.01); bz++) {
                    int here = e.traitsAt(bx, by, bz);
                    known &= here != 0;
                    water |= (here & (BlockTraits.LIQUID | BlockTraits.FLOWING)) == BlockTraits.LIQUID
                            && (y - by < WATER_TOP - 0.05 || (e.traitsAt(bx, by + 1, bz) & BlockTraits.LIQUID) != 0);
                }
            }
            if (known ? !water : first) {
                return false;
            }
            first = false;
        }
        return !first;
    }

    /** Traits of what could hold a player up with their feet at this height; OTHER, UNKNOWN or neither matters. */
    public int support(double x, double y, double z, double half, double slack) {
        int below = floor(y - 0.001);
        int seen = layer(x, below, z, half - EDGE + slack);
        // Fences and walls are taller than their block.
        if (Math.abs(y - floor(y) - 0.5) < 0.01) {
            seen |= layer(x, below - 1, z, half - EDGE + slack);
        }
        return seen;
    }

    public boolean knowsFloor(double x, double y, double z, double half) {
        return ((layer(x, floor(y - 0.5), z, half) | layer(x, floor(y - 1), z, half)) & UNKNOWN) == 0;
    }

    /** Lowest and highest slipperiness the floor below this position may have had. */
    public double[] slipperiness(double x, double y, double z, double half) {
        double low = 1, high = 0;
        for (double depth : new double[]{0.5, 1}) {
            int by = floor(y - depth);
            for (int bx = floor(x - half); bx <= floor(x + half); bx++) {
                for (int bz = floor(z - half); bz <= floor(z + half); bz++) {
                    int seen = cell(bx, by, bz);
                    if ((seen & BlockTraits.BLUE_ICE) != 0) {
                        high = Math.max(high, 0.989);
                        low = Math.min(low, 0.989);
                    }
                    if ((seen & BlockTraits.ICE) != 0) {
                        high = Math.max(high, 0.98);
                        low = Math.min(low, 0.98);
                    }
                    if ((seen & (BlockTraits.BLUE_ICE | BlockTraits.ICE)) == 0 || (seen & BlockTraits.AIR) != 0) {
                        high = Math.max(high, 0.6);
                        low = Math.min(low, 0.6);
                    }
                }
            }
        }
        return new double[]{low, high};
    }

    public static int floor(double v) {
        return (int) Math.floor(v);
    }
}
