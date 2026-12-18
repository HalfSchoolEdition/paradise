package com.yelf42.paradise.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.yelf42.paradise.client.particle.RippleParticle;
import com.yelf42.paradise.registry.ModBlocks;
import com.yelf42.paradise.util.ParadiseDimensionUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Shadow
    private boolean onGround;
    @Shadow
    private Vec3 position;
    @Shadow
    private Level level;
    @Shadow
    public float moveDist;
    @Shadow
    public float walkDistO;

    @Shadow
    public abstract BlockPos getOnPos();
    @Shadow
    public abstract BlockState getBlockStateOn();

    @Inject(method = "baseTick", at = @At("HEAD"))
    public void walkOnDigitalBarrier(CallbackInfo ci) {
        if (!level.isClientSide || !ParadiseDimensionUtil.isParadiseDimension(level)) return;

        long i = level.getGameTime() % 2;
        if (i == 0) return;

        if (!onGround || moveDist == walkDistO) return;
        if (!getBlockStateOn().is(ModBlocks.DIGITAL_BARRIER) && !getBlockStateOn().is(ModBlocks.DIGITAL_SKY)) return;

        BlockPos blockPos = getOnPos();
        RippleParticle.spawnSkyRippleAt(level, blockPos, position);
    }

}
