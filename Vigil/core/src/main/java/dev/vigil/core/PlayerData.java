package dev.vigil.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * One player's state. Every {@code on...} method runs on that player's network thread, so the checks need no
 * locks; the only thing crossing threads is the published {@link Environment}.
 */
public final class PlayerData {
    static final int PROTOCOL_1_8 = 47;
    static final int PROTOCOL_1_13 = 393;
    static final int PROTOCOL_1_17 = 755;
    static final int PROTOCOL_1_18_2 = 758;
    static final int PROTOCOL_1_21 = 767;
    /** From here clients send an explicit end-of-tick packet. */
    static final int PROTOCOL_1_21_2 = 768;
    /** How long a teleport or push may stay half-confirmed before it stops excusing movement. */
    static final int MAX_UNCERTAIN_TICKS = 20;

    public final UUID uuid;
    public final int protocol;
    public final Transactions transactions = new Transactions();
    public final EntityTracker entities = new EntityTracker(transactions);
    volatile String name;
    final Engine engine;

    private final MovementCheck movement = new MovementCheck(this);
    private final VelocityCheck velocity = new VelocityCheck(this);
    private final CombatCheck combat = new CombatCheck(this);
    private final AimCheck aim = new AimCheck(this);
    private final ClickCheck clicks = new ClickCheck(this);
    private final BlockCheck blocks = new BlockCheck(this);
    private final TimerCheck timer = new TimerCheck(this);

    /** Null until the server has ticked the player once. */
    volatile Environment env;
    private final ArrayDeque<Environment> history = new ArrayDeque<>();

    double x, y, z, dx, dy, dz;
    float yaw, pitch, lastYaw, lastPitch;
    boolean hasPosition;
    boolean movedPosition;
    /** Ground flag of this tick and the two before it. */
    boolean ground, lastGround, lastLastGround;
    int tick;
    int lastAttackTick = -1000;
    int lastTarget = -1;
    int lastSlotChangeTick = -1000;
    int containersOpen;
    /** Changes whenever the server closes a window, so an open that is still in flight cannot outlive it. */
    private int windowEpoch;
    private int exemptUntil = 60;
    private boolean movedThisTick;
    /**
     * Whether this client's end-of-tick packets reach us. Servers before 1.21.2 never see them, and a cheat may
     * leave them out; until one arrives every movement packet counts as a tick, as for older clients.
     */
    private boolean explicitTicks;
    private double extraMoves;
    private long lastWithheldFlag;
    private int heldSlot = -1;
    /** Block and tick of recent placements. */
    private final ArrayDeque<int[]> placed = new ArrayDeque<>();

    private int teleportsActive;
    private int teleportResponses;
    private int teleportTick;
    /** From 26.3 the server learns the position from the teleport confirmation; no movement packet repeats it. */
    private volatile boolean positionInConfirm;

    private boolean hasSafe;
    private double safeX, safeY, safeZ;
    private int lastMovementFlagTick = -1000;
    private int lastSetbackTick = -1000;

    private final Map<CheckType, Double> levels = new EnumMap<>(CheckType.class);
    private final Map<CheckType, Long> lastAlert = new EnumMap<>(CheckType.class);
    private long lastDecay = System.currentTimeMillis();
    private long cancelHitsUntil;
    private boolean punished;
    private String brand = "unknown";

    PlayerData(Engine engine, UUID uuid, String name, int protocol) {
        this.engine = engine;
        this.uuid = uuid;
        this.name = name;
        this.protocol = protocol;
    }

    Settings settings() {
        return engine.settings();
    }

    /** True when every client tick is visible to us, even while the player stands still. */
    boolean tickAccurate() {
        return protocol <= PROTOCOL_1_8 || explicitTicks;
    }

    boolean active() {
        Environment e = env;
        return e != null && !e.bypass && hasPosition;
    }

    boolean movementExempt() {
        return tick < exemptUntil || teleportsActive > 0 && tick - teleportTick <= MAX_UNCERTAIN_TICKS;
    }

    void exemptMovement(int ticks) {
        exemptUntil = Math.max(exemptUntil, tick + ticks);
    }

    // ---- Server tick thread ------------------------------------------------------------------------------

    /** Publishes a new snapshot, merged with recent ones so latency always counts in the player's favour. */
    void updateEnvironment(Environment now) {
        now.ping = transactions.roundTrip;
        synchronized (history) {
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
            env = merged;
        }
    }

    // ---- Client packets ----------------------------------------------------------------------------------

    public void onMove(boolean hasPos, boolean hasRot, boolean onGround,
                       double nx, double ny, double nz, float nyaw, float npitch, long now) {
        if (hasPos && !(finite(nx) && finite(ny) && finite(nz)) || hasRot && !(finite(nyaw) && finite(npitch))) {
            flag(CheckType.BAD_PACKETS, 5, "non-finite position");
            return;
        }
        if (hasRot && Math.abs(npitch) > 90.01f) {
            flag(CheckType.BAD_PACKETS, 1, "pitch " + round(npitch));
        }
        if (!positionInConfirm && hasPos && hasRot && teleportsActive > 0 && teleportResponses < teleportsActive) {
            teleportResponses++;
            place(nx, ny, nz, nyaw, npitch, onGround);
            return;
        }
        if (!hasPosition) {
            if (hasPos) {
                place(nx, ny, nz, hasRot ? nyaw : yaw, hasRot ? npitch : pitch, onGround);
            }
            return;
        }
        // 1.17-1.20.6 clients repeat their position when using an item; that is not a game tick.
        if (hasPos && hasRot && protocol >= PROTOCOL_1_17 && protocol < PROTOCOL_1_21
                && nx == x && ny == y && nz == z) {
            yaw = nyaw;
            pitch = npitch;
            return;
        }
        if (explicitTicks && movedThisTick) {
            // Vanilla moves once per tick. Count the extra move as a tick of its own, so the timer sees it too.
            endTick(now);
            if (++extraMoves > 3 && active()) {
                extraMoves = 2;
                flag(CheckType.BAD_PACKETS, 1, "several moves in one tick");
            }
        }
        advance(hasPos, hasRot, onGround, nx, ny, nz, nyaw, npitch);
        movedThisTick = true;
        if (!explicitTicks) {
            endTick(now);
        }
    }

    /** Call before the first packet when the server is 26.3 or newer. */
    public void expectPositionInConfirm() {
        positionInConfirm = true;
    }

    /** 26.3 and newer servers. Ignored unless a teleport is due: anyone can send this packet at any time. */
    public void onTeleportConfirm(double nx, double ny, double nz, float nyaw, float npitch) {
        if (!(finite(nx) && finite(ny) && finite(nz) && finite(nyaw) && finite(npitch))) {
            flag(CheckType.BAD_PACKETS, 5, "non-finite position");
            return;
        }
        if (teleportResponses < teleportsActive) {
            teleportResponses++;
            place(nx, ny, nz, nyaw, npitch, false);
        }
    }

    public void onTickEnd(long now) {
        if (protocol < PROTOCOL_1_21_2) {
            return;
        }
        explicitTicks = true;
        extraMoves = Math.max(0, extraMoves - 0.05);
        if (!movedThisTick && hasPosition) {
            advance(false, false, ground, x, y, z, yaw, pitch);
        }
        endTick(now);
    }

    private void advance(boolean hasPos, boolean hasRot, boolean onGround,
                         double nx, double ny, double nz, float nyaw, float npitch) {
        lastYaw = yaw;
        lastPitch = pitch;
        if (hasRot) {
            yaw = nyaw;
            pitch = npitch;
        }
        dx = hasPos ? nx - x : 0;
        dy = hasPos ? ny - y : 0;
        dz = hasPos ? nz - z : 0;
        movedPosition = hasPos;
        if (hasPos) {
            x = nx;
            y = ny;
            z = nz;
        }
        lastLastGround = lastGround;
        lastGround = ground;
        ground = onGround;
        if (active()) {
            velocity.onTick(env);
            movement.onTick(env);
            aim.onTick(hasRot);
            rememberSafePosition();
        }
    }

    private void endTick(long now) {
        movedThisTick = false;
        dropOverduePings(now);
        if (active()) {
            combat.onTick(env);
            blocks.onTick(env);
            timer.onTick(now);
        } else {
            combat.discard();
            blocks.discard();
        }
        clicks.onTick();
        velocity.endTick();
        tick++;
        decay(now);
    }

    private void dropOverduePings(long now) {
        if (transactions.expireOverdue(now)) {
            entities.prune(now, tick);
            if (active() && now - lastWithheldFlag >= 1000) {
                lastWithheldFlag = now;
                flag(CheckType.PING_WITHHELD, 1, "no answer for 5 seconds");
            }
        }
    }

    private void place(double nx, double ny, double nz, float nyaw, float npitch, boolean onGround) {
        x = nx;
        y = ny;
        z = nz;
        yaw = lastYaw = nyaw;
        pitch = lastPitch = npitch;
        dx = dy = dz = 0;
        ground = lastGround = lastLastGround = onGround;
        hasPosition = true;
        exemptMovement(5);
        movement.reset();
        aim.reset();
    }

    /** Returns true if the hit should be thrown away. */
    public boolean onAttack(int entityId, long now) {
        if (!active()) {
            return false;
        }
        dropOverduePings(now);
        combat.onAttack(entityId, env);
        velocity.onAttack();
        movement.onAttack();
        lastAttackTick = tick;
        lastTarget = entityId;
        return settings().cancelHits && now < cancelHitsUntil;
    }

    public void onSwing(long now) {
        combat.onSwing();
        if (active()) {
            clicks.onSwing(now);
        }
    }

    public void onDig(boolean start, boolean finish, boolean releaseItem, int bx, int by, int bz) {
        if (releaseItem) {
            combat.onItemRelease();
        }
        if (start || finish) {
            clicks.onDig(start, finish);
            if (active()) {
                blocks.onDig(bx, by, bz, env);
            }
        }
    }

    public void onDigCancelled() {
        clicks.onDig(false, true);
    }

    public void onUseItem() {
        combat.onItemUse();
    }

    public void onPlace(int face, int bx, int by, int bz) {
        combat.onItemUse();
        if (face >= 0 && face <= 5) {
            clicks.onPlace();
            rememberPlaced(face, bx, by, bz);
        }
        if (active() && face >= 0 && face <= 5) {
            blocks.onPlace(face, bx, by, bz, env);
        }
    }

    /** The client stands on a block from the moment it places it, even if the server then refuses. */
    private void rememberPlaced(int face, int bx, int by, int bz) {
        int[] step = {0, -1, 0, 0, 1, 0, 0, 0, -1, 0, 0, 1, -1, 0, 0, 1, 0, 0};
        placed.addLast(new int[]{bx + step[face * 3], by + step[face * 3 + 1], bz + step[face * 3 + 2], tick});
        if (placed.size() > 16) {
            placed.pollFirst();
        }
    }

    /** Whether the player may be standing on a block they just placed. */
    boolean placedUnder(double half) {
        int keep = 10 + env.ping / 50;
        int below = Terrain.floor(y - 0.001);
        for (int[] at : placed) {
            if (tick - at[3] <= keep && at[1] == below
                    && at[0] + 1 > Math.min(x, x - dx) - half && at[0] < Math.max(x, x - dx) + half
                    && at[2] + 1 > Math.min(z, z - dz) - half && at[2] < Math.max(z, z - dz) + half) {
                return true;
            }
        }
        return false;
    }

    public void onHeldSlot(int slot) {
        if (slot == heldSlot && active()) {
            flag(CheckType.BAD_PACKETS, 0.5, "repeated slot " + slot);
        }
        heldSlot = slot;
        lastSlotChangeTick = tick;
    }

    public void onAbilities(boolean flying) {
        Environment e = env;
        if (flying && active() && tick > 60 && !e.canFly && !e.unmodelled) {
            flag(CheckType.BAD_PACKETS, 1, "toggled flight without permission");
        }
        // Only players who may fly get leeway: anyone can send this packet at any time.
        if (e != null && e.canFly) {
            exemptMovement(5);
        }
    }

    public void onClientCloseWindow() {
        containersOpen = 0;
    }

    public void onBrand(String raw) {
        StringBuilder clean = new StringBuilder();
        for (char c : raw.toCharArray()) {
            if (c > 31 && c < 127 && clean.length() < 48) {
                clean.append(c);
            }
        }
        brand = clean.toString().trim();
        String lower = brand.toLowerCase(Locale.ROOT);
        for (String bad : settings().blockedBrands) {
            if (!bad.isEmpty() && lower.contains(bad)) {
                engine.platform.alert(engine.color("&c&lVigil &8> &f" + name + " &7joined with client brand &f" + brand));
                break;
            }
        }
    }

    /** Returns true if the answer belongs to Vigil and need not reach the server. */
    public boolean onPingAnswer(int id, long now) {
        if (!transactions.onAnswer(id, now)) {
            return false;
        }
        entities.prune(now, tick);
        if (active()) {
            timer.onPingAnswer(now);
            combat.onPingAnswer(env);
        }
        return true;
    }

    // ---- Server packets ----------------------------------------------------------------------------------

    public void onPingSent(int id, long now) {
        transactions.onSent(id, now);
    }

    /** Two pings go around the teleport: the client's reply must arrive between their answers. */
    public int[] beginTeleport() {
        int before = transactions.allocate(() -> {
            teleportsActive++;
            teleportTick = tick;
        });
        int after = transactions.allocate(() -> {
            teleportsActive = Math.max(0, teleportsActive - 1);
            teleportResponses = Math.min(teleportResponses, teleportsActive);
            if (teleportsActive == 0) {
                teleportResponses = 0;
            }
            exemptMovement(5);
        });
        return new int[]{before, after};
    }

    public int[] beginVelocity(double vx, double vy, double vz, boolean additive) {
        return velocity.begin(vx, vy, vz, additive);
    }

    public void entitySpawned(int id, String type, double ex, double ey, double ez) {
        entities.spawn(id, type, ex, ey, ez);
    }

    public void entityMoved(int id, double ex, double ey, double ez) {
        entityMoved(id, ex, ey, ez, EntityTracker.INTERPOLATION);
    }

    /** {@code ticks} is how long the client takes to show the entity there. */
    public void entityMoved(int id, double ex, double ey, double ez, int ticks) {
        entities.moveBy(id, ex, ey, ez, ticks);
    }

    public void entityPlaced(int id, double ex, double ey, double ez) {
        entityPlaced(id, ex, ey, ez, EntityTracker.INTERPOLATION);
    }

    public void entityPlaced(int id, double ex, double ey, double ez, int ticks) {
        entities.moveTo(id, ex, ey, ez, ticks);
    }

    public void entityRemoved(int id) {
        entities.remove(id);
    }

    public void onUnknownPush() {
        exemptMovement(20 + (env == null ? 0 : env.ping / 50));
    }

    public int containerOpened() {
        int epoch = windowEpoch;
        return transactions.allocate(() -> {
            if (epoch == windowEpoch) {
                containersOpen = 1;
            }
        });
    }

    public void onServerCloseWindow() {
        windowEpoch++;
        containersOpen = 0;
    }

    public void onServerSlot() {
        heldSlot = -1;
    }

    public void onWorldChange() {
        entities.clear();
        onServerCloseWindow();
        hasSafe = false;
        heldSlot = -1;
        exemptMovement(100);
        velocity.clear();
    }

    boolean velocityPossible() {
        return velocity.possible();
    }

    double velocityRise(double most) {
        return velocity.verticalLimit(most);
    }

    double velocityAllowance() {
        return velocity.horizontalAllowance();
    }

    // ---- Violations --------------------------------------------------------------------------------------

    void flag(CheckType type, double amount, String detail) {
        Settings s = settings();
        Environment e = env;
        if (!s.enabled(type) || e != null && e.bypass) {
            return;
        }
        long now = System.currentTimeMillis();
        double level;
        synchronized (levels) {
            Double old = levels.get(type);
            level = (old == null ? 0 : old) + amount;
            levels.put(type, level);
        }
        engine.log.record(uuid, name, type, detail, e == null ? -1 : e.ping, now);
        if (type.cancelsHits) {
            cancelHitsUntil = now + 1000;
        }
        if (type.setsBack) {
            lastMovementFlagTick = tick;
            // Never upwards: falling into the void and cheating on purpose must not be a way out.
            if (s.setbacks && hasSafe && (e == null || safeY <= e.scanY + 2) && tick - lastSetbackTick > 10) {
                lastSetbackTick = tick;
                engine.platform.setback(uuid, safeX, safeY, safeZ);
            }
        }
        double score = score();
        Long last = lastAlert.get(type);
        if (last == null || now - last >= s.alertCooldownMs) {
            lastAlert.put(type, now);
            String message = engine.color(s.alertFormat)
                    .replace("%player%", name)
                    .replace("%check%", type.id)
                    .replace("%vl%", String.valueOf(Math.round(level)))
                    .replace("%detail%", detail)
                    .replace("%score%", String.valueOf(Math.round(score)));
            engine.platform.alert(message);
            if (s.logToConsole) {
                engine.platform.log(name + " failed " + type.id + " (" + detail + ") ping="
                        + (e == null ? -1 : e.ping) + " protocol=" + protocol + " score=" + round(score));
            }
        }
        if (s.punish && !punished && score >= s.punishScore && differentChecks() >= s.punishMinChecks) {
            punished = true;
            engine.platform.log("Punishing " + name + ": " + summary());
            engine.platform.runCommand(s.punishCommand.replace("%player%", name));
        }
    }

    /** One check alone tops out at 60% of the punishment score: a single faulty check cannot punish anyone. */
    double score() {
        Settings s = settings();
        double total = 0;
        synchronized (levels) {
            for (Map.Entry<CheckType, Double> entry : levels.entrySet()) {
                double part = entry.getValue() * s.weight(entry.getKey());
                total += s.punishMinChecks > 1 ? Math.min(part, s.punishScore * 0.6) : part;
            }
        }
        return total;
    }

    private int differentChecks() {
        int count = 0;
        synchronized (levels) {
            for (double level : levels.values()) {
                if (level >= 1) {
                    count++;
                }
            }
        }
        return count;
    }

    private void decay(long now) {
        if (now - lastDecay < 5000) {
            return;
        }
        double points = settings().decayPerMinute * (now - lastDecay) / 60000.0;
        lastDecay = now;
        synchronized (levels) {
            for (Map.Entry<CheckType, Double> entry : levels.entrySet()) {
                entry.setValue(Math.max(0, entry.getValue() - points / Math.max(0.1, settings().weight(entry.getKey()))));
            }
        }
        if (punished && score() < settings().punishScore / 2) {
            punished = false;
        }
    }

    double level(CheckType type) {
        synchronized (levels) {
            Double level = levels.get(type);
            return level == null ? 0 : level;
        }
    }

    /** For the /logs menu. */
    List<String> status() {
        Environment e = env;
        List<String> lines = new ArrayList<>();
        lines.add("&7Client: &f" + brand);
        lines.add("&7Ping: &f" + (e == null ? "?" : e.ping));
        lines.add("&7Score right now: &f" + Math.round(score()));
        return lines;
    }

    String summary() {
        List<String> parts = new ArrayList<>();
        synchronized (levels) {
            for (Map.Entry<CheckType, Double> entry : levels.entrySet()) {
                if (entry.getValue() >= 0.5) {
                    parts.add(entry.getKey().id + " x" + round(entry.getValue()));
                }
            }
        }
        Environment e = env;
        return "brand " + brand + ", protocol " + protocol + ", ping " + (e == null ? "?" : e.ping)
                + ", score " + round(score()) + (parts.isEmpty() ? ", no violations" : ": " + String.join(", ", parts));
    }

    /**
     * Remembers where the server has the player, never where the client claims to be: a setback must not take
     * anyone to a place the server did not let them reach.
     */
    private void rememberSafePosition() {
        Environment e = env;
        if (e.covers(x, y, z) && ground && lastGround && !e.noSolid && !e.unmodelled && !movementExempt()
                && tick - lastMovementFlagTick > 20) {
            hasSafe = true;
            safeX = e.scanX;
            safeY = e.scanY;
            safeZ = e.scanZ;
        }
    }

    private static boolean finite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
