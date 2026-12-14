package com.yelf42.paradise.mixin;

import com.yelf42.paradise.blocks.DigitalSkyBlock;
import com.yelf42.paradise.registry.ModBlocks;
import com.yelf42.paradise.registry.ModParticles;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
    public abstract BlockState getBlockStateOn();

    @Inject(method = "baseTick", at = @At("HEAD"))
    public void walkOnDigitalBarrier(CallbackInfo ci) {
        // Walk ripples are purely visual and must be created on the client,
        // where each Digital Sky block's synchronized block entity is available.
        if (!level.isClientSide || !ParadiseDimensionUtil.isParadiseDimension(level)) return;

        long i = level.getGameTime() % 2;
        if (i == 0) return;

        if (moveDist == walkDistO || !onGround) return;

        BlockState groundState = getBlockStateOn();
        if (!groundState.is(ModBlocks.DIGITAL_BARRIER) && !groundState.is(ModBlocks.DIGITAL_SKY)) return;

        Entity entity = (Entity) (Object) this;
        BlockPos groundPos = entity.getOnPos();
        Color4f rippleColor = DigitalSkyBlock.getRippleColor(level, groundPos);

        level.addParticle(
                ColorParticleOption.create(ModParticles.RIPPLE,
                        rippleColor.r(), rippleColor.g(), rippleColor.b()),
                position.x() + (level.random.nextDouble() - 0.5) * 0.5,
                groundPos.getY() + 1.01,
                position.z() + (level.random.nextDouble() - 0.5) * 0.5,
                0.0, 0.0, 0.0
        );
    }

}
