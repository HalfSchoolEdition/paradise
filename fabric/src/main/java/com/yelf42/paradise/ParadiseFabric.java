package com.yelf42.paradise;

import com.yelf42.paradise.blocks.DigitalWhitelistControllerBlockEntity;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.NbtOps;
import com.yelf42.paradise.dimensions.IntrudersSavedData;
import com.yelf42.paradise.dimensions.WhitelistsSavedData;
import com.yelf42.paradise.entities.DigitalFish;
import com.yelf42.paradise.network.FabricDimensionNetworking;
import com.yelf42.paradise.registry.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class ParadiseFabric implements ModInitializer {

    @Override
    public void onInitialize() {

        bind(BuiltInRegistries.CHUNK_GENERATOR, ModChunkGenerators::register);

        bind(BuiltInRegistries.STRUCTURE_PLACEMENT, ModStructurePlacementTypes::register);

        bind(BuiltInRegistries.PARTICLE_TYPE, ModParticles::register);

        bind(BuiltInRegistries.BLOCK, ModBlocks::registerBlocks);
        bind(BuiltInRegistries.ITEM, ModBlocks::registerItems);

        bind(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModBlockEntities::register);

        bind(BuiltInRegistries.ITEM, ModItems::registerItems);
        bind(BuiltInRegistries.CREATIVE_MODE_TAB, ModItems::registerTabs);
        bind(BuiltInRegistries.RECIPE_SERIALIZER, ModItems::registerRecipes);

        bind(BuiltInRegistries.DATA_COMPONENT_TYPE, ModComponents::register);

        bind(BuiltInRegistries.ENTITY_TYPE, ModEntities::register);
        registerEntityAttributes();

        ModEffects.init();

        ModDispenserBehaviours.registerDispenserBehavior();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            List<RecipeHolder<?>> recipes = server.getRecipeManager()
                    .getRecipes()
                    .stream()
                    .filter(recipe -> recipe.id().getNamespace().equals(Paradise.MOD_ID))
                    .toList();
            player.awardRecipes(recipes);
        });

        PayloadTypeRegistry.playS2C().register(ModPackets.OpenTransitLogPayload.ID, ModPackets.OpenTransitLogPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(ModPackets.OpenWhitelistPayload.ID, ModPackets.OpenWhitelistPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.MutateWhitelistPayload.ID, ModPackets.MutateWhitelistPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.CloseWhitelistPayload.ID, ModPackets.CloseWhitelistPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(ModPackets.SyncParadiseDimensionsPayload.ID, ModPackets.SyncParadiseDimensionsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModPackets.UpdateParadiseDimensionPayload.ID, ModPackets.UpdateParadiseDimensionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModPackets.RemoveParadiseDimensionPayload.ID, ModPackets.RemoveParadiseDimensionPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(ModPackets.SetDimensionVisualSettingsPayload.ID, ModPackets.SetDimensionVisualSettingsPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(ModPackets.OpenTintSettingsPayload.ID, ModPackets.OpenTintSettingsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModPackets.OpenFogSettingsPayload.ID, ModPackets.OpenFogSettingsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModPackets.OpenSkySettingsPayload.ID, ModPackets.OpenSkySettingsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModPackets.OpenWeatherSettingsPayload.ID, ModPackets.OpenWeatherSettingsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ModPackets.OpenDigitalSkyBlockSettingsPayload.ID, ModPackets.OpenDigitalSkyBlockSettingsPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ModPackets.SetDigitalSkyBlockSettingsPayload.ID, ModPackets.SetDigitalSkyBlockSettingsPayload.CODEC);

        registerC2SPackets();

        FabricDimensionNetworking.registerServer();

        if (FabricLoader.getInstance().isModLoaded("fabric-command-api-v2")) {
            CommandRegistrationCallback.EVENT.register(ModCommands::register);
        }

        Paradise.init();
    }

    public static <T> void bind(Registry<T> registry, Consumer<BiConsumer<T, ResourceLocation>> source) {
        source.accept((t, rl) -> Registry.register(registry, rl, t));
    }

    private void registerEntityAttributes() {
        FabricDefaultAttributeRegistry.register(ModEntities.DIGITAL_FISH, DigitalFish.createAttributes());
    }

    private void registerC2SPackets() {\n        ServerPlayNetworking.registerGlobalReceiver(ModPackets.SetDigitalSkyBlockSettingsPayload.ID, (payload, context) -> context.server().execute(() -> {\n            ServerPlayer player = context.player();\n            BlockPos pos = payload.pos();\n            if (player.serverLevel().isOutsideBuildHeight(pos) || player.distanceToSqr(pos.getCenter()) > 64.0) return;\n            if (!player.isCreative() && !player.mayBuild()) return;\n            if (!com.yelf42.paradise.dimensions.settings.VisualSettings.CODEC.encodeStart(NbtOps.INSTANCE, payload.settings()).result().isPresent()) return;\n            if (player.serverLevel().getBlockEntity(pos) instanceof DigitalSkyBlockEntity sky) sky.setVisualSettings(payload.settings());\n        }));\n
        ServerPlayNetworking.registerGlobalReceiver(ModPackets.MutateWhitelistPayload.ID, (payload, context) -> {
            ResourceLocation dimId = payload.dimensionId();
            ModPackets.MutateWhitelistPayload.Action mutation = payload.action();
            String playerName = payload.playerName();
            context.server().execute(() -> {
                WhitelistsSavedData whitelistsSavedData = WhitelistsSavedData.getOrCreate(context.server().overworld());
                switch(mutation) {
                    case ADD:
                        whitelistsSavedData.addPlayer(dimId, playerName);
                        removeIntruderIfPresent(context.server(), dimId, playerName);
                        break;
                    case REMOVE:
                        whitelistsSavedData.removePlayer(dimId, playerName);
                        if (whitelistsSavedData.getActive(dimId).isEmpty()) {
                            ServerLevel level = context.server().getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
                            if (level == null) return;
                            IntrudersSavedData intruders = IntrudersSavedData.getOrCreate(level);
                            intruders.clear();
                        }
                        break;
                    case FLIP:
                        if (whitelistsSavedData.flipPlayer(dimId, playerName)) {
                            removeIntruderIfPresent(context.server(), dimId, playerName);
                        }
                        break;
                    default:
                        Paradise.LOGGER.warn("Illegal MutateWhitelist Action");
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ModPackets.CloseWhitelistPayload.ID, (payload, context) -> {
            BlockPos pos = payload.pos();
            context.server().execute(() -> {
                BlockEntity blockEntity = context.player().serverLevel().getBlockEntity(pos);
                if (blockEntity instanceof DigitalWhitelistControllerBlockEntity controller) {
                    controller.setAllowedPlayerEditor(null);
                }
            });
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
