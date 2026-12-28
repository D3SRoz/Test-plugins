package dev.vigil.core;

/**
 * What the server knows about a player and the blocks around them at one tick. Filled in on the server
 * (or Folia region) thread, then read by the network thread and never changed again.
 */
public final class Environment {
    // World, from scan(), and where it was scanned.
    double scanX, scanY, scanZ;
    public boolean airClear;
    public boolean noSolid;
    public boolean liquid;
    public boolean climb;
    public boolean sticky;
    public boolean bouncy;
    public boolean headBlocked;
    public boolean wallNear;
    public double slipperiness = 0.6;

    // Player state, from the platform.
    public int entityId = -1;
    public int ping;
    public boolean bypass;
    /** Riding, gliding, riptiding, flying, dead, asleep or spectating: movement is not modelled. */
    public boolean unmodelled;
    public boolean canFly;
    public boolean creative;
    public boolean adventure;
    public boolean levitation;
    public boolean slowFalling;
    public boolean usingItem;
    public boolean spear;
    /** Movement speed including the sprint bonus: 0.13 for a normal sprinting player. */
    public double sprintSpeed = 0.13;
    public double gravity = 0.08;
    public double stepHeight = 0.6;
    /** Server-side reach attribute, or 0 when the version has none. */
    public double entityReach;
    public double blockReach = 4.5;
    public double scale = 1;

    /** Reads block traits; return {@link BlockTraits#OTHER} for anything unknown or not loaded. */
    public interface Blocks {
        int traits(int x, int y, int z);
    }

    public void scan(Blocks blocks, double x, double y, double z) {
        scanX = x;
        scanY = y;
        scanZ = z;
        double radius = 0.3 * scale + 0.7;
        double height = 1.8 * scale;
        int minX = floor(x - radius), maxX = floor(x + radius);
        int minZ = floor(z - radius), maxZ = floor(z + radius);
        int minY = floor(y - 1.0), maxY = floor(y + height + 0.6);
        int headFrom = floor(y + height - 0.01);
        int feet = floor(y + 0.001);
        int seen = 0;
        for (int by = minY; by <= maxY; by++) {
            for (int bx = minX; bx <= maxX; bx++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    int traits = blocks.traits(bx, by, bz);
                    seen |= traits;
                    if ((traits & BlockTraits.OTHER) != 0) {
                        headBlocked |= by >= headFrom;
                        wallNear |= by >= feet;
                    }
                }
            }
        }
        airClear = seen == BlockTraits.AIR;
        noSolid = (seen & ~(BlockTraits.AIR | BlockTraits.LIQUID)) == 0;
        liquid = (seen & BlockTraits.LIQUID) != 0;
        climb = (seen & BlockTraits.CLIMB) != 0;
        sticky = (seen & BlockTraits.STICKY) != 0;
        bouncy = (seen & BlockTraits.BOUNCY) != 0;
        slipperiness = (seen & BlockTraits.BLUE_ICE) != 0 ? 0.989
                : (seen & BlockTraits.ICE) != 0 ? 0.98 : bouncy ? 0.8 : 0.6;
    }

    /**
     * Whether the scan still covers a player at this position. A burst of delayed packets can carry them far
     * from where the server last looked, and stale block data must not convict anyone.
     */
    boolean covers(double x, double y, double z) {
        return Math.abs(x - scanX) <= 0.65 && Math.abs(z - scanZ) <= 0.65 && y - scanY <= 0.55 && scanY - y <= 0.9;
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }

    /** Adds an older snapshot, always resolving disagreement in the player's favour. */
    void mergeWorld(Environment o) {
        airClear &= o.airClear;
        noSolid &= o.noSolid;
        liquid |= o.liquid;
        climb |= o.climb;
        sticky |= o.sticky;
        bouncy |= o.bouncy;
        headBlocked |= o.headBlocked;
        wallNear |= o.wallNear;
        slipperiness = Math.max(slipperiness, o.slipperiness);
    }

    void mergeState(Environment o) {
        bypass |= o.bypass;
        unmodelled |= o.unmodelled;
        canFly |= o.canFly;
        creative |= o.creative;
        adventure |= o.adventure;
        levitation |= o.levitation;
        slowFalling |= o.slowFalling;
        usingItem &= o.usingItem;
        spear |= o.spear;
        sprintSpeed = Math.max(sprintSpeed, o.sprintSpeed);
        gravity = Math.min(gravity, o.gravity);
        stepHeight = Math.max(stepHeight, o.stepHeight);
        entityReach = Math.max(entityReach, o.entityReach);
        blockReach = Math.max(blockReach, o.blockReach);
        scale = Math.max(scale, o.scale);
    }

    Environment copy() {
        Environment e = new Environment();
        e.scanX = scanX;
        e.scanY = scanY;
        e.scanZ = scanZ;
        e.airClear = airClear;
        e.noSolid = noSolid;
        e.liquid = liquid;
        e.climb = climb;
        e.sticky = sticky;
        e.bouncy = bouncy;
        e.headBlocked = headBlocked;
        e.wallNear = wallNear;
        e.slipperiness = slipperiness;
        e.entityId = entityId;
        e.ping = ping;
        e.bypass = bypass;
        e.unmodelled = unmodelled;
        e.canFly = canFly;
        e.creative = creative;
        e.adventure = adventure;
        e.levitation = levitation;
        e.slowFalling = slowFalling;
        e.usingItem = usingItem;
        e.spear = spear;
        e.sprintSpeed = sprintSpeed;
        e.gravity = gravity;
        e.stepHeight = stepHeight;
        e.entityReach = entityReach;
        e.blockReach = blockReach;
        e.scale = scale;
        return e;
    }
}
