package dev.vigil.core.world;

/**
 * What the server knows about a player and the blocks around them at one tick. Filled in on the server
 * (or Folia region) thread, then read by the network thread and never changed again.
 */
public final class Environment {
    public static final int NO_VEHICLE = 0, BOAT = 1, MOUNT = 2;

    // World, from scan(), and where it was scanned.
    public double scanX, scanY, scanZ;
    public boolean noSolid;
    public boolean liquid;
    public boolean climb;
    public boolean sticky;
    public boolean bouncy;
    public boolean headBlocked;
    public boolean wallNear;
    /** Whether any liquid nearby has a current. */
    public boolean flowing;
    /** What scan() read, cell by cell. */
    private int gridX, gridY, gridZ, sizeX, sizeY, sizeZ;
    private int[] grid = new int[0];
    /** This and earlier scans. Set on the merged snapshot the checks use. */
    public Terrain terrain;

    // Player state, from the platform.
    public int entityId = -1;
    public int ping;
    public boolean bypass;
    /** Riding, gliding, riptiding, flying, dead, asleep or spectating: movement is not modelled. */
    public boolean unmodelled;
    /** As {@link #unmodelled}, but for any reason except gliding. */
    public boolean unmodelledOther;
    public boolean gliding;
    /** Wears something to glide with. */
    public boolean wings;
    /** Holds a firework rocket. */
    public boolean rocket;
    /** Entity id of what the player rides, and whether it is a boat or a mount that must fall. */
    public int vehicle = -1;
    public int vehicleKind = NO_VEHICLE;
    /** All traits around the vehicle, and where it was. */
    public int vehicleSeen;
    private double vehicleX, vehicleY, vehicleZ;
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
    public double gravityMax = 0.08;
    /** Upward speed of a jump, jump boost included. */
    public double jumpPower = 0.42;
    /** Depth strider: 0 for none, 1 for level 3. */
    public double waterEfficiency;
    public double waterEfficiencyMin;
    /** Has dolphin's grace. */
    public boolean dolphin;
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
        gridX = minX;
        gridY = minY;
        gridZ = minZ;
        sizeX = maxX - minX + 1;
        sizeY = maxY - minY + 1;
        sizeZ = maxZ - minZ + 1;
        grid = new int[sizeX * sizeY * sizeZ];
        int cell = 0;
        for (int by = minY; by <= maxY; by++) {
            for (int bx = minX; bx <= maxX; bx++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    int traits = blocks.traits(bx, by, bz);
                    seen |= traits;
                    grid[cell++] = traits;
                    if ((traits & BlockTraits.OTHER) != 0) {
                        headBlocked |= by >= headFrom;
                        wallNear |= by >= feet;
                    }
                }
            }
        }
        liquid = (seen & BlockTraits.LIQUID) != 0;
        climb = (seen & BlockTraits.CLIMB) != 0;
        sticky = (seen & BlockTraits.STICKY) != 0;
        bouncy = (seen & BlockTraits.BOUNCY) != 0;
        noSolid = (seen & ~(BlockTraits.AIR | BlockTraits.LIQUID | BlockTraits.FLOWING)) == 0;
        flowing = (seen & BlockTraits.FLOWING) != 0;
    }

    /** Boats and mounts are wider than their rider, and hang below or stand above them. */
    public void scanVehicle(Blocks blocks, double x, double y, double z) {
        vehicleX = x;
        vehicleY = y;
        vehicleZ = z;
        for (int by = floor(y - 1); by <= floor(y + 2.2); by++) {
            for (int bx = floor(x - 1.5); bx <= floor(x + 1.5); bx++) {
                for (int bz = floor(z - 1.5); bz <= floor(z + 1.5); bz++) {
                    vehicleSeen |= blocks.traits(bx, by, bz);
                }
            }
        }
    }

    /** What this scan saw in a cell, or 0 if it did not look there. */
    int traitsAt(int x, int y, int z) {
        int dx = x - gridX, dy = y - gridY, dz = z - gridZ;
        return dx < 0 || dy < 0 || dz < 0 || dx >= sizeX || dy >= sizeY || dz >= sizeZ ? 0
                : grid[(dy * sizeX + dx) * sizeZ + dz];
    }

    /**
     * Whether the scan still covers a player at this position. A burst of delayed packets can carry them far
     * from where the server last looked, and stale block data must not convict anyone.
     */
    public boolean covers(double x, double y, double z) {
        return Math.abs(x - scanX) <= 0.65 && Math.abs(z - scanZ) <= 0.65 && y - scanY <= 0.55 && scanY - y <= 0.9;
    }

    /** Whether this is about one tick from where the server last looked, at this many blocks a tick. */
    public boolean isNear(double x, double y, double z, double speed) {
        return distance(x - scanX, y - scanY, z - scanZ) <= speed * 1.5 + 0.7;
    }

    public boolean isNearVehicle(double x, double y, double z, double speed) {
        return distance(x - vehicleX, y - vehicleY, z - vehicleZ) <= speed * 1.5 + 0.7;
    }

    private static double distance(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }

    /** Adds an older snapshot, always resolving disagreement in the player's favour. */
    void mergeWorld(Environment o) {
        noSolid &= o.noSolid;
        liquid |= o.liquid;
        climb |= o.climb;
        sticky |= o.sticky;
        bouncy |= o.bouncy;
        headBlocked |= o.headBlocked;
        wallNear |= o.wallNear;
        flowing |= o.flowing;
        vehicleSeen |= o.vehicleSeen;
    }

    void mergeState(Environment o) {
        bypass |= o.bypass;
        unmodelled |= o.unmodelled;
        unmodelledOther |= o.unmodelledOther;
        gliding |= o.gliding;
        wings |= o.wings;
        rocket |= o.rocket;
        canFly |= o.canFly;
        creative |= o.creative;
        adventure |= o.adventure;
        levitation |= o.levitation;
        slowFalling |= o.slowFalling;
        usingItem &= o.usingItem;
        spear |= o.spear;
        sprintSpeed = Math.max(sprintSpeed, o.sprintSpeed);
        gravity = Math.min(gravity, o.gravity);
        gravityMax = Math.max(gravityMax, o.gravity);
        jumpPower = Math.max(jumpPower, o.jumpPower);
        waterEfficiencyMin = Math.min(waterEfficiencyMin, o.waterEfficiency);
        waterEfficiency = Math.max(waterEfficiency, o.waterEfficiency);
        dolphin |= o.dolphin;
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
        e.noSolid = noSolid;
        e.liquid = liquid;
        e.climb = climb;
        e.sticky = sticky;
        e.bouncy = bouncy;
        e.headBlocked = headBlocked;
        e.wallNear = wallNear;
        e.flowing = flowing;
        e.entityId = entityId;
        e.ping = ping;
        e.bypass = bypass;
        e.unmodelled = unmodelled;
        e.unmodelledOther = unmodelledOther;
        e.gliding = gliding;
        e.wings = wings;
        e.rocket = rocket;
        e.vehicle = vehicle;
        e.vehicleKind = vehicleKind;
        e.vehicleSeen = vehicleSeen;
        e.vehicleX = vehicleX;
        e.vehicleY = vehicleY;
        e.vehicleZ = vehicleZ;
        e.canFly = canFly;
        e.creative = creative;
        e.adventure = adventure;
        e.levitation = levitation;
        e.slowFalling = slowFalling;
        e.usingItem = usingItem;
        e.spear = spear;
        e.sprintSpeed = sprintSpeed;
        e.gravity = gravity;
        e.gravityMax = gravity;
        e.jumpPower = jumpPower;
        e.waterEfficiency = waterEfficiency;
        e.waterEfficiencyMin = waterEfficiency;
        e.dolphin = dolphin;
        e.stepHeight = stepHeight;
        e.entityReach = entityReach;
        e.blockReach = blockReach;
        e.scale = scale;
        return e;
    }
}
