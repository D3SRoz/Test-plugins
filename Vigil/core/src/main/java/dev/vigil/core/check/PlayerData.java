package dev.vigil.core.check;

import dev.vigil.core.Engine;
import dev.vigil.core.Protocol;
import dev.vigil.core.Settings;
import dev.vigil.core.Text;
import dev.vigil.core.latency.EntityTracker;
import dev.vigil.core.latency.Transactions;
import dev.vigil.core.world.Environment;
import dev.vigil.core.world.EnvironmentHistory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * One player's state. Every {@code on...} method runs on that player's network thread, so the checks need no
 * locks; the only thing crossing threads is the published {@link Environment}.
 */
public final class PlayerData {
    /** How long a teleport or push may stay half-confirmed before it stops excusing movement. */
    static final int MAX_UNCERTAIN_TICKS = 20;

    public final UUID uuid;
    public final int protocol;
    public final Transactions transactions = new Transactions();
    public final EntityTracker entities = new EntityTracker(transactions);
    public volatile String name;
    final Engine engine;

    private final MovementCheck movement = new MovementCheck(this);
    private final DirectionCheck direction = new DirectionCheck(this);
    private final GlideCheck glide = new GlideCheck(this);
    private final VehicleCheck vehicle = new VehicleCheck(this);
    private final VelocityCheck velocity = new VelocityCheck(this);
    private final CombatCheck combat = new CombatCheck(this);
    private final AimCheck aim = new AimCheck(this);
    private final ClickCheck clicks = new ClickCheck(this);
    private final BlockCheck blocks = new BlockCheck(this);
    private final InventoryCheck inventory = new InventoryCheck(this);
    private final TimerCheck timer = new TimerCheck(this);
    private final PlacedBlocks placed = new PlacedBlocks(this);
    final Setback setback = new Setback(this);
    private final Violations violations = new Violations(this);

    /** Null until the server has ticked the player once. */
    public volatile Environment env;
    private final EnvironmentHistory history = new EnvironmentHistory();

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
    private int wingsOpenedTick = -1000;
    private boolean movedThisTick;
    /**
     * Whether this client's end-of-tick packets reach us. Servers before 1.21.2 never see them, and a cheat may
     * leave them out; until one arrives every movement packet counts as a tick, as for older clients.
     */
    private boolean explicitTicks;
    private double extraMoves;
    private long lastWithheldFlag;
    private int heldSlot = -1;

    private int teleportsActive;
    private int teleportResponses;
    private int teleportTick;
    /** From 26.3 the server learns the position from the teleport confirmation; no movement packet repeats it. */
    private volatile boolean positionInConfirm;

    /** Whether the menu the server opened last has rows of nine. */
    private volatile boolean chestOpen;
    private String brand = "unknown";

    public PlayerData(Engine engine, UUID uuid, String name, int protocol) {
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
        return protocol <= Protocol.V1_8 || explicitTicks;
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
    public void updateEnvironment(Environment now) {
        now.ping = transactions.roundTrip;
        env = history.add(now);
    }

    public void onMenuOpened(boolean chest) {
        chestOpen = chest;
    }

    // ---- Client packets ----------------------------------------------------------------------------------

    public void onMove(boolean hasPos, boolean hasRot, boolean onGround,
                       double nx, double ny, double nz, float nyaw, float npitch, long now) {
        if (hasPos && !(finite(nx) && finite(ny) && finite(nz)) || hasRot && !(finite(nyaw) && finite(npitch))) {
            flag(CheckType.BAD_PACKETS, 5, "non-finite position");
            return;
        }
        if (hasRot && Math.abs(npitch) > 90.01f) {
            flag(CheckType.BAD_PACKETS, 1, "pitch " + Text.round(npitch));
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
        if (hasPos && hasRot && protocol >= Protocol.V1_17 && protocol < Protocol.V1_21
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
        if (protocol < Protocol.V1_21_2) {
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
            direction.onTick(env);
            glide.onTick(env);
            if (yaw != lastYaw || pitch != lastPitch) {
                inventory.onTurn();
            }
            aim.onTick(hasRot);
            setback.remember();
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
        inventory.endTick();
        clicks.onTick();
        velocity.endTick();
        tick++;
        violations.decay(now);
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
        direction.reset();
        glide.reset();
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
        inventory.onAttack();
        lastAttackTick = tick;
        lastTarget = entityId;
        return settings().cancelHits && violations.cancelsHits(now);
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
        glide.onUseItem();
        combat.onItemUse();
    }

    public void onPlace(int face, int bx, int by, int bz) {
        glide.onUseItem();
        combat.onItemUse();
        if (face >= 0 && face <= 5) {
            clicks.onPlace();
        }
        if (active() && face >= 0 && face <= 5) {
            blocks.onPlace(face, bx, by, bz, env);
        }
        if (face >= 0 && face <= 5) {
            placed.remember(face, bx, by, bz);
        }
    }

    boolean placedUnder(double half) {
        return placed.under(half);
    }

    /** Whether the client may see a block here that it placed itself, or the other half of one. */
    boolean placedNear(int bx, int by, int bz) {
        return placed.near(bx, by, bz);
    }

    public void onHeldSlot(int slot) {
        if (slot == heldSlot && active()) {
            flag(CheckType.BAD_PACKETS, 0.5, "repeated slot " + slot);
        }
        combat.onSlotChange();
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

    /** The client opens its wings before the server knows. */
    public void onGlideStart() {
        if (active() && env.wings) {
            wingsOpenedTick = tick;
        }
    }

    /** Where the client has steered its boat or mount. */
    public void onVehicleMove(double nx, double ny, double nz) {
        if (!(finite(nx) && finite(ny) && finite(nz))) {
            flag(CheckType.BAD_PACKETS, 5, "non-finite position");
        } else if (active()) {
            vehicle.onMove(nx, ny, nz, env);
        }
    }

    /** {@code window} is 0 for the player's own inventory, which opens without telling the server. */
    public void onWindowClick(int window, int slot, boolean shift) {
        if (active()) {
            inventory.onClick(slot, shift, window != 0 && chestOpen);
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
                engine.platform.alert(Text.color("&c&lVigil &8> &f" + name + " &7joined with client brand &f" + brand), name);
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

    /** The server moves the vehicle under the player. */
    public void onVehicleCorrected() {
        vehicle.excuse(env == null ? 0 : env.ping);
    }

    public void onEntityPushed(int id) {
        Environment e = env;
        if (e != null && e.vehicleKind != Environment.NO_VEHICLE && e.vehicle == id) {
            onVehicleCorrected();
        }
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
        inventory.onOpen();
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
        setback.forget();
        heldSlot = -1;
        exemptMovement(100);
        vehicle.reset();
        velocity.clear();
    }

    /**
     * Whether nothing around steers, holds or pushes the player, so that a tick follows exactly from
     * the last. Only means something while the server's last look covers the player.
     */
    boolean inTheOpen(Environment e) {
        return !(e.unmodelled || e.liquid || e.climb || e.sticky || e.bouncy || e.wallNear || !movedPosition
                || movementExempt() || velocityPossible() || tick - wingsOpenedTick < 10
                || protocol > Protocol.V1_8 && entities.touching(x, y, z) > 0);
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
        violations.flag(type, amount, detail);
    }

    double level(CheckType type) {
        return violations.level(type);
    }

    /** For the /logs menu. */
    public List<String> status() {
        Environment e = env;
        List<String> lines = new ArrayList<>();
        lines.add("&7Client: &f" + brand);
        lines.add("&7Ping: &f" + (e == null ? "?" : e.ping));
        lines.add("&7Score right now: &f" + Math.round(violations.score()));
        return lines;
    }

    /** For /vigil info. */
    public String summary() {
        List<String> parts = violations.list();
        Environment e = env;
        return "brand " + brand + ", protocol " + protocol + ", ping " + (e == null ? "?" : e.ping)
                + ", score " + Text.round(violations.score()) + (parts.isEmpty() ? ", no violations" : ": " + String.join(", ", parts));
    }

    private static boolean finite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }
}
