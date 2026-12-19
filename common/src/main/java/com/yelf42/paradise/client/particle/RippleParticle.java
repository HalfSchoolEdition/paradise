package com.yelf42.paradise.client.particle;

import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.dimensions.settings.FogSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.registry.ModParticles;
import com.yelf42.paradise.util.ParadiseDimensionUtil;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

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

    public static void spawnSkyRippleAt(Level level, BlockPos blockPos, Vec3 pos) {
        if (!level.isClientSide || !ParadiseDimensionUtil.isParadiseDimension(level)) return;

        Color4f rippleColor = FALLBACK_COLOR;
        VisualSettings visualSettings = ParadiseVisualSettingsManager.getVisualSettings(level, blockPos);
        if (visualSettings != null) {
            rippleColor = visualSettings.fogSettings().map(FogSettings::color).orElse(visualSettings.skySettings().skyColor());
        }

        level.addParticle(
                ColorParticleOption.create(ModParticles.RIPPLE, rippleColor.r(), rippleColor.g(), rippleColor.b()),
                pos.x + (level.random.nextDouble() - 0.5) * 0.5,
                blockPos.getY() + 1.01,
                pos.z + (level.random.nextDouble() - 0.5) * 0.5,
                0.0, 0.0, 0.0
        );
    }

    public static final class Factory implements ParticleProvider<ColorParticleOption> {
        private final SpriteSet sprites;

        public Factory(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(ColorParticleOption options, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            Color4f color = new Color4f(options.getRed(), options.getGreen(), options.getBlue(), options.getAlpha());
            return new RippleParticle(level, x, y, z, color, sprites);
        }
    }
}