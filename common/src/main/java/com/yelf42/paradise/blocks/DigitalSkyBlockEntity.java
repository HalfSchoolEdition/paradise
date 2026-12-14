package com.yelf42.paradise.blocks;

import com.mojang.serialization.DataResult;
import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Stores the visual preset belonging to one Digital Sky block.
 *
 * The settings are deliberately stored on the block entity rather than in
 * dimension saved data, so neighbouring blocks can display different skies.
 */
public class DigitalSkyBlockEntity extends BlockEntity {
    @Nullable
    private VisualSettings visualSettings;

    public DigitalSkyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DIGITAL_SKY, pos, state);
    }

    @Nullable
    public VisualSettings getVisualSettings() {
        return visualSettings;
    }

    public void setVisualSettings(VisualSettings settings) {
        this.visualSettings = settings;
        setChanged();

        refreshLightLevel();

        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level level) {
        super.setLevel(level);
        refreshLightLevel();
    }

    private void refreshLightLevel() {
        if (level == null || level.isClientSide) return;

        int lightLevel = visualSettings == null
                ? 0
                : Math.round(visualSettings.ambientLight() * 15.0F);
        BlockState state = getBlockState();
        if (state.hasProperty(DigitalSkyBlock.LIGHT_LEVEL)
                && state.getValue(DigitalSkyBlock.LIGHT_LEVEL) != lightLevel) {
            level.setBlock(worldPosition, state.setValue(DigitalSkyBlock.LIGHT_LEVEL, lightLevel), 3);
        } else {
            level.getLightEngine().checkBlock(worldPosition);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        visualSettings = null;
        if (tag.contains("visual_settings")) {
            VisualSettings.CODEC.parse(NbtOps.INSTANCE, tag.get("visual_settings"))
                    .resultOrPartial(message -> Paradise.LOGGER.warn("Could not load Digital Sky settings at {}: {}", worldPosition, message))
                    .ifPresent(settings -> visualSettings = settings);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (visualSettings != null) {
            DataResult<net.minecraft.nbt.Tag> encoded = VisualSettings.CODEC.encodeStart(NbtOps.INSTANCE, visualSettings);
            encoded.resultOrPartial(message -> Paradise.LOGGER.warn("Could not save Digital Sky settings at {}: {}", worldPosition, message))
                    .ifPresent(value -> tag.put("visual_settings", value));
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
