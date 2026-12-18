package com.yelf42.paradise.blocks;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.yelf42.paradise.client.particle.RippleParticle;
import com.yelf42.paradise.util.ParadiseDimensionUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public class DigitalSkyBlock extends BaseEntityBlock {

    public static final MapCodec<DigitalSkyBlock> CODEC = simpleCodec(DigitalSkyBlock::new);
    public static final IntegerProperty LIGHT_LEVEL = IntegerProperty.create("light_level", 0, LightBlock.MAX_LEVEL);

    public DigitalSkyBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIGHT_LEVEL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIGHT_LEVEL);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    public MapCodec<DigitalSkyBlock> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DigitalSkyBlockEntity(pos, state);
    }


    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean digital = ParadiseDimensionUtil.isParadiseDimension(context.getLevel());
        if (!digital) return null;
        return super.getStateForPlacement(context);
    }

    // @Override
    // public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
    //     super.setPlacedBy(level, pos, state, placer, stack);
    //     if (level.isClientSide) return;

    //     if (level.getBlockEntity(pos) instanceof DigitalSkyBlockEntity blockEntity
    //             && blockEntity.getVisualSettings() == null) {
    //         var dimensionSettings = ParadiseDimensionUtil.getSettings(level);
    //         if (dimensionSettings != null) {
    //             // Snapshot the dimension's current sky so this block owns its preset
    //             // from the moment it is placed.
    //             blockEntity.setVisualSettings(dimensionSettings.visualSettings());
    //         }
    //     }
    // }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        super.fallOn(level, state, pos, entity, fallDistance);
        RippleParticle.spawnSkyRippleAt(level, pos, entity.getPosition(0));
    }
}
