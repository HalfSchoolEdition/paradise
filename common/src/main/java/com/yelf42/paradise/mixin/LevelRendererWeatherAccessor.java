package com.yelf42.paradise.mixin;

import net.minecraft.client.renderer.LightTexture;

/** Invokes LevelRenderer's private precipitation pass during portal capture. */
public interface LevelRendererWeatherAccessor {
    void paradise$renderSnowAndRain(LightTexture lightTexture, float partialTick,
                                    double cameraX, double cameraY, double cameraZ);
}
