package dev.vigil.fabric;

import dev.vigil.core.world.BlockTraits;
import dev.vigil.core.world.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads a player's surroundings into an {@link Environment}. */
final class PlayerScanner {
    private final Map<Block, Integer> traits = new ConcurrentHashMap<>();

    Environment scan(ServerPlayer player) {
        Environment env = new Environment();
        env.entityId = player.getId();
        env.creative = player.isCreative();
        env.adventure = !player.getAbilities().mayBuild;
        env.canFly = player.getAbilities().mayfly;
        env.unmodelled = player.isPassenger() || player.getAbilities().flying || player.isDeadOrDying()
                || player.isSleeping() || player.isSpectator() || player.isFallFlying() || player.isAutoSpinAttack();
        env.usingItem = player.isUsingItem();
        env.spear = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).getPath().endsWith("_spear");
        env.levitation = player.hasEffect(MobEffects.LEVITATION);
        env.slowFalling = player.hasEffect(MobEffects.SLOW_FALLING);
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        env.sprintSpeed = player.isSprinting() ? speed : speed * 1.3;
        env.entityReach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        env.blockReach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        env.scale = player.getAttributeValue(Attributes.SCALE);
        env.gravity = player.getAttributeValue(Attributes.GRAVITY);
        env.stepHeight = player.getAttributeValue(Attributes.STEP_HEIGHT);
        MobEffectInstance jumpBoost = player.getEffect(MobEffects.JUMP_BOOST);
        env.jumpPower = player.getAttributeValue(Attributes.JUMP_STRENGTH)
                + (jumpBoost == null ? 0 : 0.1 * (jumpBoost.getAmplifier() + 1));
        env.waterEfficiency = player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY);
        env.dolphin = player.hasEffect(MobEffects.DOLPHINS_GRACE);
        ServerLevel level = player.level();
        env.scan((x, y, z) -> level.hasChunk(x >> 4, z >> 4) ? traits(level.getBlockState(new BlockPos(x, y, z)))
                : BlockTraits.OTHER, player.getX(), player.getY(), player.getZ());
        return env;
    }

    private int traits(BlockState state) {
        int found = traits.computeIfAbsent(state.getBlock(),
                block -> BlockTraits.of(BuiltInRegistries.BLOCK.getKey(block).getPath()));
        FluidState fluid = state.getFluidState();
        return fluid.isEmpty() ? found : found | BlockTraits.LIQUID | (fluid.isSource() ? 0 : BlockTraits.FLOWING);
    }
}
