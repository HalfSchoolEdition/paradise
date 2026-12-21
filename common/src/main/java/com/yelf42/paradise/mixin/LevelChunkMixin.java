package com.yelf42.paradise.mixin;

import com.yelf42.paradise.client.renderer.WeatherObstructionTexture;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
    @Inject(
            method = "setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN")
    )
    private void paradise$markWeatherObstructionDirty(BlockPos pos, BlockState state, boolean moved,
                                                       CallbackInfoReturnable<BlockState> cir) {
        if (cir.getReturnValue() != null) {
            WeatherObstructionTexture.markChunkDirty(((LevelChunk) (Object) this).getPos().toLong());
        }
    }
}
