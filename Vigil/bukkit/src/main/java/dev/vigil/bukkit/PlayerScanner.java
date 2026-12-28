package dev.vigil.bukkit;

import dev.vigil.core.BlockTraits;
import dev.vigil.core.Environment;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads a player's surroundings into an {@link Environment}. Features newer than 1.8 are looked up once. */
final class PlayerScanner {
    private final Map<Material, Integer> traits = new ConcurrentHashMap<>();

    private final Method gliding = method(Player.class, "isGliding");
    private final Method riptiding = method(Player.class, "isRiptiding");
    private final Method handRaised = method(Player.class, "isHandRaised");
    private Method getAttribute, getValue;
    private final Object speed, entityReach, blockReach, scale, gravity, stepHeight;

    PlayerScanner() {
        Class<?> attribute = type("org.bukkit.attribute.Attribute");
        if (attribute != null) {
            getAttribute = method(Player.class, "getAttribute", attribute);
            getValue = method(type("org.bukkit.attribute.AttributeInstance"), "getValue");
        }
        // 1.21.3 dropped the GENERIC_ and PLAYER_ prefixes.
        speed = constant(attribute, "MOVEMENT_SPEED", "GENERIC_MOVEMENT_SPEED");
        entityReach = constant(attribute, "ENTITY_INTERACTION_RANGE", "PLAYER_ENTITY_INTERACTION_RANGE");
        blockReach = constant(attribute, "BLOCK_INTERACTION_RANGE", "PLAYER_BLOCK_INTERACTION_RANGE");
        scale = constant(attribute, "SCALE", "GENERIC_SCALE");
        gravity = constant(attribute, "GRAVITY", "GENERIC_GRAVITY");
        stepHeight = constant(attribute, "STEP_HEIGHT", "GENERIC_STEP_HEIGHT");
    }

    Environment scan(Player player) {
        Environment env = new Environment();
        String mode = player.getGameMode().name();
        env.entityId = player.getEntityId();
        env.bypass = player.hasPermission("vigil.bypass");
        env.creative = mode.equals("CREATIVE");
        env.adventure = mode.equals("ADVENTURE");
        env.canFly = player.getAllowFlight();
        env.unmodelled = player.isInsideVehicle() || player.isFlying() || player.isDead() || player.isSleeping()
                || mode.equals("SPECTATOR") || is(gliding, player) || is(riptiding, player);
        env.usingItem = is(handRaised, player) || player.isBlocking();
        ItemStack held = player.getItemInHand();
        env.spear = held != null && held.getType().name().endsWith("_SPEAR");

        int speedLevel = 0;
        for (PotionEffect effect : player.getActivePotionEffects()) {
            String name = effect.getType().getName();
            if (name.equals("LEVITATION")) {
                env.levitation = true;
            } else if (name.equals("SLOW_FALLING")) {
                env.slowFalling = true;
            } else if (name.equals("SPEED")) {
                speedLevel = effect.getAmplifier() + 1;
            }
        }
        double walking = value(player, speed, -1);
        if (walking < 0) {
            env.sprintSpeed = player.getWalkSpeed() / 2.0 * (1 + 0.2 * speedLevel) * 1.3;
        } else {
            env.sprintSpeed = player.isSprinting() ? walking : walking * 1.3;
        }
        env.entityReach = value(player, entityReach, 0);
        env.blockReach = value(player, blockReach, env.creative ? 5 : 4.5);
        env.scale = value(player, scale, 1);
        env.gravity = value(player, gravity, 0.08);
        env.stepHeight = value(player, stepHeight, 0.6);

        org.bukkit.Location at = player.getLocation();
        World world = player.getWorld();
        env.scan((x, y, z) -> traits(world, x, y, z), at.getX(), at.getY(), at.getZ());
        return env;
    }

    private int traits(World world, int x, int y, int z) {
        try {
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                return BlockTraits.OTHER;
            }
            return traits.computeIfAbsent(world.getBlockAt(x, y, z).getType(), m -> BlockTraits.of(m.name()));
        } catch (RuntimeException otherRegion) {
            // Folia refuses reads across a region border. Unknown means solid, which disables strict checks.
            return BlockTraits.OTHER;
        }
    }

    private double value(Player player, Object attribute, double fallback) {
        if (attribute == null || getAttribute == null || getValue == null) {
            return fallback;
        }
        try {
            Object instance = getAttribute.invoke(player, attribute);
            return instance == null ? fallback : (double) getValue.invoke(instance);
        } catch (ReflectiveOperationException e) {
            return fallback;
        }
    }

    private static boolean is(Method method, Player player) {
        try {
            return method != null && (boolean) method.invoke(player);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static Class<?> type(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters) {
        try {
            return owner == null ? null : owner.getMethod(name, parameters);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Object constant(Class<?> owner, String... names) {
        for (String name : names) {
            try {
                if (owner != null) {
                    return owner.getField(name).get(null);
                }
            } catch (ReflectiveOperationException ignored) {
                // Try the older name.
            }
        }
        return null;
    }
}
