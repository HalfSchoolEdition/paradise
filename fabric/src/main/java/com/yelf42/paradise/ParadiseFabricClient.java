package com.yelf42.paradise;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.client.renderer.blockentity.DigitalSkyBlockEntityRenderer;
import com.yelf42.paradise.client.gui.screens.*;
import com.yelf42.paradise.client.particle.DigitalParticle;
import com.yelf42.paradise.client.particle.RippleParticle;
import com.yelf42.paradise.client.renderer.blockentity.*;
import com.yelf42.paradise.client.renderer.entity.*;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.dimensions.settings.FogSettings;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.network.FabricClientDimensionNetworking;
import com.yelf42.paradise.registry.*;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class ParadiseFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {

        // Shaders
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(
                    Paradise.identifier("hologram"),
                    DefaultVertexFormat.NEW_ENTITY,
                    ModRenderTypes::setHologramShader
            );

            context.register(
                    Paradise.identifier("shimmer"),
                    DefaultVertexFormat.NEW_ENTITY,
                    ModRenderTypes::setShimmerShader
            );

            context.register(
                    Paradise.identifier("watcher"),
                    DefaultVertexFormat.NEW_ENTITY,
                    ModRenderTypes::setWatcherShader
            );

            context.register(
                    Paradise.identifier("unshaded_color"),
                    DefaultVertexFormat.NEW_ENTITY,
                    ModRenderTypes::setUnshadedColorShader
            );

            context.register(
                    Paradise.identifier("digital_teleport"),
                    DefaultVertexFormat.NEW_ENTITY,
                    ModRenderTypes::setDigitalTeleportShader
            );

            context.register(
                    Paradise.identifier("pixelize"),
                    DefaultVertexFormat.NEW_ENTITY,
                    ModRenderTypes::setPixelizeShader
            );

            context.register(
                    Paradise.identifier("digital_sky_portal"),
                    DefaultVertexFormat.POSITION,
                    ModRenderTypes::setDigitalSkyPortalShader
            );
        });

        // Blocks
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_GRASS_BLOCK, RenderType.solid());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_GRASS_BARRIER, RenderType.solid());

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_PILLAR, RenderType.solid());

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_BULB, RenderType.translucent());

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.EMERGENCY_EXIT, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_UPLOADER, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DATA_DOWNLOADER, RenderType.cutout());

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_VOLUME, RenderType.solid());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_VOLUME_BARRIER, RenderType.solid());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_INTRUDER_DETECTOR, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DIGITAL_ASPARAGUS, RenderType.cutout());

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.WARNING_LIGHT, RenderType.translucent());

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DATA_CORE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DATA_SERVER, RenderType.solid());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DATA_SHIELD, RenderType.solid());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.DATA_READER, RenderType.solid());

        ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) ->
                world != null && pos != null
                        ? BiomeColors.getAverageGrassColor(world, pos)
                        : 0xB9E63D, ModBlocks.DIGITAL_GRASS_BLOCK, ModBlocks.DIGITAL_GRASS_BARRIER, ModBlocks.DIGITAL_GRASS_LAYER
        );

        ColorProviderRegistry.BLOCK.register(
                (state, world, pos, tintIndex) -> {
                    if (tintIndex != 0 || world == null) return 0xFFFFFF;

                    ClientLevel level = ParadiseDimensionUtil.getClientLevel(world);
                    if (level == null) return 0xFFFFFF;

                    ParadiseDimensionSettings settings = ParadiseDimensionUtil.getSettings(level);
                    if (settings == null) return 0xFFFFFF;

                    VisualSettings visual = settings.visualSettings();
                    Color4f color = visual.fogSettings()
                            .map(FogSettings::color)
                            .orElse(visual.skySettings().skyColor());

                    return Color4f.toRgb(color.darken());
                },
                ModBlocks.DIGITAL_SKY
        );

        ColorProviderRegistry.ITEM.register((stack, tintIndex) ->
                        0xB9E63D,
                ModBlocks.DIGITAL_GRASS_BLOCK.asItem(), ModBlocks.DIGITAL_GRASS_BARRIER.asItem(), ModBlocks.DIGITAL_GRASS_LAYER.asItem()
        );

        // Block Entities
        BlockEntityRenderers.register(ModBlockEntities.DATA_CORE, DataCoreBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DATA_READER, DataReaderBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.EMERGENCY_EXIT, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/exit_symbol.png"), 1.5));
        BlockEntityRenderers.register(ModBlockEntities.DIGITAL_UPLOADER, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/upload_symbol.png"), 1.5));
        BlockEntityRenderers.register(ModBlockEntities.DATA_DOWNLOADER, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/download_symbol.png"), 2.0));
        BlockEntityRenderers.register(ModBlockEntities.DIGITAL_INTRUDER_DETECTOR, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/exclamation_symbol.png"), 0.5));
        BlockEntityRenderers.register(ModBlockEntities.DIGITAL_TRANSIT_RECORD, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/info_symbol.png"), 1.45));
        BlockEntityRenderers.register(ModBlockEntities.DIGITAL_WHITELISTER, DigitalWhitelisterRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.WARNING_LIGHT, WarningLightBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DIGITAL_SKY, DigitalSkyBlockEntityRenderer::new);

        // Entities
        EntityRendererRegistry.register(ModEntities.CRASH_BOLT, CrashBoltRenderer::new);
        EntityRendererRegistry.register(ModEntities.DIGITAL_FISH, DigitalFishRenderer::new);
        EntityRendererRegistry.register(ModEntities.DIGITAL_WATCHER, DigitalWatcherRenderer::new);
        EntityRendererRegistry.register(ModEntities.DIGITAL_WATCHER_BEAM, DigitalWatcherBeamRenderer::new);
        EntityRendererRegistry.register(ModEntities.DIGITAL_ARROW, DigitalArrowRenderer::new);

        // Particles
        ParticleFactoryRegistry.getInstance().register(ModParticles.RIPPLE, RippleParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(ModParticles.BITS, DigitalParticle.BitFactory::new);
        ParticleFactoryRegistry.getInstance().register(ModParticles.LASTING_BITS, DigitalParticle.LastingBitFactory::new);
        ParticleFactoryRegistry.getInstance().register(ModParticles.ASCENDING_BITS, DigitalParticle.AscendingBitFactory::new);

        // Packets
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenTransitLogPayload.ID, (payload, context) -> {
            ResourceLocation dimId = payload.dimensionId();
            List<String> transitLog = payload.transitLog();

            context.client().execute(() -> {
                Minecraft.getInstance().setScreen(new TransitLogScreen(
                        dimId,
                        transitLog
                ));
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenWhitelistPayload.ID, (payload, context) -> {
            ResourceLocation dimId = payload.dimensionId();
            Map<String, Long> active = payload.active();
            Set<String> history = payload.history();
            BlockPos pos = payload.pos();
            context.client().execute(() -> {
                Minecraft.getInstance().setScreen(new WhitelistScreen(
                        dimId,
                        active,
                        history,
                        pos
                ));
            });
        });

        FabricClientDimensionNetworking.register();

        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenDigitalSkyBlockSettingsPayload.ID, (payload, context) ->\n                context.client().execute(() -> Minecraft.getInstance().setScreen(new SkySettingsScreen(\n                        payload.settings(), payload.defaultSettings(),\n                        updated -> ClientPlayNetworking.send(new ModPackets.SetDigitalSkyBlockSettingsPayload(payload.pos(), updated))\n                )))\n        );\n\n        // VisualSettings editing screens

        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenTintSettingsPayload.ID, (payload, context) ->
                context.client().execute(() -> Minecraft.getInstance().setScreen(new TintSettingsScreen(
                        payload.settings(),
                        payload.defaultSettings(),
                        updatedSettings -> ClientPlayNetworking.send(
                                new ModPackets.SetDimensionVisualSettingsPayload(
                                        payload.dimensionId(),
                                        updatedSettings
                                )
                        )
                )))
        );

        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenFogSettingsPayload.ID, (payload, context) ->
                context.client().execute(() -> Minecraft.getInstance().setScreen(new FogSettingsScreen(
                        payload.settings(),
                        payload.defaultSettings(),
                        updatedSettings -> ClientPlayNetworking.send(
                                new ModPackets.SetDimensionVisualSettingsPayload(
                                        payload.dimensionId(),
                                        updatedSettings
                                )
                        )
                )))
        );

        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenSkySettingsPayload.ID, (payload, context) ->
                context.client().execute(() -> Minecraft.getInstance().setScreen(new SkySettingsScreen(
                        payload.settings(),
                        payload.defaultSettings(),
                        updatedSettings -> ClientPlayNetworking.send(
                                new ModPackets.SetDimensionVisualSettingsPayload(
                                        payload.dimensionId(),
                                        updatedSettings
                                )
                        )
                )))
        );

        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenWeatherSettingsPayload.ID, (payload, context) ->
                context.client().execute(() -> Minecraft.getInstance().setScreen(new WeatherSettingsScreen(
                        payload.settings(),
                        payload.defaultSettings(),
                        updatedSettings -> ClientPlayNetworking.send(
                                new ModPackets.SetDimensionVisualSettingsPayload(
                                        payload.dimensionId(),
                                        updatedSettings
                                )
                        )
                )))
        );

    }

}
