package dev.vigil.core.check;

/**
 * Every detection. {@code weight} is how much one violation adds to a player's combined suspicion score:
 * near-impossible packets weigh a lot, statistical evidence (aim, clicks) weighs little.
 */
public enum CheckType {
    REACH("reach", "Hit from further than the client allows", 6, true, false),
    HITBOX("hitbox", "Hit a player the crosshair was not on", 3, true, false),
    KILLAURA_NOSWING("killaura-noswing", "Attacked without swinging", 8, true, false),
    KILLAURA_MULTI("killaura-multi", "Attacked several entities in one tick", 8, true, false),
    KILLAURA_INVENTORY("killaura-inventory", "Attacked with a container open", 6, true, false),
    KILLAURA_USING("killaura-using", "Attacked while eating, drawing a bow or blocking", 5, true, false),
    AUTOBLOCK("autoblock", "1.8: attacked in the same tick as block/unblock", 6, true, false),
    AIM_GCD("aim-gcd", "Rotations do not match any mouse sensitivity", 2, false, false),
    AIM_SNAP("aim-snap", "Snapped to a target and stopped dead", 3, false, false),
    AIM_ROUND("aim-round", "Rotations are rounded numbers", 4, false, false),
    AIM_LOCK("aim-lock", "Crosshair is glued to a moving target", 4, false, false),
    CLICKER_CPS("autoclicker-cps", "Clicks per second above the limit", 3, false, false),
    CLICKER_STEADY("autoclicker-steady", "Click timing is too even", 3, false, false),
    CLICKER_TIRELESS("autoclicker-tireless", "Long fast clicking with no human pauses", 1, false, false),
    CRITICALS("criticals", "Faked a tiny hop to force critical hits", 4, false, false),
    VELOCITY_VERTICAL("velocity-vertical", "Ignored vertical knockback", 5, false, false),
    VELOCITY_HORIZONTAL("velocity-horizontal", "Ignored horizontal knockback", 4, false, false),
    FLY("fly", "Did not fall like gravity requires", 4, false, true),
    SPEED("speed", "Moved faster than friction and acceleration allow", 4, false, true),
    STRAFE("strafe", "Changed direction in the air more than the keys allow", 3, false, true),
    SPRINT("sprint", "Sprinted sideways or backwards", 3, false, true),
    NOSLOW("noslow", "Not slowed while eating or blocking", 3, false, true),
    STEP("step", "Stepped up too high", 4, false, true),
    GROUND_SPOOF("groundspoof", "Claimed to stand on air or water (NoFall, Jesus)", 4, false, true),
    VEHICLE("vehicle", "Flew or sped in a boat, or flew on a mount", 4, false, true),
    TIMER("timer", "Game running faster than real time", 4, false, true),
    BLINK("blink", "Held back movement while still connected", 3, false, false),
    PLACE_REACH("block-place-interaction", "Placed on or used a block from too far away", 4, false, false),
    PLACE_ROTATION("place-rotation", "Placed without looking at the block (Scaffold)", 3, false, false),
    PLACE_FACE("place-face", "Placed on a face that cannot be seen", 4, false, false),
    PLACE_AIR("place-air", "Placed a block against thin air", 4, false, false),
    BREAK_REACH("break-reach", "Broke a block from too far away (Nuker)", 4, false, false),
    INVENTORY_LOOK("inventory-look", "Clicked in an inventory while looking around or fighting", 4, false, false),
    INVENTORY_STEAL("inventory-steal", "Emptied a chest too fast or too evenly (ChestStealer)", 3, false, false),
    PING_WITHHELD("ping-withheld", "Kept playing without answering pings", 5, true, false),
    BAD_PACKETS("badpackets", "Sent something a real client cannot send", 10, true, false);

    public final String id;
    public final String description;
    public final double weight;
    /** Whether a flag should block the player's next hits for a moment. */
    public final boolean cancelsHits;
    /** Whether a flag may teleport the player back. */
    public final boolean setsBack;

    CheckType(String id, String description, double weight, boolean cancelsHits, boolean setsBack) {
        this.id = id;
        this.description = description;
        this.weight = weight;
        this.cancelsHits = cancelsHits;
        this.setsBack = setsBack;
    }

    /** What this check was called before, so old settings and flag logs still count. */
    public String oldId() {
        return this == PLACE_REACH ? "place-reach" : id;
    }

    /** Null if there is no such check. */
    public static CheckType byId(String id) {
        for (CheckType type : values()) {
            if (type.id.equals(id) || type.oldId().equals(id)) {
                return type;
            }
        }
        return null;
    }
}
