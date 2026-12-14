package com.yelf42.paradise;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.client.renderer.blockentity.DigitalSkyBlockEntityRenderer;
import com.yelf42.paradise.client.ParadiseClientDimensionData;
import com.yelf42.paradise.client.gui.screens.*;
import com.yelf42.paradise.client.particle.DigitalParticle;
import com.yelf42.paradise.client.particle.RippleParticle;
import com.yelf42.paradise.client.renderer.blockentity.*;
import com.yelf42.paradise.client.renderer.entity.*;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.dimensions.settings.FogSettings;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.registry.*;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.io.IOException;

public class ParadiseNeoforgeClient {
    @SubscribeEvent
    public static void registerBlocks(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_GRASS_BLOCK, RenderType.solid());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_GRASS_BARRIER, RenderType.solid());

            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_PILLAR, RenderType.solid());

            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_BULB, RenderType.translucent());

            ItemBlockRenderTypes.setRenderLayer(ModBlocks.EMERGENCY_EXIT, RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_UPLOADER, RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DATA_DOWNLOADER, RenderType.cutout());

            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_VOLUME, RenderType.solid());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_VOLUME_BARRIER, RenderType.solid());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_INTRUDER_DETECTOR, RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DIGITAL_ASPARAGUS, RenderType.cutout());

            ItemBlockRenderTypes.setRenderLayer(ModBlocks.WARNING_LIGHT, RenderType.translucent());

            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DATA_CORE, RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DATA_SERVER, RenderType.solid());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DATA_SHIELD, RenderType.solid());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.DATA_READER, RenderType.solid());
        });
    }

    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ParadiseClientDimensionData.clear();
    }

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        // Digital grass
        event.register((state, world, pos, tintIndex) -> world != null && pos != null ? BiomeColors.getAverageGrassColor(world, pos) : 0xB9E63D, ModBlocks.DIGITAL_GRASS_BLOCK, ModBlocks.DIGITAL_GRASS_BARRIER, ModBlocks.DIGITAL_GRASS_LAYER);

        // Digital sky
        event.register((state, world, pos, tintIndex) -> {
            if (tintIndex != 0 || world == null) {
                return 0xFFFFFF;
            }

            ClientLevel level = ParadiseDimensionUtil.getClientLevel(world);
            if (level == null) {
                return 0xFFFFFF;
            }

            ParadiseDimensionSettings settings = ParadiseDimensionUtil.getSettings(level);

            if (settings == null) {
                return 0xFFFFFF;
            }

            VisualSettings visual = settings.visualSettings();

            Color4f color = visual.fogSettings().map(FogSettings::color).orElse(visual.skySettings().skyColor());

            return Color4f.toRgb(color.darken());
        }, ModBlocks.DIGITAL_SKY);
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((state, i) -> 0xB9E63D, ModBlocks.DIGITAL_GRASS_BLOCK, ModBlocks.DIGITAL_GRASS_BARRIER, ModBlocks.DIGITAL_GRASS_LAYER);
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Block entity renderers
        event.registerBlockEntityRenderer(ModBlockEntities.DATA_CORE, DataCoreBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DATA_READER, DataReaderBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.EMERGENCY_EXIT, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/exit_symbol.png"), 1.5));
        event.registerBlockEntityRenderer(ModBlockEntities.DIGITAL_UPLOADER, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/upload_symbol.png"), 1.5));
        event.registerBlockEntityRenderer(ModBlockEntities.DATA_DOWNLOADER, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/download_symbol.png"), 2.0));
        event.registerBlockEntityRenderer(ModBlockEntities.DIGITAL_INTRUDER_DETECTOR, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/exclamation_symbol.png"), 0.5));
        event.registerBlockEntityRenderer(ModBlockEntities.DIGITAL_TRANSIT_RECORD, (context) -> new DigitalSymbolRenderer<>(context, Paradise.identifier("textures/entity/info_symbol.png"), 1.45));
        event.registerBlockEntityRenderer(ModBlockEntities.DIGITAL_WHITELISTER, DigitalWhitelisterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WARNING_LIGHT, WarningLightBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DIGITAL_SKY, DigitalSkyBlockEntityRenderer::new);

        // Entity renderers
        event.registerEntityRenderer(ModEntities.CRASH_BOLT, CrashBoltRenderer::new);
        event.registerEntityRenderer(ModEntities.DIGITAL_FISH, DigitalFishRenderer::new);
        event.registerEntityRenderer(ModEntities.DIGITAL_WATCHER, DigitalWatcherRenderer::new);
        event.registerEntityRenderer(ModEntities.DIGITAL_WATCHER_BEAM, DigitalWatcherBeamRenderer::new);
        event.registerEntityRenderer(ModEntities.DIGITAL_ARROW, DigitalArrowRenderer::new);

    }

    @SubscribeEvent
    public static void registerParticleFactories(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.RIPPLE, RippleParticle.Factory::new);
        event.registerSpriteSet(ModParticles.LASTING_BITS, DigitalParticle.LastingBitFactory::new);
        event.registerSpriteSet(ModParticles.ASCENDING_BITS, DigitalParticle.AscendingBitFactory::new);
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("hologram"), DefaultVertexFormat.NEW_ENTITY), ModRenderTypes::setHologramShader);

            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("shimmer"), DefaultVertexFormat.NEW_ENTITY), ModRenderTypes::setShimmerShader);

            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("watcher"), DefaultVertexFormat.NEW_ENTITY), ModRenderTypes::setWatcherShader);

            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("unshaded_color"), DefaultVertexFormat.NEW_ENTITY), ModRenderTypes::setUnshadedColorShader);

            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("digital_teleport"), DefaultVertexFormat.NEW_ENTITY), ModRenderTypes::setDigitalTeleportShader);

            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("pixelize"), DefaultVertexFormat.NEW_ENTITY), ModRenderTypes::setPixelizeShader);

            event.registerShader(new ShaderInstance(event.getResourceProvider(), Paradise.identifier("digital_sky_portal"), DefaultVertexFormat.POSITION), ModRenderTypes::setDigitalSkyPortalShader);
        } catch (IOException e) {
            throw new RuntimeException("Failed to register Paradise shaders", e);
        }
    }

    // Custom S2C payload handlers
    public static class ClientPayloadHandler {
        // Transit log
        public static void handleOpenTransitLog(ModPackets.OpenTransitLogPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new TransitLogScreen(payload.dimensionId(), payload.transitLog())));
        }

        // Whitelist
        public static void handleOpenWhitelist(ModPackets.OpenWhitelistPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new WhitelistScreen(payload.dimensionId(), payload.active(), payload.history(), payload.pos())));
        }

        // Initial dimension synchronization
        public static void handleSyncDimensions(ModPackets.SyncParadiseDimensionsPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> ParadiseClientDimensionData.replace(payload.dimensions()));
        }

        // Dimension update
        public static void handleUpdateDimension(ModPackets.UpdateParadiseDimensionPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> {
                ParadiseClientDimensionData.update(payload.dimensionId(), payload.settings());

                Minecraft client = Minecraft.getInstance();
                ClientLevel level = client.level;

                if (level != null && level.dimension().location().equals(payload.dimensionId())) {
                    client.levelRenderer.allChanged();
                }
            });
        }

        // Dimension removal
        public static void handleRemoveDimension(ModPackets.RemoveParadiseDimensionPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> ParadiseClientDimensionData.remove(payload.dimensionId()));
        }

        // Visual settings screens
        public static void handleOpenTintSettings(ModPackets.OpenTintSettingsPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new TintSettingsScreen(payload.settings(), payload.defaultSettings(), updatedSettings -> PacketDistributor.sendToServer(new ModPackets.SetDimensionVisualSettingsPayload(payload.dimensionId(), updatedSettings)))));
        }

        public static void handleOpenFogSettings(ModPackets.OpenFogSettingsPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new FogSettingsScreen(payload.settings(), payload.defaultSettings(), updatedSettings -> PacketDistributor.sendToServer(new ModPackets.SetDimensionVisualSettingsPayload(payload.dimensionId(), updatedSettings)))));
        }

        public static void handleOpenSkySettings(ModPackets.OpenSkySettingsPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new SkySettingsScreen(payload.settings(), payload.defaultSettings(), updatedSettings -> PacketDistributor.sendToServer(new ModPackets.SetDimensionVisualSettingsPayload(payload.dimensionId(), updatedSettings)))));
        }

        public static void handleOpenDigitalSkyBlockSettings(ModPackets.OpenDigitalSkyBlockSettingsPayload payload, IPayloadContext context) {\n            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new SkySettingsScreen(payload.settings(), payload.defaultSettings(), updated -> PacketDistributor.sendToServer(new ModPackets.SetDigitalSkyBlockSettingsPayload(payload.pos(), updated)))));\n        }\n\n        public static void handleOpenWeatherSettings(ModPackets.OpenWeatherSettingsPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> Minecraft.getInstance().setScreen(new WeatherSettingsScreen(payload.settings(), payload.defaultSettings(), updatedSettings -> PacketDistributor.sendToServer(new ModPackets.SetDimensionVisualSettingsPayload(payload.dimensionId(), updatedSettings)))));
        }

    }
}
