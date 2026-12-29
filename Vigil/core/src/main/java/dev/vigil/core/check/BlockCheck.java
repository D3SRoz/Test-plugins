package dev.vigil.core.check;

import dev.vigil.core.Text;
import dev.vigil.core.world.Box;
import dev.vigil.core.world.Environment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Placing and breaking: scaffold, air place, far place, nuker. */
final class BlockCheck {
    private static final class Placement {
        final Box box;
        final double x, y, z;
        final float yaw, pitch;

        Placement(Box box, PlayerData d) {
            this.box = box;
            x = d.x;
            y = d.y;
            z = d.z;
            yaw = d.yaw;
            pitch = d.pitch;
        }
    }

    private final PlayerData data;
    private final List<Placement> placements = new ArrayList<>();
    /** The first block used and the first one hit this tick. The crosshair only moves between ticks. */
    private int[] used, hit;
    private double rotationBuffer, faceBuffer, airBuffer, multiUseBuffer, multiHitBuffer;

    BlockCheck(PlayerData data) {
        this.data = data;
    }

    void discard() {
        placements.clear();
        used = hit = null;
    }

    void onDig(boolean start, int x, int y, int z, Environment env) {
        if (start) {
            int[] at = {x, y, z};
            if (hit != null && !Arrays.equals(hit, at) && data.tickAccurate()) {
                multiHitBuffer++;
                if (multiHitBuffer > 1) {
                    data.flag(CheckType.BREAK_MULTI, 1, "two blocks in one tick");
                }
            }
            hit = at;
        }
        double distance = distance(Box.block(x, y, z));
        if (distance > reach(env) + 0.4 && !env.unmodelled && !data.movementExempt()) {
            data.flag(CheckType.BREAK_REACH, 1, Text.round(distance) + " blocks");
        }
    }

    void onPlace(int face, int x, int y, int z, Environment env) {
        int[] at = {x, y, z};
        if (used != null && !Arrays.equals(used, at) && data.tickAccurate()) {
            multiUseBuffer++;
            if (multiUseBuffer > 1) {
                data.flag(CheckType.PLACE_MULTI, 1, "two blocks in one tick");
            }
        }
        used = at;
        if (env.unmodelled || data.movementExempt()) {
            return;
        }
        Box box = Box.block(x, y, z);
        double distance = distance(box);
        if (distance > reach(env) + 0.3) {
            data.flag(CheckType.PLACE_REACH, 1, Text.round(distance) + " blocks");
            return;
        }
        if (env.terrain.certainlyEmpty(x, y, z) && !data.placedNear(x, y, z)) {
            airBuffer++;
            if (airBuffer > 1) {
                data.flag(CheckType.PLACE_AIR, 1, "nothing at the clicked block");
            }
        } else {
            airBuffer = Math.max(0, airBuffer - 0.1);
        }
        if (!visible(face, x, y, z)) {
            faceBuffer++;
            if (faceBuffer > 2) {
                data.flag(CheckType.PLACE_FACE, 1, "clicked a hidden face");
            }
        } else {
            faceBuffer = Math.max(0, faceBuffer - 0.1);
        }
        if (placements.size() < 16) {
            placements.add(new Placement(box.grow(0.06), data));
        }
    }

    void onTick(Environment env) {
        for (Placement p : placements) {
            boolean looking = false;
            for (double eye : new double[]{1.62 * env.scale, 1.54 * env.scale, 1.27 * env.scale, 0.4 * env.scale}) {
                looking |= hits(p, eye, p.yaw, p.pitch) || hits(p, eye, data.yaw, data.pitch)
                        || hits(p, eye, data.yaw, p.pitch);
            }
            if (looking) {
                rotationBuffer = Math.max(0, rotationBuffer - 0.3);
            } else if (++rotationBuffer > 3) {
                data.flag(CheckType.PLACE_ROTATION, 1, "not looking at the block");
            }
        }
        discard();
        multiUseBuffer = Math.max(0, multiUseBuffer - 0.01);
        multiHitBuffer = Math.max(0, multiHitBuffer - 0.01);
    }

    private static boolean hits(Placement p, double eye, float yaw, float pitch) {
        return !Double.isInfinite(p.box.rayDistance(p.x, p.y + eye, p.z, yaw, pitch));
    }

    /** The eye must at least be past the far side of the block; stricter would misjudge slabs and stairs. */
    private boolean visible(int face, int x, int y, int z) {
        double slack = 0.05;
        switch (face) {
            case 0: return data.y + 0.4 < y + 1 + slack;
            case 1: return data.y + 1.62 * data.env.scale > y - slack;
            case 2: return data.z < z + 1 + slack;
            case 3: return data.z > z - slack;
            case 4: return data.x < x + 1 + slack;
            default: return data.x > x - slack;
        }
    }

    private double distance(Box box) {
        double scale = data.env.scale;
        return Math.min(box.distance(data.x, data.y + 1.62 * scale, data.z),
                box.distance(data.x, data.y + 1.27 * scale, data.z));
    }

    private static double reach(Environment env) {
        return env.creative ? Math.max(5, env.blockReach) : env.blockReach;
    }
}
