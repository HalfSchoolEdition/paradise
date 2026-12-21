package com.yelf42.paradise.blocks;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.yelf42.paradise.client.particle.RippleParticle;
import com.yelf42.paradise.client.renderer.ParadiseSkyRenderer;
import com.yelf42.paradise.util.ParadiseDimensionUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

public class DigitalSkyBlock extends BaseEntityBlock {

    public static final MapCodec<DigitalSkyBlock> CODEC = simpleCodec(DigitalSkyBlock::new);
    private static final VoxelShape HORIZON_OCCLUSION_SHAPE = Shapes.box(0.0F, 0.0F, 0.0F, 1.0F, ParadiseSkyRenderer.HORIZON_HEIGHT, 1.0F);

    public static final IntegerProperty LIGHT_LEVEL = IntegerProperty.create("light_level", 0, LightBlock.MAX_LEVEL);
    public static final IntegerProperty VISIBLE_FACES = IntegerProperty.create("visible_faces", 0, 63);

    public DigitalSkyBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(LIGHT_LEVEL, 0)
                .setValue(VISIBLE_FACES, 0)
        );
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(
                LIGHT_LEVEL,
                VISIBLE_FACES
        );
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public MapCodec<DigitalSkyBlock> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DigitalSkyBlockEntity(pos, state);
    }

    private static int directionToFaceBit(Direction direction) {
        return 1 << direction.get3DDataValue();
    }

    public static boolean isFaceVisible(BlockState state, Direction direction) {
        return (state.getValue(VISIBLE_FACES) & directionToFaceBit(direction)) != 0;
    }

    /**
     * Checks whether a face is currently exposed to the world.
     *
     * The VISIBLE_FACES state bits are maintained by neighbour updates, but
     * they are not a reliable runtime source of truth: blocks introduced by
     * chunk generation, structure placement, or state synchronization can
     * reach the client before those cached bits have been populated. Weather
     * emission must use the live neighbour state instead of silently treating
     * a zero bitmask as a completely sealed source.
     */
    public static boolean isFaceExposed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return testFaceVisibility(state, level, pos, direction);
    }

    private static BlockState setFaceVisible(BlockState state, Direction direction, boolean visible) {
        int mask = state.getValue(VISIBLE_FACES);
        int bit = directionToFaceBit(direction);
        if (visible) {
            mask = mask | bit;
        } else {
            mask = mask & ~bit;
        }

        return state.setValue(VISIBLE_FACES, mask);
    }

    private static boolean testFaceVisibility(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        BlockPos neighbourBlockPos = pos.relative(direction);
        BlockState neighbourBlockState = level.getBlockState(neighbourBlockPos);

        // Force culling when the neighbour is a skyblock to prevent  it from failing to cull against other skyblocks with HORIZON_OCCLUSION_SHAPE
        if (neighbourBlockState.getBlock() instanceof DigitalSkyBlock) return false;

        // NOTE (HALF): Trick it to use OCCLUSION_SHAPE instead of HORIZON_OCCLUSION_SHAPE
        BlockState testState = setFaceVisible(state, Direction.UP, false);
        return Block.shouldRenderFace(testState, level, pos, direction, neighbourBlockPos);
    }

    private static BlockState updateFaceVisibility(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return setFaceVisible(state, direction, testFaceVisibility(state, level, pos, direction));
    }

    private static BlockState updateFacesVisibility(BlockState state, BlockGetter level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            state = updateFaceVisibility(state, level, pos, direction);
        }
        return state;
    }    

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        state = super.updateShape(state, direction, neighborState, level, pos, neighborPos);
        return updateFaceVisibility(state, level, pos, direction);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide) return;
        
        BlockState newState = updateFacesVisibility(state, level, pos);
        if (newState != state) {
            level.setBlock(pos, newState, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean digital = ParadiseDimensionUtil.isParadiseDimension(context.getLevel());
        if (!digital) return null;
        return super.getStateForPlacement(context);
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        if (isFaceVisible(state, Direction.UP)) {
            return HORIZON_OCCLUSION_SHAPE;
        }
        return Shapes.block();
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        super.fallOn(level, state, pos, entity, fallDistance);
        RippleParticle.spawnSkyRippleAt(level, pos, entity.getPosition(0));
    }
}
