package dev.vigil.core.check;

import dev.vigil.core.Engine;
import dev.vigil.core.Platform;
import dev.vigil.core.Protocol;
import dev.vigil.core.Settings;
import dev.vigil.core.log.FlagLog;
import dev.vigil.core.world.BlockTraits;
import dev.vigil.core.world.Environment;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * A small vanilla-physics client, a server and the lagging network between them. Tests switch cheats on
 * through the public fields.
 */
public final class SimulatedClient implements Platform {
    static final int GROUND = 64;
    static final int TARGET = 77;
    static final int SELF = 5;

    final Engine engine = new Engine(this, new Settings(), FlagLog.inMemory());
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
    boolean sentGround = true;
    int idle;
    boolean moved;
    // Controls.
    double forward = 1, strafe = 0;
    boolean jump, using, block;
    // Cheats.
    double kbHorizontal = 1, kbVertical = 1, speedBoost = 1, hoverDy = Double.NaN;
    /** Sprints whichever way it walks. */
    boolean omniSprint;
    /** Turns all its motion to where it looks, in the air too. */
    boolean airStrafe;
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
    /** Null for an endless flat floor. */
    TestWorld world;
    double waterEfficiency, sprintSpeed = 0.13, jumpPower = 0.42;
    boolean dolphin, slowFalling;
    /** What the server thinks the speed is. The client hears of changes later. */
    double serverSpeed = Double.NaN;
    boolean gliding, rocket;
    int vehicleKind;
    /** Where the server has the vehicle. */
    double vehicleX, vehicleY, vehicleZ;
    private boolean hitWall;

    public SimulatedClient(int protocol, long seed) {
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
        if (protocol >= Protocol.V26_3) {
            data.expectPositionInConfirm();
        }
        data.entities.spawn(TARGET, "PLAYER", tx, ty, tz);
        serverTick();
        for (int i = 0; i < 80; i++) {
            tick();
        }
    }

    /** For tests outside this package, where flagging is off limits. */
    public static void flag(PlayerData data, CheckType type, String detail) {
        data.flag(type, 1, detail);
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
            if (protocol >= Protocol.V26_3) {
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
        e.scan((bx, by, bz) -> world != null ? world.traits(bx, by, bz)
                : floor && by < GROUND ? BlockTraits.OTHER : BlockTraits.AIR, data.x, data.y, data.z);
        e.entityId = SELF;
        e.ping = latency;
        e.usingItem = using;
        e.waterEfficiency = waterEfficiency;
        e.dolphin = dolphin;
        e.sprintSpeed = Double.isNaN(serverSpeed) ? sprintSpeed : serverSpeed;
        e.gliding = e.wings = gliding;
        e.rocket = rocket;
        e.unmodelledOther = vehicleKind != Environment.NO_VEHICLE;
        e.unmodelled = e.unmodelledOther || gliding;
        if (e.unmodelledOther) {
            e.vehicle = 9;
            e.vehicleKind = vehicleKind;
            e.scanVehicle((bx, by, bz) -> world.traits(bx, by, bz), vehicleX, vehicleY, vehicleZ);
        }
        e.jumpPower = jumpPower;
        e.slowFalling = slowFalling;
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

    /** Sprinting into a hit costs vanilla players two fifths of their speed. */
    void sprintAttack() {
        attack();
        mx *= 0.6;
        mz *= 0.6;
    }

    void attack() {
        boolean old = protocol <= Protocol.V1_8;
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

    /** Vanilla movement with collisions, water, ice and ladders. */
    private void worldMove() {
        boolean old = protocol < Protocol.V1_13;
        double f = forward, s = strafe, length = Math.hypot(f, s);
        if (length > 1) {
            f /= length;
            s /= length;
        }
        boolean sprint = forward > 0;
        // Vanilla keeps sprinting while an item is in use; only the keys count for less.
        double input = 0.98 * (using ? 0.2 : 1);
        double yawRad = Math.toRadians(yaw);
        if (Math.abs(my) < (old ? 0.005 : 0.003)) {
            my = 0;
        }
        double deep = liquidAbove();
        boolean water = deep > (old ? 0.4 : 0);
        boolean start = ground;
        if (jump) {
            if (water && (!start || deep > 0.4)) {
                my += 0.04;
            } else if (start) {
                my = jumpPower;
                if (sprint) {
                    mx -= Math.sin(yawRad) * 0.2;
                    mz += Math.cos(yawRad) * 0.2;
                }
            }
        }
        double slip = 0.6;
        if (start) {
            int under = world.traits((int) Math.floor(x), (int) Math.floor(y - (old ? 1 : 0.5000001)), (int) Math.floor(z));
            slip = (under & BlockTraits.ICE) != 0 ? 0.98 : 0.6;
        }
        double friction = (start ? slip : 1) * 0.91;
        double accel = start ? sprintSpeed / 1.3 * (sprint ? 1.3 : 1) * 0.216 / (slip * slip * slip) : sprint ? 0.026 : 0.02;
        if (water) {
            double g = waterEfficiency * (start ? 1 : 0.5);
            friction = !old && sprint ? 0.9 : 0.8;
            friction += (0.546 - friction) * g;
            accel = 0.02 + (sprintSpeed / 1.3 * (sprint ? 1.3 : 1) - 0.02) * g;
            if (dolphin) {
                friction = 0.96;
            }
            if (!old && sprint && liquidAt(y + 1.5)) {
                my += (-Math.sin(Math.toRadians(pitch)) - my) * 0.085;
            }
        }
        mx += (s * Math.cos(yawRad) - f * Math.sin(yawRad)) * accel * input;
        mz += (f * Math.cos(yawRad) + s * Math.sin(yawRad)) * accel * input;
        boolean climbing = (world.traits((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) & BlockTraits.CLIMB) != 0;
        if (climbing) {
            mx = Math.max(-0.15, Math.min(0.15, mx));
            mz = Math.max(-0.15, Math.min(0.15, mz));
            my = Math.max(my, -0.15);
        }
        collide(start);
        if (climbing && (hitWall || jump)) {
            my = 0.2;
        }
        double drag = water ? 0.8 : 0.98;
        double gravity = slowFalling && my <= 0 ? 0.01 : 0.08;
        if (water) {
            my = my * drag - (old ? 0.02 : sprint ? 0 : 0.005);
            if (hitWall && !solidIn(x + mx, y + my + 0.6, z + mz) && !liquidAt(y + my + 0.6)) {
                my = 0.3;
            }
        } else {
            my = (my - gravity) * drag;
        }
        mx *= friction;
        mz *= friction;
        sendMove();
    }

    /** How far the water reaches above the player's feet. */
    private double liquidAbove() {
        double most = 0;
        for (int by = (int) Math.floor(y); by <= Math.floor(y + 1.8); by++) {
            for (int bx = (int) Math.floor(x - 0.299); bx <= Math.floor(x + 0.299); bx++) {
                for (int bz = (int) Math.floor(z - 0.299); bz <= Math.floor(z + 0.299); bz++) {
                    if ((world.traits(bx, by, bz) & BlockTraits.LIQUID) != 0) {
                        boolean more = (world.traits(bx, by + 1, bz) & BlockTraits.LIQUID) != 0;
                        most = Math.max(most, by + (more ? 1 : 8 / 9.0) - y);
                    }
                }
            }
        }
        return most;
    }

    private boolean liquidAt(double at) {
        return (world.traits((int) Math.floor(x), (int) Math.floor(at), (int) Math.floor(z)) & BlockTraits.LIQUID) != 0;
    }

    private boolean solidIn(double px, double py, double pz) {
        double e = 1e-7;
        for (int by = (int) Math.floor(py + e); by <= Math.floor(py + 1.8 - e); by++) {
            for (int bx = (int) Math.floor(px - 0.3 + e); bx <= Math.floor(px + 0.3 - e); bx++) {
                for (int bz = (int) Math.floor(pz - 0.3 + e); bz <= Math.floor(pz + 0.3 - e); bz++) {
                    double top = world.top(bx, by, bz);
                    if (top > 0 && py + e < by + top) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Moves along y, then x, then z, stopping at blocks; steps up to 0.6 like vanilla. */
    private void collide(boolean wasGround) {
        double wantX = mx, wantY = my, wantZ = mz, fromX = x, fromY = y, fromZ = z;
        slide(wantX, wantY, wantZ);
        boolean hitY = Math.abs(y - fromY - wantY) > 1e-9;
        boolean landed = hitY && wantY < 0;
        hitWall = Math.abs(x - fromX - wantX) > 1e-9 || Math.abs(z - fromZ - wantZ) > 1e-9;
        if (hitWall && (wasGround || landed)) {
            double plainX = x, plainY = y, plainZ = z;
            x = fromX;
            y = landed ? plainY : fromY;
            z = fromZ;
            // Jumping into a step keeps the height of the jump.
            double base = y + Math.max(0, wantY);
            slide(0, 0.6, 0);
            slide(wantX, 0, wantZ);
            double raised = y;
            slide(0, Math.min(0, base - raised), 0);
            if (Math.hypot(x - fromX, z - fromZ) <= Math.hypot(plainX - fromX, plainZ - fromZ) + 1e-9) {
                x = plainX;
                y = plainY;
                z = plainZ;
            } else {
                landed |= wantY < 0;
            }
        }
        ground = landed;
        if (hitY) {
            my = 0;
        }
        if (Math.abs(x - fromX - wantX) > 1e-9) {
            mx = 0;
        }
        if (Math.abs(z - fromZ - wantZ) > 1e-9) {
            mz = 0;
        }
    }

    private void slide(double sx, double sy, double sz) {
        y += clip(0, sy, 0);
        x += clip(sx, 0, 0);
        z += clip(0, 0, sz);
    }

    /** The longest part of this one-axis move that ends clear of blocks. */
    private double clip(double sx, double sy, double sz) {
        double want = sx + sy + sz;
        if (want == 0 || !solidIn(x + sx, y + sy, z + sz)) {
            return want;
        }
        double free = 0, blocked = 1;
        for (int i = 0; i < 50; i++) {
            double middle = (free + blocked) / 2;
            if (solidIn(x + sx * middle, y + sy * middle, z + sz * middle)) {
                blocked = middle;
            } else {
                free = middle;
            }
        }
        double to = want * free;
        if (sy < 0) {
            // Vanilla lands exactly on the block.
            double landed = Math.rint((y + to) * 16) / 16;
            return Math.abs(landed - y - to) < 1e-6 ? landed - y : to;
        }
        // Rounding must not leave the player inside the block.
        return Math.signum(want) * Math.max(0, Math.abs(to) - 1e-7);
    }

    private void clientMove() {
        if (world != null) {
            worldMove();
            return;
        }
        boolean slowed = using && !noSlow;
        double f = forward, s = strafe;
        double length = Math.hypot(f, s);
        if (length > 1) {
            f /= length;
            s /= length;
        }
        boolean sprint = (forward > 0 || omniSprint && length > 0) && !slowed;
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
        if (airStrafe && !startGround) {
            double speed = Math.hypot(mx, mz);
            mx = -Math.sin(yawRad) * speed;
            mz = Math.cos(yawRad) * speed;
        }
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
        double threshold = protocol < Protocol.V1_18_2 ? 0.0009 : 4e-8;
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
        if (pos || rot || g != sentGround || protocol <= Protocol.V1_8) {
            sentGround = g;
            reply(t -> data.onMove(pos, rot, g, px, py, pz, pyaw, ppitch, t));
        }
        endTick();
    }

    void endTick() {
        if (protocol >= Protocol.V1_21_2 && !noTickEnd) {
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

    /** The driver's client moves the vehicle there. */
    void drive(double vx, double vy, double vz) {
        reply(t -> {
            vehicleX = vx;
            vehicleY = vy;
            vehicleZ = vz;
            data.onVehicleMove(vx, vy, vz);
        });
    }

    /** One tick of movement and looking around, to an exact place. */
    void glideTo(double px, double py, double pz, boolean onGround) {
        x = px;
        y = py;
        z = pz;
        float pyaw = yaw, ppitch = pitch;
        reply(t -> data.onMove(true, true, onGround, px, py, pz, pyaw, ppitch, t));
        endTick();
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
    public void alert(String message, String player) {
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
