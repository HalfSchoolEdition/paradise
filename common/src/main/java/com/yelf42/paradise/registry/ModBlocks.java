package com.yelf42.paradise.registry;

import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.blocks.*;
import com.yelf42.paradise.items.BlockItemWithTooltip;
import com.yelf42.paradise.items.DigitalWaterBlockItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public class ModBlocks {
    public static final LinkedHashMap<String, Item> REGISTERED_BLOCK_ITEMS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, Item> REGISTERED_CREATIVE_BLOCK_ITEMS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, Block> REGISTERED_BLOCKS = new LinkedHashMap<>();

    public static final Block DIGITAL_ASPARAGUS = register(
            "digital_asparagus",
            DigitalAsparagus::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN)
                    .strength(0.1F)
                    .offsetType(BlockBehaviour.OffsetType.XZ)
                    .dynamicShape()
                    .sound(SoundType.GRASS),
            new Item.Properties().rarity(Rarity.RARE).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.3F).build())
    );

    public static final Block DIGITAL_GRASS_BLOCK = register(
            "digital_grass_block",
            DigitalGrassBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN)
                    .strength(0.1F)
                    .sound(SoundType.GRASS)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_GRASS_LAYER = register(
            "digital_grass_layer",
            DigitalGrassLayerBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN)
                    .replaceable()
                    .forceSolidOff()
                    .strength(0.1F)
                    .sound(SoundType.GRASS)
                    .isViewBlocking((p_187417_, p_187418_, p_187419_) -> p_187417_.getValue(SnowLayerBlock.LAYERS) >= 8),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_GRASS_BARRIER = registerCreative(
            "digital_grass_barrier",
            DigitalGrassBarrierBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN)
                    .strength(-1.0F, 3600000.8F)
                    .sound(SoundType.GRASS)
                    .noLootTable()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_BARRIER = registerCreative(
            "digital_barrier",
            DigitalBarrierBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(-1.0F, 3600000.8F)
                    .noLootTable()
                    .noOcclusion()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .sound(SoundType.WET_GRASS)
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_VOLUME = register(
            "digital_volume",
            DigitalVolumeBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PINK)
                    .strength(0.1F)
                    .randomTicks()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_SKY = register(
            "digital_sky",
            DigitalSkyBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(0.1F)
                    .isViewBlocking((state, level, pos) -> false)
                    .noTerrainParticles()
                    .lightLevel(state -> state.getValue(DigitalSkyBlock.LIGHT_LEVEL))
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_WATER = register(
            "digital_water",
            DigitalWaterBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLUE)
                    .instabreak()
                    .noLootTable()
                    .noCollission()
                    .isSuffocating(((blockState, blockGetter, blockPos) -> false))
                    .isViewBlocking(((blockState, blockGetter, blockPos) -> false))
                    .noTerrainParticles()
                    .sound(SoundType.WET_SPONGE)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            DigitalWaterBlockItem::new,
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_PILLAR = register(
            "digital_pillar",
            DigitalPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );
    public static final Block DIGITAL_PILLAR_BARRIER = registerCreative(
            "digital_pillar_barrier",
            DigitalPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(-1.0F, 3600000.8F)
                    .noLootTable()
                    .pushReaction(PushReaction.BLOCK)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );
    public static final Block DIGITAL_PILLAR_SLAB = register(
            "digital_pillar_slab",
            DigitalSlabBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_SCULPTURE_1 = registerCreative(
            "digital_sculpture_1",
            DigitalSculpture::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.0F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );
    public static final Block DIGITAL_SCULPTURE_2 = registerCreative(
            "digital_sculpture_2",
            DigitalSculpture::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.0F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );
    public static final Block DIGITAL_SCULPTURE_3 = registerCreative(
            "digital_sculpture_3",
            DigitalSculpture::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.0F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );
    public static final Block DIGITAL_SCULPTURE_4 = registerCreative(
            "digital_sculpture_4",
            DigitalSculpture::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.0F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );
    public static final Block DIGITAL_SCULPTURE_5 = registerCreative(
            "digital_sculpture_5",
            DigitalSculpture::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.0F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_VOLUME_BARRIER = registerCreative(
            "digital_volume_barrier",
            DigitalVolumeBarrierBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PINK)
                    .strength(-1.0F, 3600000.8F)
                    .noLootTable()
                    .randomTicks()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_UPLOADER = registerWithTooltip(
            "digital_uploader",
            DigitalUploaderBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(0.1F)
                    .noTerrainParticles()
                    .pushReaction(PushReaction.BLOCK)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE),
            Component.translatable("tooltip.item.digital_uploader").withStyle(ChatFormatting.GRAY)
    );

    public static final Block EMERGENCY_EXIT = registerCreative("emergency_exit",
            DigitalEmergencyExitBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .noOcclusion()
                    .noLootTable()
                    .lightLevel((s)-> 12)
                    .strength(-1.0F, 3600000.8F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_BULB = register(
            "digital_bulb",
            DigitalBulb::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY)
                    .strength(0.0F)
                    .noTerrainParticles()
                    .noOcclusion()
                    .noCollission()
                    .offsetType(BlockBehaviour.OffsetType.XZ)
                    .lightLevel((state) -> 15)
                    .sound(SoundType.METAL)
                    .pushReaction(PushReaction.DESTROY),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_WHITELISTER = registerWithTooltip(
            "digital_whitelister",
            DigitalWhitelister::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.0F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE),
            Component.translatable("tooltip.item.digital_whitelister").withStyle(ChatFormatting.GRAY)
    );

    public static final Block DIGITAL_INTRUDER_DETECTOR = registerWithTooltip(
            "digital_intruder_detector",
            DigitalIntruderDetector::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(0.1F)
                    .lightLevel((state) -> state.getValue(DigitalIntruderDetector.DETECTED) ? 15 : 0)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE),
            Component.translatable("tooltip.item.digital_intruder_detector").withStyle(ChatFormatting.GRAY)
    );

    public static final Block DIGITAL_TRANSIT_RECORD = registerWithTooltip(
            "digital_transit_record",
            DigitalTransitRecord::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .lightLevel((state) -> 12)
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE),
            Component.translatable("tooltip.item.digital_transit_record").withStyle(ChatFormatting.GRAY)
    );

    public static final Block DIGITAL_TINTER = register(
            "digital_tinter",
            DigitalTinter::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .lightLevel((state) -> 12)
                    .noOcclusion()
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_FOG_MACHINE = register(
            "digital_fog_machine",
            DigitalFogMachine::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .noOcclusion()
                    .lightLevel((state) -> 12)
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_SKY_GENERATOR = register(
            "digital_sky_generator",
            DigitalSkyGenerator::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .noOcclusion()
                    .lightLevel((state) -> 12)
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block DIGITAL_RAIN_MAKER = register(
            "digital_rain_maker",
            DigitalRainMaker::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .noOcclusion()
                    .strength(0.1F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block WHITELIST_CONTROLLER = registerCreative("whitelist_controller",
            DigitalWhitelistController::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .noOcclusion()
                    .noLootTable()
                    .strength(-1.0F, 3600000.8F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.RARE)
    );

    public static final Block WARNING_LIGHT = register(
            "warning_light",
            WarningLight::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .strength(0.1F)
                    .sound(SoundType.GLASS)
                    .lightLevel((state) -> state.getValue(WarningLight.POWERED) ? 15 : 0),
            new Item.Properties().rarity(Rarity.UNCOMMON)
    );

    public static final Block DATA_DOWNLOADER = registerWithTooltip(
            "data_downloader",
            DataDownloaderBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY)
                    .strength(2.5F, 3600000.8F)
                    .noTerrainParticles()
                    .pushReaction(PushReaction.BLOCK)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false)),
            new Item.Properties().rarity(Rarity.UNCOMMON),
            Component.translatable("tooltip.item.data_downloader").withStyle(ChatFormatting.GRAY)
    );

    public static final Block DATA_CORE = registerCreative(
            "data_core",
            DataCoreBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(-1.0F, 3600000.8F)
                    .noLootTable()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .lightLevel((state) -> 15)
                    .noOcclusion()
                    .sound(SoundType.METAL)
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.UNCOMMON)
    );
    public static final Block DATA_SERVER = registerCreative(
            "data_server",
            DataServerBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(-1.0F, 3600000.8F)
                    .noLootTable()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .sound(SoundType.METAL)
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.UNCOMMON)
    );

    public static final Block DATA_SHIELD = registerCreative(
            "data_shield",
            Block::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(-1.0F, 3600000.8F)
                    .noLootTable()
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .sound(SoundType.METAL)
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.UNCOMMON)
    );

    public static final Block DATA_READER = registerWithTooltip(
            "data_reader",
            DataReaderBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(2.5F, 3600000.8F)
                    .isValidSpawn(((blockState, blockGetter, blockPos, entityType) -> false))
                    .noTerrainParticles()
                    .lightLevel((state) -> (state.getValue(DataReaderBlock.HAS_DISC)) * 6)
                    .sound(SoundType.METAL)
                    .pushReaction(PushReaction.BLOCK),
            new Item.Properties().rarity(Rarity.UNCOMMON),
            Component.translatable("tooltip.item.data_reader").withStyle(ChatFormatting.GRAY)
    );

    public static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings, Item.Properties itemSettings) {
        Block block = factory.apply(settings);
        REGISTERED_BLOCKS.put(name, block);
        REGISTERED_BLOCK_ITEMS.put(name, new BlockItem(block, itemSettings));
        return block;
    }

    public static Block registerWithTooltip(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings, Item.Properties itemSettings, MutableComponent tooltip) {
        Block block = factory.apply(settings);
        REGISTERED_BLOCKS.put(name, block);
        REGISTERED_BLOCK_ITEMS.put(name, new BlockItemWithTooltip(block, itemSettings, tooltip));
        return block;
    }

    public static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings, BiFunction<Block, Item.Properties, Item> itemFactory, Item.Properties itemProperties) {
        Block block = factory.apply(settings);
        REGISTERED_BLOCKS.put(name, block);

        var item = itemFactory.apply(block, itemProperties);
        REGISTERED_BLOCK_ITEMS.put(name, item);
        return block;
    }

    public static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings) {
        return register(name, factory, settings, new Item.Properties());
    }

    public static Block registerCreative(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings) {
        return registerCreative(name, factory, settings, new Item.Properties());
    }
    public static Block registerCreative(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings, Item.Properties itemSettings) {
        Block block = factory.apply(settings);
        REGISTERED_BLOCKS.put(name, block);
        REGISTERED_CREATIVE_BLOCK_ITEMS.put(name, new BlockItem(block, itemSettings));
        return block;
    }

    private static Block registerPotted(String name, BlockBehaviour.Properties settings, Block flower) {
        Block block = new FlowerPotBlock(flower, settings);
        REGISTERED_BLOCKS.put(name, block);
        return block;
    }

    /// BINDERS
    public static void registerItems(BiConsumer<Item, ResourceLocation> consumer) {
        REGISTERED_BLOCK_ITEMS.forEach((key, value) -> consumer.accept(value, Paradise.identifier(key)));
        REGISTERED_CREATIVE_BLOCK_ITEMS.forEach((key, value) -> consumer.accept(value, Paradise.identifier(key)));
    }
    public static void registerBlocks(BiConsumer<Block, ResourceLocation> consumer) {
        REGISTERED_BLOCKS.forEach((key, value) -> consumer.accept(value, Paradise.identifier(key)));
    }
}
