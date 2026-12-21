package com.yelf42.paradise.client.renderer.blockentity;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.yelf42.paradise.blocks.DigitalSkyBlock;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.client.renderer.ParadiseSkyRenderer;
import com.yelf42.paradise.client.renderer.ParadiseWeatherRenderer;
import com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;
import com.yelf42.paradise.dimensions.settings.VisualSettings;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class DigitalSkyBlockEntityRenderer implements BlockEntityRenderer<DigitalSkyBlockEntity> {
    
    // NOTE (HALF): Transitons the height based off camera y level to make it look like the horizon exists in 3D space.
    private static final float HORIZON_HEIGHT_TRANSITION_START = ParadiseSkyRenderer.HORIZON_HEIGHT -(1.0F - ParadiseSkyRenderer.HORIZON_HEIGHT);
    private static final float HORIZON_HEIGHT_TRANSITION_END = ParadiseSkyRenderer.HORIZON_HEIGHT;
    private static final float MAX_FACE_DEPTH_FROM_CENTER = (float) (0.5 * (1/Math.sqrt(2)) + 0.5 * (1/Math.sqrt(2))); // halfX * (cornerVecX) + halfZ * (cornerVecZ) gives max dist from plane center

    private static final float[][] SOUTH_FACE = {
            {0, 0, 1},
            {1, 0, 1},
            {1, 1, 1},
            {0, 1, 1}
    };

    private static final float[][] NORTH_FACE = {
            {1.0F, 0.0F, 0.0F},
            {0.0F, 0.0F, 0.0F},
            {0.0F, 1.0F, 0.0F},
            {1.0F, 1.0F, 0.0F}
    };

    private static final float[][] EAST_FACE = {
            {1.0F, 0.0F, 1.0F},
            {1.0F, 0.0F, 0.0F},
            {1.0F, 1.0F, 0.0F},
            {1.0F, 1.0F, 1.0F}
    };

    private static final float[][] WEST_FACE = {
            {0.0F, 0.0F, 0.0F},
            {0.0F, 0.0F, 1.0F},
            {0.0F, 1.0F, 1.0F},
            {0.0F, 1.0F, 0.0F}
    };

    // NOTE (HALF): If you add a way to disable the horizon via the settings, make sure to make it use 1.0 instead of the horizon height when it uses those settings
    private static final float[][] UP_FACE = {
            {0.0F, 1.0F, 1.0F},
            {1.0F, 1.0F, 1.0F},
            {1.0F, 1.0F, 0.0F},
            {0.0F, 1.0F, 0.0F}
    };

    private static final float[][] DOWN_FACE = {
            {0.0F, 0.0F, 0.0F},
            {1.0F, 0.0F, 0.0F},
            {1.0F, 0.0F, 1.0F},
            {0.0F, 0.0F, 1.0F}
    };
    
    public DigitalSkyBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    private Camera getCamera() {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        if (gameRenderer != null) {
            return gameRenderer.getMainCamera();
        }
        return null;
    }

    private float getMaxRenderHeight(Camera camera, BlockState blockState, BlockPos blockPos) {
        if (camera != null && DigitalSkyBlock.isFaceVisible(blockState, Direction.UP)) {
            return Mth.clampedMap(((float) camera.getPosition().y) - blockPos.getY(), HORIZON_HEIGHT_TRANSITION_START, HORIZON_HEIGHT_TRANSITION_END, 1.0F, ParadiseSkyRenderer.HORIZON_HEIGHT);
        }
        return 1.0F;
    }

    // NOTE (HALF): Added a super simple camera culling test to this because if a rendertype is never used we don't need to draw it at all
    private boolean isFaceVisibleToCamera(Camera camera, BlockState blockState, BlockPos blockPos, Direction direction) {
        // Reject if occluded by other blocks
        if (!DigitalSkyBlock.isFaceVisible(blockState, direction)) return false;
        if (camera == null) return true;

        Vec3 cameraPos = camera.getPosition();
        Vector3f cameraLook = camera.getLookVector(); // WHY IS THIS Vector3f
        Vec3 cameraToFace = new Vec3(
                blockPos.getX() + 0.5 + direction.getStepX() * 0.5 - cameraPos.x,
                blockPos.getY() + 0.5 + direction.getStepY() * 0.5 - cameraPos.y,
                blockPos.getZ() + 0.5 + direction.getStepZ() * 0.5 - cameraPos.z
        );
 
        // Reject if behind the camera
        if (cameraToFace.x * cameraLook.x + cameraToFace.y * cameraLook.y + cameraToFace.z * cameraLook.z + MAX_FACE_DEPTH_FROM_CENTER <= 0) return false;
        // Reject if facing away from the camera
        return direction.getStepX() * cameraToFace.x + direction.getStepY() * cameraToFace.y + direction.getStepZ() * cameraToFace.z < 0;
    }

    @Override
    public void render(DigitalSkyBlockEntity skyBlock, float v, PoseStack poseStack, MultiBufferSource multiBufferSource, int i, int i1) {
        Level level = skyBlock.getLevel();
        if (level == null) return;

        VisualSettings visualSettings = ParadiseVisualSettingsManager.getVisualSettings(level, skyBlock);
        if (visualSettings == null) return;

        VertexConsumer skyBuffer = null;
        VertexConsumer weatherBuffer = null;

        Matrix4f pose = null;
        float maxHeight = 1.0F;

        Camera camera = getCamera();
        BlockPos blockPos = skyBlock.getBlockPos();
        BlockState blockState = skyBlock.getBlockState();
        for (Direction direction : Direction.values()) {
            if (isFaceVisibleToCamera(camera, blockState, blockPos, direction)) {
                // Only activate the RenderType if the block is actually visible
                if (skyBuffer == null) {
                    skyBuffer = multiBufferSource.getBuffer(ModRenderTypes.getDigitalProjectionSky(visualSettings));
                    if (ParadiseWeatherRenderer.isWithinRenderDistance(camera, blockPos, 1.0D)) {
                        weatherBuffer = multiBufferSource.getBuffer(ModRenderTypes.getDigitalProjectionWeather(visualSettings));
                    }

                    pose = poseStack.last().pose();
                    maxHeight = getMaxRenderHeight(camera, blockState, blockPos);
                }

                renderFace(skyBuffer, pose, direction, maxHeight);
                if (weatherBuffer != null) {
                    renderFace(weatherBuffer, pose, direction, 1.0F);
                }
            }
        }
    }

    private static float[][] directionToFace(Direction direction) {
        return switch (direction) {
            case SOUTH -> SOUTH_FACE;
            case NORTH -> NORTH_FACE;
            case EAST  -> EAST_FACE;
            case WEST  -> WEST_FACE;
            case UP    -> UP_FACE;
            case DOWN  -> DOWN_FACE;
        };
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose, float[][] vertices, float maxHeight) {
        for (float[] vertex : vertices) {
            buffer.addVertex(pose, vertex[0], Math.min(vertex[1], maxHeight), vertex[2]);
        }
    }

    private static void renderFace(VertexConsumer buffer, Matrix4f pose, Direction direction, float maxHeight) {
        quad(buffer, pose, directionToFace(direction), maxHeight);
    }

    // TODO (HALF): Have some sort of opaque color fallback when out of render distance
    @Override
    public int getViewDistance() {
        return 256;
    }
}
