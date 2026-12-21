package com.yelf42.paradise.mixin;

import com.yelf42.paradise.client.renderer.WeatherObstructionTexture;
import com.yelf42.paradise.blocks.DigitalSkyBlock;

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
        BlockState oldState = cir.getReturnValue();
        if (oldState == null) return;

        // The obstruction texture stores only a binary occupancy bit and the
        // set of Digital Sky source positions. Ignore changes that cannot alter
        // either, such as light-level or other block-state property updates.
        boolean oldOccupied = oldState.blocksMotion() || !oldState.getFluidState().isEmpty();
        boolean newOccupied = state.blocksMotion() || !state.getFluidState().isEmpty();
        boolean oldSkySource = oldState.getBlock() instanceof DigitalSkyBlock;
        boolean newSkySource = state.getBlock() instanceof DigitalSkyBlock;

        if (oldOccupied != newOccupied || oldSkySource != newSkySource) {
            WeatherObstructionTexture.markChunkDirty(((LevelChunk) (Object) this).getPos().toLong());
        }
    }
}
