package dev.vigil.core.check;

import dev.vigil.core.Protocol;
import dev.vigil.core.Text;
import dev.vigil.core.latency.EntityTracker;
import dev.vigil.core.world.Box;
import dev.vigil.core.world.Environment;

import java.util.ArrayList;
import java.util.List;

/** Reach, hitboxes and killaura. Hits wait for the end of the tick, when the final rotation is known. */
final class CombatCheck {
    private static final class Hit {
        final int target;
        /** Null when the target is not a player we track. */
        Box box;
        double x, y, z;
        float yaw, pitch;

        Hit(int target) {
            this.target = target;
        }
    }

    /** Longer than the 20 ticks an idle client may leave between movement packets. */
    private static final int MAX_PINGS_WAITING = 25;

    private final PlayerData data;
    private final List<Hit> hits = new ArrayList<>();
    private int swings;
    private int uses;
    private int releases;
    private int pingsWaiting;
    private double reachBuffer, hitboxBuffer, swingBuffer, blockBuffer, usingBuffer;
    /** When they hit someone while the server saw them use an item, or -1. */
    private int hitWhileUsing = -1;

    CombatCheck(PlayerData data) {
        this.data = data;
    }

    void discard() {
        hits.clear();
        swings = uses = releases = pingsWaiting = 0;
    }

    void onSwing() {
        swings++;
    }

    void onItemUse() {
        uses++;
        hitWhileUsing = -1;
    }

    void onItemRelease() {
        releases++;
        hitWhileUsing = -1;
    }

    void onSlotChange() {
        hitWhileUsing = -1;
    }

    void onAttack(int id, Environment env) {
        if (id == env.entityId) {
            data.flag(CheckType.BAD_PACKETS, 1, "attacked itself");
            return;
        }
        // In 1.8 the attack key is handled before the use key, and both are swallowed on the release tick.
        if (data.protocol <= Protocol.V1_8 && uses + releases > 0) {
            blockBuffer++;
            if (blockBuffer > 2) {
                data.flag(CheckType.AUTOBLOCK, 1, uses > 0 ? "hit after block" : "hit after unblock");
            }
        } else {
            blockBuffer = Math.max(0, blockBuffer - 0.1);
        }
        if (env.usingItem && !env.spear && hitWhileUsing < 0) {
            hitWhileUsing = data.tick;
        }
        if (data.containersOpen > 0) {
            data.flag(CheckType.KILLAURA_INVENTORY, 1, "container open");
        }
        Hit hit = new Hit(id);
        EntityTracker.Tracked target = data.entities.get(id);
        if (target != null && target.player) {
            hit.box = EntityTracker.possibleBox(target, data.engine.scaleOf(id));
        }
        hit.x = data.x;
        hit.y = data.y;
        hit.z = data.z;
        hit.yaw = data.yaw;
        hit.pitch = data.pitch;
        if (hits.size() < 64) {
            hits.add(hit);
        }
    }

    /** Hits normally wait for the tick to end. A client that reports no more ticks must not escape judgement. */
    void onPingAnswer(Environment env) {
        if (!hits.isEmpty() && ++pingsWaiting >= MAX_PINGS_WAITING) {
            judge(env, false);
        }
    }

    void onTick(Environment env) {
        judge(env, data.tickAccurate());
        using(env);
    }

    /**
     * The game ignores the attack key while an item is in use. The client may finish eating a moment before the
     * server does, so a hit only counts if the item is still in use a while later.
     */
    private void using(Environment env) {
        if (!env.usingItem || env.spear) {
            hitWhileUsing = -1;
        } else if (hitWhileUsing >= 0 && data.tick - hitWhileUsing > 5 + env.ping / 50) {
            hitWhileUsing = -1;
            usingBuffer++;
            if (usingBuffer > 1) {
                data.flag(CheckType.KILLAURA_USING, 1, "item still in use");
            }
        }
        usingBuffer = Math.max(0, usingBuffer - 0.002);
    }

    private void judge(Environment env, boolean oneTick) {
        if (!hits.isEmpty()) {
            if (swings == 0 && !env.spear) {
                swingBuffer++;
                if (swingBuffer > 1) {
                    data.flag(CheckType.KILLAURA_NOSWING, 1, hits.size() + " silent hit(s)");
                }
            } else {
                swingBuffer = Math.max(0, swingBuffer - 0.05);
            }
            if (oneTick) {
                int first = hits.get(0).target;
                for (Hit hit : hits) {
                    if (hit.target != first) {
                        data.flag(CheckType.KILLAURA_MULTI, 1, "two targets in one tick");
                        break;
                    }
                }
            }
            for (Hit hit : hits) {
                if (hit.box != null && !env.unmodelled) {
                    geometry(hit, env);
                }
            }
        }
        discard();
    }

    private void geometry(Hit hit, Environment env) {
        double limit = Math.max(data.settings().maxReach, env.entityReach);
        if (env.creative) {
            limit = Math.max(limit, data.protocol <= Protocol.V1_8 ? 6 : 5);
        }
        if (env.spear) {
            limit = Math.max(limit, 5.0);
        }
        double margin = data.protocol <= Protocol.V1_8 ? 0.1 : 0;
        margin += data.protocol < Protocol.V1_18_2 ? 0.03 : 0.001;
        Box box = hit.box.grow(margin);

        double closest = Double.POSITIVE_INFINITY;
        double alongLook = Double.POSITIVE_INFINITY;
        for (double eye : eyeHeights(env)) {
            double ey = hit.y + eye;
            closest = Math.min(closest, box.distance(hit.x, ey, hit.z));
            // The packet that carries this tick's rotation comes after the hit, so either may be the real one.
            alongLook = Math.min(alongLook, box.rayDistance(hit.x, ey, hit.z, hit.yaw, hit.pitch));
            alongLook = Math.min(alongLook, box.rayDistance(hit.x, ey, hit.z, data.yaw, data.pitch));
            alongLook = Math.min(alongLook, box.rayDistance(hit.x, ey, hit.z, data.yaw, hit.pitch));
        }
        double distance = Double.isInfinite(alongLook) ? closest : alongLook;
        if (distance > limit + data.settings().reachTolerance) {
            reachBuffer++;
            // A long way over is proof by itself; a hair over needs to happen twice.
            if (reachBuffer > 1 || distance > limit + 0.3) {
                data.flag(CheckType.REACH, 1, Text.round(distance) + " blocks");
            }
            return;
        }
        reachBuffer = Math.max(0, reachBuffer - 0.05);
        if (Double.isInfinite(alongLook) && !env.spear) {
            hitboxBuffer++;
            if (hitboxBuffer > 3) {
                data.flag(CheckType.HITBOX, 1, "crosshair missed the target");
            }
        } else {
            hitboxBuffer = Math.max(0, hitboxBuffer - 0.15);
        }
    }

    private double[] eyeHeights(Environment env) {
        double sneak = data.protocol >= Protocol.V1_14 ? 1.27 : 1.54;
        return data.protocol >= Protocol.V1_13
                ? new double[]{1.62 * env.scale, sneak * env.scale, 0.4 * env.scale}
                : new double[]{1.62, sneak};
    }
}
