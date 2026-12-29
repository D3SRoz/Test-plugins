package dev.vigil.core.check;

import dev.vigil.core.world.Terrain;

import java.util.ArrayDeque;

/** Recent placements. The client stands on a block from the moment it places it, even if the server then refuses. */
final class PlacedBlocks {
    /** Offset of the new block from the clicked one, by face. */
    private static final int[][] STEP = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private final PlayerData data;
    /** Block and tick. */
    private final ArrayDeque<int[]> placed = new ArrayDeque<>();

    PlacedBlocks(PlayerData data) {
        this.data = data;
    }

    void remember(int face, int bx, int by, int bz) {
        int[] step = STEP[face];
        placed.addLast(new int[]{bx + step[0], by + step[1], bz + step[2], data.tick});
        if (placed.size() > 16) {
            placed.pollFirst();
        }
    }

    /** Whether they placed a block here or right next to it lately; doors and beds fill two. */
    boolean near(int bx, int by, int bz) {
        for (int[] at : placed) {
            if (data.tick - at[3] <= keep()
                    && Math.abs(at[0] - bx) + Math.abs(at[1] - by) + Math.abs(at[2] - bz) <= 1) {
                return true;
            }
        }
        return false;
    }

    /** Ticks until the client has certainly heard what the server made of a placement. */
    private int keep() {
        return 10 + data.env.ping / 50;
    }

    /** Whether the player may be standing on a block they just placed. */
    boolean under(double half) {
        int below = Terrain.floor(data.y - 0.001);
        for (int[] at : placed) {
            if (data.tick - at[3] <= keep() && at[1] == below
                    && at[0] + 1 > Math.min(data.x, data.x - data.dx) - half
                    && at[0] < Math.max(data.x, data.x - data.dx) + half
                    && at[2] + 1 > Math.min(data.z, data.z - data.dz) - half
                    && at[2] < Math.max(data.z, data.z - data.dz) + half) {
                return true;
            }
        }
        return false;
    }
}
