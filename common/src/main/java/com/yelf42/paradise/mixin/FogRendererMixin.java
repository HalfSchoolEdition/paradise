package com.yelf42.paradise.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.dimensions.settings.FogSettings;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.WeatherSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.client.renderer.DigitalSkyPortalRenderer;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {

    @Shadow
    private static float fogRed;

    @Shadow
    private static float fogGreen;

    @Shadow
    private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void paradise$setupFogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance, float bossColorModifier, CallbackInfo ci) {
        if (paradise$hasVanillaEffectFog(camera)) return;

        ParadiseDimensionSettings dimensionSettings = ParadiseDimensionUtil.getSettings(level);
        VisualSettings visual = DigitalSkyPortalRenderer.activeSettings();
        if (visual == null) {
            if (dimensionSettings == null) return;
            visual = dimensionSettings.visualSettings();
        }

        FogType fluid = camera.getFluidInCamera();

        if (fluid == FogType.WATER) {
            int waterColor = visual.tintSettings().waterColor();

            paradise$setFogColor(
                    ((waterColor >> 16) & 0xFF) / 255.0F,
                    ((waterColor >> 8) & 0xFF) / 255.0F,
                    (waterColor & 0xFF) / 255.0F);
            return;
        }

        if (fluid != FogType.NONE) return;

        FogSettings fog = visual.fogSettings().orElse(null);
        if (fog == null) return;

        Color4f color = fog.color();

        paradise$setFogColor(color.r(), color.g(), color.b());
    }

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void paradise$setupFogDistances(Camera camera, FogRenderer.FogMode fogMode, float farPlaneDistance, boolean shouldCreateFog, float partialTick, CallbackInfo ci) {
        if (camera.getFluidInCamera() != FogType.NONE || paradise$hasVanillaEffectFog(camera)) return;

        ClientLevel level = paradise$getClientLevel(camera);
        if (level == null) return;

        ParadiseDimensionSettings dimensionSettings = ParadiseDimensionUtil.getSettings(level);
        VisualSettings visual = DigitalSkyPortalRenderer.activeSettings();
        if (visual == null) {
            if (dimensionSettings == null) return;
            visual = dimensionSettings.visualSettings();
        }

        FogSettings fog = visual.fogSettings().orElse(null);
        if (fog == null || farPlaneDistance <= 0.0F) return;

        float end = Math.min(fog.end(), farPlaneDistance);
        if (end <= 0.0F) return;

        float start = Mth.clamp(fog.start(), 0.0F, end);
        if (start >= end) {
            start = Math.max(0.0F, end - 0.01F);
        }

        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
    }

    @Unique
    private static void paradise$setFogColor(float red, float green, float blue) {
        fogRed = Mth.clamp(red, 0.0F, 1.0F);
        fogGreen = Mth.clamp(green, 0.0F, 1.0F);
        fogBlue = Mth.clamp(blue, 0.0F, 1.0F);

        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);

        RenderSystem.setShaderFogColor(fogRed, fogGreen, fogBlue, 1.0F);
    }

    @Unique
    private static ClientLevel paradise$getClientLevel(Camera camera) {
        Entity entity = camera.getEntity();
        if (entity.level() instanceof ClientLevel level) {
            return level;
        }
        return null;
    }

    @Unique
    private static boolean paradise$hasVanillaEffectFog(Camera camera) {
        Entity entity = camera.getEntity();
        return entity instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
    }
}
