package dev.vigil.core.check;

import dev.vigil.core.world.BlockTraits;

/** Blocks for {@link SimulatedClient} to move through: patches of whatever honest players walk, swim and climb on. */
abstract class TestWorld {
    static final int WATER = BlockTraits.LIQUID, SOLID = BlockTraits.OTHER, AIR = BlockTraits.AIR;

    abstract int traits(int x, int y, int z);

    /** Height of the block's collision box, 0 for none. */
    double top(int x, int y, int z) {
        int traits = traits(x, y, z);
        return (traits & BlockTraits.OTHER) != 0 && (traits & BlockTraits.CLIMB) == 0 ? 1 : 0;
    }

    /** Ocean up to and including y=63, floor at 50. */
    static TestWorld ocean() {
        return new TestWorld() {
            @Override
            int traits(int x, int y, int z) {
                return y < 50 ? SOLID : y < 64 ? WATER : AIR;
            }
        };
    }

    static TestWorld floor(int traits) {
        return new TestWorld() {
            @Override
            int traits(int x, int y, int z) {
                return y == 63 ? traits | SOLID : y < 63 ? SOLID : AIR;
            }
        };
    }

    /** Flat ground with a ladder up a wall at z >= 40. */
    static TestWorld wall(boolean ladder) {
        return new TestWorld() {
            @Override
            int traits(int x, int y, int z) {
                return y < 64 || z >= 40 && y < 200 ? SOLID : ladder && z == 39 && y < 200 ? BlockTraits.CLIMB | SOLID : AIR;
            }
        };
    }

    /** Random four by four patches: flat, pool, ice, step, slab, low ceiling, pillar, shallow water. */
    static TestWorld patches(long seed) {
        return new TestWorld() {
            private int kind(int x, int z) {
                int px = Math.floorDiv(x, 4), pz = Math.floorDiv(z, 4);
                if (px == 0 && pz == 0) {
                    return 0;
                }
                long h = (px * 341873128712L + pz * 132897987541L) ^ seed * 0x9E3779B97F4A7C15L;
                h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
                return (int) ((h ^ h >>> 27) >>> 33) % 10;
            }

            @Override
            int traits(int x, int y, int z) {
                int kind = kind(x, z);
                boolean pool = kind == 1 || kind == 2;
                if (y < 63) {
                    return pool && y >= 60 ? WATER : SOLID;
                }
                if (y == 63) {
                    return pool || kind == 7 ? WATER : kind == 3 ? BlockTraits.ICE | SOLID : SOLID;
                }
                if (y == 64) {
                    return kind == 4 || kind == 5 || kind == 6 && Math.floorMod(x, 4) == 1 ? SOLID : AIR;
                }
                return kind == 8 && y == 66 || kind == 6 && Math.floorMod(x, 4) == 1 && y < 67 ? SOLID : AIR;
            }

            @Override
            double top(int x, int y, int z) {
                return y == 64 && kind(x, z) == 5 ? 0.5 : super.top(x, y, z);
            }
        };
    }
}
