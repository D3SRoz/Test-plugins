package dev.vigil.core.world;

import java.util.Locale;

/** Sorts blocks into a few movement classes by name, so 1.8 materials and 26.x ids share one table. */
public final class BlockTraits {
    public static final int AIR = 1;
    public static final int LIQUID = 2;
    public static final int CLIMB = 4;
    /** Changes speed or fall rate in ways the movement model does not cover. */
    public static final int STICKY = 8;
    /** Can launch or push a player. */
    public static final int BOUNCY = 16;
    public static final int ICE = 32;
    public static final int BLUE_ICE = 64;
    /** Anything else that occupies space. */
    public static final int OTHER = 128;
    /** Liquid with a current. Platforms add this, and LIQUID for waterlogged blocks; names do not tell. */
    public static final int FLOWING = 256;

    private BlockTraits() {
    }

    public static int of(String rawName) {
        String n = rawName.toUpperCase(Locale.ROOT);
        if (n.equals("AIR") || n.equals("CAVE_AIR") || n.equals("VOID_AIR") || n.equals("LEGACY_AIR")) {
            return AIR;
        }
        if (n.equals("BUBBLE_COLUMN")) {
            return LIQUID | STICKY;
        }
        if (n.contains("WATER") && !n.contains("CAULDRON") || n.contains("LAVA") && !n.contains("CAULDRON")
                || n.contains("KELP") || n.contains("SEAGRASS")) {
            return LIQUID;
        }
        if (n.contains("LADDER") || n.contains("VINE") || n.equals("SCAFFOLDING") || n.contains("TRAPDOOR")
                || n.equals("TRAP_DOOR")) {
            return CLIMB | OTHER;
        }
        if (n.equals("WEB") || n.equals("COBWEB") || n.equals("SWEET_BERRY_BUSH") || n.equals("POWDER_SNOW")
                || n.equals("HONEY_BLOCK")) {
            return STICKY | OTHER | (n.equals("HONEY_BLOCK") ? BOUNCY : 0);
        }
        if (n.startsWith("SLIME") || n.contains("PISTON") || n.endsWith("_BED") || n.equals("BED_BLOCK")
                || n.contains("SHULKER_BOX") || n.equals("SHELF_MUSHROOM")) {
            return BOUNCY | OTHER;
        }
        if (n.equals("BLUE_ICE")) {
            return BLUE_ICE | OTHER;
        }
        if (n.equals("ICE") || n.equals("PACKED_ICE") || n.equals("FROSTED_ICE")) {
            return ICE | OTHER;
        }
        return OTHER;
    }
}
