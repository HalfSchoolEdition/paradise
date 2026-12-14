package com.yelf42.paradise.blocks;

import com.mojang.serialization.MapCodec;
import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

public class DigitalGrassBlock extends Block {

    public static final MapCodec<DigitalGrassBlock> CODEC = simpleCodec(DigitalGrassBlock::new);
    public static final IntegerProperty OFFSET = IntegerProperty.create("offset", 0, 7);

    public DigitalGrassBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(OFFSET, 0));
    }

    @Override
    public MapCodec<DigitalGrassBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OFFSET);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ParadiseDimensionUtil.isParadiseDimension(context.getLevel())) {
            return null;
        }

        BlockState state = super.getStateForPlacement(context);
        if (state == null) {
            return null;
        }

        return state.setValue(OFFSET, getOffsetForPos(
                context.getClickedPos(),
                context.getLevel().dimension().location().getPath()
        ));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);

        // Chunk generation and a few internal placement paths bypass getStateForPlacement.
        // Correct the default offset when the block first enters the world.
        if (!oldState.is(this)) {
            int offset = getOffsetForPos(pos, level.dimension().location().getPath());
            if (state.getValue(OFFSET) != offset) {
                level.setBlockAndUpdate(pos, state.setValue(OFFSET, offset));
            }
        }
    }

    /** Reproduces the deterministic, spatially staggered offset used by the 1.2 block. */
    public static int getOffsetForPos(BlockPos pos, String dimensionPath) {
        int dimensionHash = dimensionPath.hashCode();
        int noise = (int) Math.round((Paradise.PERLIN.getValue(
                (dimensionHash + pos.getX()) * 0.05,
                (dimensionHash + pos.getZ()) * 0.05,
                false
        ) + 1.0) * 4.0);

        return 7 - Math.floorMod(pos.getZ() - noise, 8);
    }
}
