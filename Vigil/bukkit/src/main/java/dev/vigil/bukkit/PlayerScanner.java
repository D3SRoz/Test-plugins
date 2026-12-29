package dev.vigil.bukkit;

import dev.vigil.core.world.BlockTraits;
import dev.vigil.core.world.Environment;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads a player's surroundings into an {@link Environment}. Features newer than 1.8 are looked up once. */
final class PlayerScanner {
    private final Map<Material, Integer> traits = new ConcurrentHashMap<>();

    private final Method gliding = method(Player.class, "isGliding");
    private final Method riptiding = method(Player.class, "isRiptiding");
    private static final List<String> MOUNTS = Arrays.asList("PIG", "STRIDER", "DONKEY", "MULE");
    private final Method offHand = method(PlayerInventory.class, "getItemInOffHand");
    private final Method handRaised = method(Player.class, "isHandRaised");
    private Method getAttribute, getValue;
    private final Object speed, entityReach, blockReach, scale, gravity, stepHeight, jumpStrength, waterEfficiency;
    /** Marks a cached block type whose traits also depend on the state of each block. */
    private static final int BY_STATE = 1 << 20;
    private final Method blockData = method(Block.class, "getBlockData");
    private final Class<?> waterlogged = type("org.bukkit.block.data.Waterlogged");
    private final Method isWaterlogged = method(waterlogged, "isWaterlogged");
    private final Class<?> levelled = type("org.bukkit.block.data.Levelled");
    private final Method level = method(levelled, "getLevel");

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
        jumpStrength = constant(attribute, "JUMP_STRENGTH", "GENERIC_JUMP_STRENGTH");
        waterEfficiency = constant(attribute, "WATER_MOVEMENT_EFFICIENCY", "GENERIC_WATER_MOVEMENT_EFFICIENCY");
    }

    Environment scan(Player player) {
        Environment env = new Environment();
        String mode = player.getGameMode().name();
        env.entityId = player.getEntityId();
        env.bypass = player.hasPermission("vigil.bypass");
        env.creative = mode.equals("CREATIVE");
        env.adventure = mode.equals("ADVENTURE");
        env.canFly = player.getAllowFlight();
        env.unmodelledOther = player.isInsideVehicle() || player.isFlying() || player.isDead() || player.isSleeping()
                || mode.equals("SPECTATOR") || is(riptiding, player);
        env.gliding = is(gliding, player);
        env.unmodelled = env.unmodelledOther || env.gliding;
        ItemStack chest = player.getInventory().getChestplate();
        env.wings = env.gliding || chest != null && chest.getType().name().equals("ELYTRA");
        env.rocket = env.gliding && (isRocket(player.getItemInHand()) || isRocket(offHand(player)));
        env.usingItem = is(handRaised, player) || player.isBlocking();
        ItemStack held = player.getItemInHand();
        env.spear = held != null && held.getType().name().endsWith("_SPEAR");

        int speedLevel = 0, jumpLevel = 0;
        for (PotionEffect effect : player.getActivePotionEffects()) {
            String name = effect.getType().getName();
            if (name.equals("LEVITATION")) {
                env.levitation = true;
            } else if (name.equals("SLOW_FALLING")) {
                env.slowFalling = true;
            } else if (name.equals("SPEED")) {
                speedLevel = effect.getAmplifier() + 1;
            } else if (name.equals("JUMP") || name.equals("JUMP_BOOST")) {
                jumpLevel = effect.getAmplifier() + 1;
            } else if (name.equals("DOLPHINS_GRACE")) {
                env.dolphin = true;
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
        env.jumpPower = value(player, jumpStrength, 0.42) + 0.1 * jumpLevel;
        env.waterEfficiency = waterEfficiency == null ? depthStrider(player) : value(player, waterEfficiency, 0);

        org.bukkit.Location at = player.getLocation();
        World world = player.getWorld();
        env.scan((x, y, z) -> traits(world, x, y, z), at.getX(), at.getY(), at.getZ());
        Entity vehicle = player.getVehicle();
        if (vehicle != null) {
            env.vehicle = vehicle.getEntityId();
            env.vehicleKind = kind(vehicle);
            org.bukkit.Location seat = vehicle.getLocation();
            env.scanVehicle((x, y, z) -> traits(world, x, y, z), seat.getX(), seat.getY(), seat.getZ());
        }
        return env;
    }

    /** Only what the driver's client moves, and what cannot fly by itself. */
    private static int kind(Entity vehicle) {
        String type = vehicle.getType().name();
        if (type.contains("BOAT") || type.contains("RAFT")) {
            return Environment.BOAT;
        }
        if (!type.contains("HORSE") && !type.contains("CAMEL") && !MOUNTS.contains(type) || !(vehicle instanceof LivingEntity)) {
            return Environment.NO_VEHICLE;
        }
        for (PotionEffect effect : ((LivingEntity) vehicle).getActivePotionEffects()) {
            String name = effect.getType().getName();
            if (name.equals("LEVITATION") || name.equals("SLOW_FALLING")) {
                return Environment.NO_VEHICLE;
            }
        }
        return Environment.MOUNT;
    }

    private static boolean isRocket(ItemStack item) {
        return item != null && item.getType().name().startsWith("FIREWORK");
    }

    private ItemStack offHand(Player player) {
        try {
            return offHand == null ? null : (ItemStack) offHand.invoke(player.getInventory());
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private int traits(World world, int x, int y, int z) {
        try {
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                return BlockTraits.OTHER;
            }
            Block block = world.getBlockAt(x, y, z);
            Integer known = traits.get(block.getType());
            if (known == null) {
                known = BlockTraits.of(block.getType().name());
                if ((known & BlockTraits.LIQUID) != 0 || waterlogged != null && waterlogged.isInstance(data(block))) {
                    known |= BY_STATE;
                }
                traits.put(block.getType(), known);
            }
            return (known & BY_STATE) == 0 ? known : withState(known & ~BY_STATE, block);
        } catch (RuntimeException otherRegion) {
            // Folia refuses reads across a region border. Unknown means solid, which disables strict checks.
            return BlockTraits.OTHER;
        }
    }

    /** Adds what only this block's state tells: a current, or water inside a solid block. */
    private int withState(int traits, Block block) {
        Object data = data(block);
        try {
            if (data == null) {
                // Before 1.13 the data value of a liquid is how far it has flowed.
                return block.getData() == 0 ? traits : traits | BlockTraits.FLOWING;
            }
            if (levelled.isInstance(data) && (traits & BlockTraits.LIQUID) != 0) {
                return (int) level.invoke(data) == 0 ? traits : traits | BlockTraits.FLOWING;
            }
            if (waterlogged.isInstance(data) && (boolean) isWaterlogged.invoke(data)) {
                return traits | BlockTraits.LIQUID;
            }
        } catch (ReflectiveOperationException e) {
            // Unknown state: allow for a current.
            return (traits & BlockTraits.LIQUID) != 0 ? traits | BlockTraits.FLOWING : traits;
        }
        return traits;
    }

    private Object data(Block block) {
        try {
            return blockData == null ? null : blockData.invoke(block);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static double depthStrider(Player player) {
        ItemStack boots = player.getInventory().getBoots();
        return boots == null ? 0 : Math.min(3, boots.getEnchantmentLevel(Enchantment.DEPTH_STRIDER)) / 3.0;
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
