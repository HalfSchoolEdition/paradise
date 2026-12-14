package com.yelf42.paradise.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.dimensions.settings.FogSettings;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

public final class RippleParticle extends TextureSheetParticle {

    private static final int LIFETIME = 25;
    private static final float INITIAL_SCALE = 4.0F;

    private static final double HEIGHT_AMPLITUDE = 0.5;
    private static final double HEIGHT_EXPONENT = 3.0;

    private static final double FADE_EXPONENT = 3.0;

    private static final Color4f FALLBACK_COLOR = new Color4f(1.0F, 1.0F, 1.0F, 1.0F);

    private final SpriteSet sprites;
    private final double startingHeight;
    private final float baseAlpha;

    private RippleParticle(ClientLevel level, double x, double y, double z, Color4f color, SpriteSet sprites) {
        super(level, x, y, z);

        this.startingHeight = y;
        this.sprites = sprites;

        this.rCol = color.r();
        this.gCol = color.g();
        this.bCol = color.b();
        this.baseAlpha = Mth.clamp(color.a(), 0.0F, 1.0F);

        this.lifetime = LIFETIME;

        setSpriteFromAge(sprites);
        scale(INITIAL_SCALE);
    }

    private static Color4f getRippleColor(ClientLevel level) {
        ParadiseDimensionSettings settings = ParadiseDimensionUtil.getSettings(level);

        if (settings == null) {
            return FALLBACK_COLOR;
        }

        VisualSettings visual = settings.visualSettings();

        return visual.fogSettings().map(FogSettings::color).orElse(visual.skySettings().skyColor());
    }

    @Override
    public void tick() {
        super.tick();

        setSpriteFromAge(sprites);

        double progress = (double) age / lifetime;

        this.y = startingHeight + (HEIGHT_AMPLITUDE * Math.sqrt(progress) * Math.pow(1.0 - progress, HEIGHT_EXPONENT));
    }

    @Override
    public void render(VertexConsumer buffer, Camera renderInfo, float partialTicks) {
        double progress = ((double) age + partialTicks) / lifetime;

        double fade = Mth.clamp(Math.pow(2.0 * progress - 1.0, FADE_EXPONENT), 0.0, 1.0);

        this.alpha = baseAlpha * (float) (1.0 - fade);

        Quaternionf rotation = new Quaternionf().rotateX((float) (-Math.PI / 2.0));

        renderRotatedQuad(buffer, renderInfo, rotation, partialTicks);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Factory implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Factory(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            // Digital Sky blocks send their own preset color with the particle
            // event, so adjacent blocks can produce differently tinted ripples.
            Color4f color = new Color4f(
                    Mth.clamp((float) xSpeed, 0.0F, 1.0F),
                    Mth.clamp((float) ySpeed, 0.0F, 1.0F),
                    Mth.clamp((float) zSpeed, 0.0F, 1.0F),
                    1.0F
            );
            return new RippleParticle(level, x, y, z, color, sprites);
        }
    }
}