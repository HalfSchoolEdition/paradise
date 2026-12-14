package com.yelf42.paradise;

import com.google.common.collect.ImmutableList;
import com.yelf42.paradise.config.ParadiseConfig;
import com.yelf42.paradise.dimensions.DimensionRegistry;
import com.yelf42.paradise.platform.Services;
import dev.galacticraft.dynamicdimensions.api.event.DynamicDimensionLoadCallback;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.PerlinSimplexNoise;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// TODO digital ambient noise maker
// TODO option to disable NULLSPACE bunkers?

// TODO raid dimension, where players are always intruders
//   Menu/Teleporter lets players vote on the type of raid
//   Opens for a set duration, get in, loot, get out

public class Paradise {

    public static final String MOD_ID = "paradise";
    public static final String MOD_NAME = "Paradise";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    public static final String[] INT_TO_ROMAN = {" ", " I", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"}; // Nice for components

    public static final PerlinSimplexNoise PERLIN = new PerlinSimplexNoise(new WorldgenRandom(new LegacyRandomSource(765341L)), ImmutableList.of(0));

    public static final TagKey<Item> DIGITAL_BLOCK_ITEMS = TagKey.create(Registries.ITEM, identifier("digital_blocks"));
    public static final TagKey<Block> DIGITAL_BLOCKS = TagKey.create(Registries.BLOCK, identifier("digital_blocks"));

    public static ParadiseConfig CONFIG;

    public static void init() {
        CONFIG = ParadiseConfig.createToml(Services.PLATFORM.getConfigPath(), "", "paradise", ParadiseConfig.class);

        DynamicDimensionLoadCallback.register((server, loader) ->
                DimensionRegistry.from(server).loadDynamicDimensions(loader)
        );
    }

    public static ResourceLocation identifier(String path) {
        return ResourceLocation.fromNamespaceAndPath(Paradise.MOD_ID, path);
    }
}