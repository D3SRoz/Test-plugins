package dev.vigil.core;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * A small vanilla-physics client, a server and the lagging network between them. Tests switch cheats on
 * through the public fields.
 */
final class SimulatedClient implements Platform {
    static final int GROUND = 64;
    static final int TARGET = 77;
    static final int SELF = 5;

    final Engine engine = new Engine(this, new Settings());
    final PlayerData data;
    final Random random;
    final int protocol;
    int latency = 60;
    int jitter = 25;
    /** Every so often the network stalls for this long. */
    int spike = 0;

    long now = 1_000_000;
    private final ArrayDeque<Object[]> toClient = new ArrayDeque<>();
    private final ArrayDeque<Object[]> toServer = new ArrayDeque<>();
    private long lastToClient, lastToServer;

    // Client state.
    double x = 0.5, y = GROUND, z = 0.5, mx, my, mz;
    float yaw = 0, pitch = 10;
    boolean ground = true, wasUsing;
    double sentX, sentY = -1, sentZ;
    float sentYaw, sentPitch;
    int idle;
    boolean moved;
    // Controls.
    double forward = 1, strafe = 0;
    boolean jump, using, block;
    // Cheats.
    double kbHorizontal = 1, kbVertical = 1, speedBoost = 1, hoverDy = Double.NaN;
    boolean spoofGround, noSlow, silentSwing, freezePackets;
    /** Leaves out the end-of-tick packet, or the server is too old to pass it on. */
    boolean noTickEnd;
    /** Drops every ping answer from this id on. 0 answers everything, 1 nothing. */
    int muteFrom;
    private boolean muted;
    /** Movement comes from {@link #packet} instead of the simulated physics. */
    boolean manual;
    /** Nothing gets through in either direction before this time. */
    long outageUntil;
    double[] lastSetback;
    // Target as the client sees it, interpolated over three ticks like vanilla.
    double tx = 0.5, ty = GROUND, tz = 3, goalX = tx, goalZ = tz;
    int lerp;
    // Target on the server.
    double sx = tx, sz = tz;
    boolean floor = true;

    SimulatedClient(int protocol, long seed) {
        this(protocol, seed, false);
    }

    SimulatedClient(int protocol, long seed, boolean noTickEnd) {
        this.noTickEnd = noTickEnd;
        this.protocol = protocol;
        random = new Random(seed);
        engine.settings().setbacks = false;
        engine.settings().cancelHits = false;
        engine.settings().decayPerMinute = 0;
        data = engine.player(new UUID(1, seed), "Tester", protocol);
        if (protocol >= 777) {
            data.expectPositionInConfirm();
        }
        data.entities.spawn(TARGET, "PLAYER", tx, ty, tz);
        serverTick();
        for (int i = 0; i < 80; i++) {
            tick();
        }
    }

    // ---- Network -----------------------------------------------------------------------------------------

    private long delay() {
        int d = latency / 2 + random.nextInt(jitter + 1);
        return spike > 0 && random.nextInt(200) == 0 ? d + spike : d;
    }

    private void send(Runnable r) {
        lastToClient = Math.max(Math.max(lastToClient, outageUntil), now + delay());
        toClient.add(new Object[]{lastToClient, r});
    }

    private void reply(java.util.function.LongConsumer r) {
        lastToServer = Math.max(Math.max(lastToServer, outageUntil), now + delay());
        toServer.add(new Object[]{lastToServer, r});
    }

    void ping(int id) {
        data.onPingSent(id, now);
        send(() -> {
            muted |= muteFrom == 1 || muteFrom == id;
            if (!muted) {
                reply(t -> data.onPingAnswer(id, t));
            }
        });
    }

    void knockback(double vx, double vy, double vz) {
        int[] ids = data.beginVelocity(vx, vy, vz, false);
        ping(ids[0]);
        send(() -> {
            mx = mx + (vx - mx) * kbHorizontal;
            mz = mz + (vz - mz) * kbHorizontal;
            my = my + (vy - my) * kbVertical;
        });
        ping(ids[1]);
    }

    /** The client is told to stay where it is, stops, and repeats its position at once. */
    void confirmTeleport() {
        send(() -> {
            mx = my = mz = 0;
            double px = x, py = y, pz = z;
            float pyaw = yaw, ppitch = pitch;
            sentX = px;
            sentY = py;
            sentZ = pz;
            if (protocol >= 777) {
                reply(t -> data.onTeleportConfirm(px, py, pz, pyaw, ppitch));
            } else {
                reply(t -> data.onMove(true, true, false, px, py, pz, pyaw, ppitch, t));
            }
        });
    }

    /** As {@link #confirmTeleport}, but to another place. */
    void teleportBy(double dx, double dyaw) {
        send(() -> {
            x += dx;
            yaw += (float) dyaw;
        });
        confirmTeleport();
    }

    void moveTarget(double nx, double nz) {
        data.entityMoved(TARGET, nx - sx, 0, nz - sz);
        sx = nx;
        sz = nz;
        send(() -> {
            goalX = nx;
            goalZ = nz;
            lerp = 3;
        });
    }

    // ---- Time --------------------------------------------------------------------------------------------

    void serverTick() {
        Environment e = new Environment();
        e.scan((bx, by, bz) -> floor && by < GROUND ? BlockTraits.OTHER : BlockTraits.AIR, data.x, data.y, data.z);
        e.entityId = SELF;
        e.ping = latency;
        e.usingItem = using;
        engine.update(data.uuid, e);
        ping(data.transactions.allocate(null));
    }

    /** 50 ms of server, network and client. Actions queued by the caller before this belong to this tick. */
    void tick() {
        if (!manual) {
            clientMove();
        }
        serverTick();
        for (int i = 0; i < 50; i++) {
            now++;
            while (!toServer.isEmpty() && (long) toServer.peek()[0] <= now) {
                ((java.util.function.LongConsumer) toServer.poll()[1]).accept(now);
            }
        }
        while (!toClient.isEmpty() && (long) toClient.peek()[0] <= now) {
            ((Runnable) toClient.poll()[1]).run();
        }
        if (lerp > 0) {
            tx += (goalX - tx) / lerp;
            tz += (goalZ - tz) / lerp;
            lerp--;
        }
    }

    void attack() {
        boolean old = protocol <= 47;
        if (old && !silentSwing) {
            reply(t -> data.onSwing(t));
        }
        reply(t -> data.onAttack(TARGET, t));
        if (!old && !silentSwing) {
            reply(t -> data.onSwing(t));
        }
    }

    void swing() {
        reply(t -> data.onSwing(t));
    }

    /** Turns like a mouse: whole counts at a fixed sensitivity. */
    void mouse(double dYaw, double dPitch) {
        double step = 0.15 * 0.72;
        yaw = (float) (yaw + (float) (Math.rint(dYaw / step) * step));
        pitch = (float) Math.max(-90, Math.min(90, pitch + (float) (Math.rint(dPitch / step) * step)));
    }

    double yawToTarget() {
        return Math.toDegrees(Math.atan2(-(tx - x), tz - z));
    }

    double offsetTo(double wanted) {
        double d = (wanted - yaw) % 360;
        return d > 180 ? d - 360 : d < -180 ? d + 360 : d;
    }

    private void clientMove() {
        boolean slowed = using && !noSlow;
        double f = forward, s = strafe;
        double length = Math.hypot(f, s);
        if (length > 1) {
            f /= length;
            s /= length;
        }
        boolean sprint = forward > 0 && !slowed;
        double input = 0.98 * (slowed ? 0.2 : 1);
        boolean startGround = ground;
        double yawRad = Math.toRadians(yaw);
        if (jump && ground) {
            my = 0.42;
            if (sprint) {
                mx -= Math.sin(yawRad) * 0.2;
                mz += Math.cos(yawRad) * 0.2;
            }
        }
        double accel = (startGround ? 0.1 : 0.02) * (sprint ? 1.3 : 1) * input;
        mx += (s * Math.cos(yawRad) - f * Math.sin(yawRad)) * accel;
        mz += (f * Math.cos(yawRad) + s * Math.sin(yawRad)) * accel;
        double friction = startGround ? 0.6 * 0.91 : 0.91;
        x += mx * speedBoost;
        z += mz * speedBoost;
        double wantedY = Double.isNaN(hoverDy) ? my : hoverDy;
        double ny = y + wantedY;
        ground = floor && ny <= GROUND;
        if (ground) {
            ny = GROUND;
        }
        if (floor && y >= GROUND && ny <= GROUND && wantedY < 0 || ground) {
            my = 0;
        }
        y = ny;
        my = (my - 0.08) * 0.98;
        mx *= friction;
        mz *= friction;
        if (!freezePackets) {
            sendMove();
        }
    }

    private void sendMove() {
        double threshold = protocol < 758 ? 0.0009 : 4e-8;
        double ddx = x - sentX, ddy = y - sentY, ddz = z - sentZ;
        boolean pos = ddx * ddx + ddy * ddy + ddz * ddz > threshold || ++idle >= 20;
        boolean rot = yaw != sentYaw || pitch != sentPitch;
        boolean g = ground || spoofGround;
        double px = x, py = y, pz = z;
        float pyaw = yaw, ppitch = pitch;
        if (pos) {
            idle = 0;
            sentX = x;
            sentY = y;
            sentZ = z;
        }
        sentYaw = yaw;
        sentPitch = pitch;
        if (pos || rot || protocol <= 47) {
            reply(t -> data.onMove(pos, rot, g, px, py, pz, pyaw, ppitch, t));
        }
        endTick();
    }

    void endTick() {
        if (protocol >= 768 && !noTickEnd) {
            reply(data::onTickEnd);
        }
    }

    /** One movement packet of the caller's choosing, relative to the last. Pair with {@link #manual}. */
    void packet(double dx, double dy, double dz, boolean onGround) {
        double px = x += dx, py = y += dy, pz = z += dz;
        reply(t -> data.onMove(true, false, onGround, px, py, pz, 0, 0, t));
    }

    /** Sends a movement packet that is not part of the normal tick. */
    void extraMove(double dy, boolean onGround) {
        double px = x, py = y + dy, pz = z;
        reply(t -> data.onMove(true, false, onGround, px, py, pz, 0, 0, t));
        sentY = py;
    }

    void later(java.util.function.LongConsumer packet) {
        reply(packet);
    }

    Map<CheckType, Double> violations() {
        Map<CheckType, Double> out = new EnumMap<>(CheckType.class);
        for (CheckType type : CheckType.values()) {
            if (data.level(type) > 0) {
                out.put(type, data.level(type));
            }
        }
        return out;
    }

    String lastLog = "";

    @Override
    public void alert(String message) {
    }

    @Override
    public void runCommand(String command) {
        lastLog = "COMMAND " + command;
    }

    @Override
    public void setback(UUID player, double sx, double sy, double sz) {
        lastSetback = new double[]{sx, sy, sz};
    }

    @Override
    public void log(String message) {
        lastLog = message;
    }
}
