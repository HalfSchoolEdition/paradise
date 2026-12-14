package com.yelf42.paradise;


import com.yelf42.paradise.blocks.DigitalWhitelistControllerBlockEntity;\nimport com.yelf42.paradise.blocks.DigitalSkyBlockEntity;\nimport com.mojang.serialization.JsonOps;\nimport net.minecraft.nbt.NbtOps;
import com.yelf42.paradise.dimensions.IntrudersSavedData;
import com.yelf42.paradise.dimensions.WhitelistsSavedData;
import com.yelf42.paradise.entities.DigitalFish;
import com.yelf42.paradise.network.NeoForgeDimensionNetworking;
import com.yelf42.paradise.platform.NeoForgePlatformHelper;
import com.yelf42.paradise.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static net.neoforged.fml.loading.FMLEnvironment.dist;

@Mod(Paradise.MOD_ID)
public class ParadiseNeoforge {

    public static IEventBus eventBus;

    public ParadiseNeoforge(IEventBus eventBus, Dist dist) {

        ParadiseNeoforge.eventBus = eventBus;

        NeoForgePlatformHelper.register(eventBus);

        bind(Registries.CHUNK_GENERATOR, ModChunkGenerators::register);

        bind(Registries.STRUCTURE_PLACEMENT, ModStructurePlacementTypes::register);

        bind(Registries.PARTICLE_TYPE, ModParticles::register);

        bind(Registries.BLOCK, ModBlocks::registerBlocks);
        bind(Registries.ITEM, ModBlocks::registerItems);

        bind(Registries.BLOCK_ENTITY_TYPE, ModBlockEntities::register);

        bind(Registries.ITEM, ModItems::registerItems);
        bind(Registries.CREATIVE_MODE_TAB, ModItems::registerTabs);
        bind(Registries.RECIPE_SERIALIZER, ModItems::registerRecipes);

        bind(Registries.DATA_COMPONENT_TYPE, ModComponents::register);

        bind(Registries.ENTITY_TYPE, ModEntities::register);
        eventBus.addListener(this::registerEntityAttributes);

        ModEffects.init();

        eventBus.addListener(this::setupDispenserBehaviors);
        NeoForge.EVENT_BUS.addListener(this::unlockRecipes);
        
        if (dist.isClient()) {
            eventBus.addListener(ParadiseNeoforgeClient::registerBlocks);
            eventBus.addListener(ParadiseNeoforgeClient::registerBlockColors);
            eventBus.addListener(ParadiseNeoforgeClient::registerItemColors);
            eventBus.addListener(ParadiseNeoforgeClient::registerEntityRenderers);
            eventBus.addListener(ParadiseNeoforgeClient::registerParticleFactories);
            eventBus.addListener(ParadiseNeoforgeClient::registerShaders);

            NeoForge.EVENT_BUS.addListener(ParadiseNeoforgeClient::onClientLogout);
        }
        eventBus.addListener(this::registerPayloadHandlersS2C);
        eventBus.addListener(this::registerPayloadHandlersC2S);

        NeoForgeDimensionNetworking.registerServer();

        NeoForge.EVENT_BUS.addListener(this::registerCommands);

        Paradise.init();

    }

    public static <T> void bind(ResourceKey<Registry<T>> registry, Consumer<BiConsumer<T, ResourceLocation>> source) {
        eventBus.addListener((Consumer<RegisterEvent>) event -> {
            if (registry.equals(event.getRegistryKey())) {
                source.accept((t, rl) -> event.register(registry, rl, () -> t));
            }
        });
    }

    public void setupDispenserBehaviors(FMLCommonSetupEvent event) {
        event.enqueueWork(ModDispenserBehaviours::registerDispenserBehavior);
    }

    public void unlockRecipes(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        List<RecipeHolder<?>> recipes = player.server
                .getRecipeManager()
                .getRecipes()
                .stream()
                .filter(recipe -> recipe.id().getNamespace().equals(Paradise.MOD_ID))
                .toList();

        player.awardRecipes(recipes);
    }

    private void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.DIGITAL_FISH, DigitalFish.createAttributes().build());
    }

    public void registerCommands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection());
    }

    public void registerPayloadHandlersS2C(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(Paradise.MOD_ID);

        // Screens
        registrar.playToClient(
                ModPackets.OpenTransitLogPayload.ID,
                ModPackets.OpenTransitLogPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleOpenTransitLog)
        );

        registrar.playToClient(
                ModPackets.OpenWhitelistPayload.ID,
                ModPackets.OpenWhitelistPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleOpenWhitelist)
        );

        // Dimension synchronization
        registrar.playToClient(
                ModPackets.SyncParadiseDimensionsPayload.ID,
                ModPackets.SyncParadiseDimensionsPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleSyncDimensions)
        );

        registrar.playToClient(
                ModPackets.UpdateParadiseDimensionPayload.ID,
                ModPackets.UpdateParadiseDimensionPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleUpdateDimension)
        );

        registrar.playToClient(
                ModPackets.RemoveParadiseDimensionPayload.ID,
                ModPackets.RemoveParadiseDimensionPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleRemoveDimension)
        );

        // Visual settings screens
        registrar.playToClient(
                ModPackets.OpenTintSettingsPayload.ID,
                ModPackets.OpenTintSettingsPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleOpenTintSettings)
        );

        registrar.playToClient(
                ModPackets.OpenFogSettingsPayload.ID,
                ModPackets.OpenFogSettingsPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleOpenFogSettings)
        );

        registrar.playToClient(
                ModPackets.OpenSkySettingsPayload.ID,
                ModPackets.OpenSkySettingsPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleOpenSkySettings)
        );

        registrar.playToClient(
                ModPackets.OpenWeatherSettingsPayload.ID,
                ModPackets.OpenWeatherSettingsPayload.CODEC,
                clientOnly(() -> ParadiseNeoforgeClient.ClientPayloadHandler::handleOpenWeatherSettings)
        );
    }
    public void registerPayloadHandlersC2S(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(Paradise.MOD_ID);

        registrar.playToServer(
                ModPackets.MutateWhitelistPayload.ID,
                ModPackets.MutateWhitelistPayload.CODEC,
                ServerPayloadHandler::handleMutateWhitelist
        );

        registrar.playToServer(
                ModPackets.CloseWhitelistPayload.ID,
                ModPackets.CloseWhitelistPayload.CODEC,
                ServerPayloadHandler::handleCloseWhitelist
        );

        registrar.playToServer(
                ModPackets.SetDimensionVisualSettingsPayload.ID,
                ModPackets.SetDimensionVisualSettingsPayload.CODEC,
                NeoForgeDimensionNetworking::handleVisualSettingsUpdate
        );
    }
    private static <T extends CustomPacketPayload> IPayloadHandler<T> clientOnly(
            java.util.function.Supplier<IPayloadHandler<T>> supplier) {
        return (payload, context) -> {
            if (dist.isClient()) {
                supplier.get().handle(payload, context);
            }
        };
    }

    public static class ServerPayloadHandler {
        public static void handleDigitalSkyBlockSettings(ModPackets.SetDigitalSkyBlockSettingsPayload payload, IPayloadContext context) {\n            if (!(context.player() instanceof ServerPlayer player)) return;\n            context.enqueueWork(() -> {\n                BlockPos pos = payload.pos();\n                if (player.serverLevel().isOutsideBuildHeight(pos) || player.distanceToSqr(pos.getCenter()) > 64.0) return;\n                if (!player.isCreative() && !player.mayBuild()) return;\n                if (!com.yelf42.paradise.dimensions.settings.VisualSettings.CODEC.encodeStart(NbtOps.INSTANCE, payload.settings()).result().isPresent()) return;\n                if (player.serverLevel().getBlockEntity(pos) instanceof DigitalSkyBlockEntity sky) sky.setVisualSettings(payload.settings());\n            });\n        }\n\n        public static void handleMutateWhitelist(ModPackets.MutateWhitelistPayload payload, IPayloadContext context) {
            ResourceLocation dimId = payload.dimensionId();
            ModPackets.MutateWhitelistPayload.Action mutation = payload.action();
            String playerName = payload.playerName();

            context.enqueueWork(() -> {
                MinecraftServer server = context.player().getServer();
                WhitelistsSavedData whitelistsSavedData = WhitelistsSavedData.getOrCreate(server.overworld());
                switch (mutation) {
                    case ADD:
                        whitelistsSavedData.addPlayer(dimId, playerName);
                        removeIntruderIfPresent(server, dimId, playerName);
                        break;
                    case REMOVE:
                        whitelistsSavedData.removePlayer(dimId, playerName);
                        if (whitelistsSavedData.getActive(dimId).isEmpty()) {
                            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
                            if (level == null) return;
                            IntrudersSavedData intruders = IntrudersSavedData.getOrCreate(level);
                            intruders.clear();
                        }
                        break;
                    case FLIP:
                        if (whitelistsSavedData.flipPlayer(dimId, playerName)) {
                            removeIntruderIfPresent(server, dimId, playerName);
                        }
                        break;
                    default:
                        Paradise.LOGGER.warn("Illegal MutateWhitelist Action");
                }
            });
        }

        public static void handleCloseWhitelist(ModPackets.CloseWhitelistPayload payload, IPayloadContext context) {
            BlockPos pos = payload.pos();

            context.enqueueWork(() -> {
                BlockEntity blockEntity = context.player().level().getBlockEntity(pos);
                if (blockEntity instanceof DigitalWhitelistControllerBlockEntity controller) {
                    controller.setAllowedPlayerEditor(null);
                }
            });
        }

        private static void removeIntruderIfPresent(MinecraftServer server, ResourceLocation dimId, String playerName) {
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
            if (level == null) return;
            IntrudersSavedData intruders = IntrudersSavedData.getOrCreate(level);
            server.getPlayerList().getPlayers().stream()
                    .filter(p -> p.getName().getString().equals(playerName))
                    .findFirst()
                    .ifPresent(p -> intruders.remove(p.getUUID()));
        }
    }
}