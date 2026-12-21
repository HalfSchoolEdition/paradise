#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler3D Sampler1;
uniform vec3 CameraPosition;
uniform vec3 VolumeOrigin;
uniform vec3 VolumeSize;
uniform ivec2 VolumeOffset;
uniform ivec3 SourceBlock;
uniform vec2 FallDirection;
uniform float TopY;
uniform float VerticalSpan;

out vec2 texCoord0;
out vec4 vertexColor;
out vec2 lightMapColor;

bool isBlockedVoxel(ivec3 voxel) {
    // Above the build ceiling there is no obstruction. Below the dimension's
    // floor, or outside the horizontal working volume, fail closed.
    if (voxel.y >= int(VolumeSize.y)) return false;
    if (voxel.y < 0) return true;
    if (voxel.x < 0 || voxel.z < 0
            || voxel.x >= int(VolumeSize.x) || voxel.z >= int(VolumeSize.z)) {
        return true;
    }

    if (all(equal(voxel, SourceBlock))) return false;

    // The logical world-space volume is mapped onto a circular texture in X/Z.
    // Keep the bounds check above in logical coordinates, then wrap only the
    // physical texture coordinates.
    ivec3 textureVoxel = ivec3(
        (voxel.x + VolumeOffset.x) % int(VolumeSize.x),
        voxel.y,
        (voxel.z + VolumeOffset.y) % int(VolumeSize.z)
    );
    return texelFetch(Sampler1, textureVoxel, 0).r > 0.5;
}

// Returns the segment parameter at the first occupied voxel, or -1 when the
// segment is unobstructed. Amanatides-Woo traversal visits each crossed voxel
// and computes each voxel-entry parameter directly; no fixed-step sampling or
// binary refinement is necessary.
float traceFirstObstruction(vec3 startPosition, vec3 endPosition) {
    vec3 ray = endPosition - startPosition;

    ivec3 stepDirection = ivec3(
        ray.x > 0.0 ? 1 : (ray.x < 0.0 ? -1 : 0),
        ray.y > 0.0 ? 1 : (ray.y < 0.0 ? -1 : 0),
        ray.z > 0.0 ? 1 : (ray.z < 0.0 ? -1 : 0)
    );

    ivec3 voxel = ivec3(floor(startPosition));

    // When starting exactly on a voxel boundary and travelling in the
    // negative direction, the ray enters the voxel on the negative side at t=0.
    if (stepDirection.x < 0 && startPosition.x == floor(startPosition.x)) voxel.x--;
    if (stepDirection.y < 0 && startPosition.y == floor(startPosition.y)) voxel.y--;
    if (stepDirection.z < 0 && startPosition.z == floor(startPosition.z)) voxel.z--;

    vec3 tDelta = vec3(
        stepDirection.x == 0 ? 1.0e30 : abs(1.0 / ray.x),
        stepDirection.y == 0 ? 1.0e30 : abs(1.0 / ray.y),
        stepDirection.z == 0 ? 1.0e30 : abs(1.0 / ray.z)
    );

    vec3 nextBoundary = vec3(
        stepDirection.x > 0 ? float(voxel.x + 1) : float(voxel.x),
        stepDirection.y > 0 ? float(voxel.y + 1) : float(voxel.y),
        stepDirection.z > 0 ? float(voxel.z + 1) : float(voxel.z)
    );

    vec3 tMax = vec3(
        stepDirection.x == 0 ? 1.0e30 : (nextBoundary.x - startPosition.x) / ray.x,
        stepDirection.y == 0 ? 1.0e30 : (nextBoundary.y - startPosition.y) / ray.y,
        stepDirection.z == 0 ? 1.0e30 : (nextBoundary.z - startPosition.z) / ray.z
    );

    float progress = 0.0;

    // Paradise's maximum weather path is bounded by its 96-block build height.
    // Even with a 45-degree slant, 512 iterations comfortably cover every
    // voxel crossed in X, Y, and Z.
    for (int i = 0; i < 512; ++i) {
        if (isBlockedVoxel(voxel)) {
            return progress;
        }

        float nextProgress = min(tMax.x, min(tMax.y, tMax.z));
        if (nextProgress > 1.0 || nextProgress >= 1.0e29) {
            break;
        }

        // Advance every axis tied at the same boundary. This avoids
        // direction-dependent gaps when the ray crosses an edge or corner.
        const float tieEpsilon = 1.0e-7;
        if (tMax.x <= nextProgress + tieEpsilon) {
            voxel.x += stepDirection.x;
            tMax.x += tDelta.x;
        }
        if (tMax.y <= nextProgress + tieEpsilon) {
            voxel.y += stepDirection.y;
            tMax.y += tDelta.y;
        }
        if (tMax.z <= nextProgress + tieEpsilon) {
            voxel.z += stepDirection.z;
            tMax.z += tDelta.z;
        }

        progress = nextProgress;
    }

    return -1.0;
}

void main() {
    vec3 worldPosition = Position + CameraPosition;
    // Side-face source columns begin at their individual face intersection.
    // Color.g stores that edge's drop below the shared top plane (at most one
    // block), so clipping and the lower endpoint use the same shortened ray.
    float sourceDrop = Color.g;
    float edgeTopY = TopY - sourceDrop;
    float edgeVerticalSpan = max(0.0, VerticalSpan - sourceDrop);
    float verticalDistance = clamp(edgeTopY - worldPosition.y, 0.0, edgeVerticalSpan);
    vec3 topPosition = vec3(
        worldPosition.x - FallDirection.x * verticalDistance,
        edgeTopY,
        worldPosition.z - FallDirection.y * verticalDistance
    );

    // The CPU encodes the (possibly face-clipped) half-width in Color.r.
    // Recover the shared column centre from this edge vertex, iterating the
    // camera-facing basis so both edges converge on the same billboard plane.
    bool isLeftVertex = UV0.x < 1.0;
    float halfWidth = Color.r * 0.5;
    vec2 edgeColumn = worldPosition.xz
        + FallDirection * (worldPosition.y - CameraPosition.y);
    vec2 centerColumn = edgeColumn;
    vec2 widthDirection = vec2(1.0, 0.0);

    for (int iteration = 0; iteration < 4; ++iteration) {
        vec2 view = centerColumn - CameraPosition.xz;
        float viewLength = length(view);
        widthDirection = viewLength > 1.0e-5
            ? vec2(view.y, -view.x) / viewLength
            : vec2(1.0, 0.0);
        centerColumn = edgeColumn
            + (isLeftVertex ? widthDirection : -widthDirection) * halfWidth;
    }

    vec2 viewDirection = centerColumn - CameraPosition.xz;
    float viewLength = length(viewDirection);
    vec3 widthAxis = viewLength > 1.0e-5
        ? normalize(vec3(viewDirection.y, 0.0, -viewDirection.x))
        : vec3(1.0, 0.0, 0.0);

    // Trace both complete edge trajectories, rather than stopping each
    // vertex independently at its own current height.
    vec3 rayEndOffset = vec3(FallDirection.x * edgeVerticalSpan,
                             -edgeVerticalSpan,
                             FallDirection.y * edgeVerticalSpan);
    vec3 topCenter = topPosition + (isLeftVertex ? widthAxis : -widthAxis) * halfWidth;
    vec3 leftTop = topCenter - widthAxis * halfWidth;
    vec3 rightTop = topCenter + widthAxis * halfWidth;
    float leftHit = traceFirstObstruction(leftTop - VolumeOrigin,
                                          leftTop + rayEndOffset - VolumeOrigin);
    float rightHit = traceFirstObstruction(rightTop - VolumeOrigin,
                                           rightTop + rayEndOffset - VolumeOrigin);
    if (leftHit < 0.0) leftHit = 1.0;
    if (rightHit < 0.0) rightHit = 1.0;

    // Each edge moves inward by the amount of its blocked travel. If the
    // resulting edges meet or cross, every vertex rejects the whole quad.
    if (leftHit + rightHit <= 1.0) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        texCoord0 = UV0;
        vertexColor = vec4(1.0, 1.0, 1.0, Color.a);
        lightMapColor = vec2(UV2) / 256.0;
        return;
    }

    float ownHit = isLeftVertex ? leftHit : rightHit;
    vec3 ownTop = isLeftVertex ? leftTop : rightTop;

    if (verticalDistance / max(edgeVerticalSpan, 1.0e-6) > ownHit) {
        // Stop the vertex at the first obstructed voxel, then pull it toward
        // the opposite edge. The opposite edge uses the mirrored displacement.
        float safeHit = max(0.0, ownHit - 0.001 / max(edgeVerticalSpan, 1.0e-6));
        worldPosition = ownTop + rayEndOffset * safeHit;
        float inward = 2.0 * halfWidth * (1.0 - ownHit);
        worldPosition += widthAxis * (isLeftVertex ? inward : -inward);
    }

    vec3 cameraRelativePosition = worldPosition - CameraPosition;
    gl_Position = ProjMat * ModelViewMat * vec4(cameraRelativePosition, 1.0);
    texCoord0 = UV0;
    vertexColor = vec4(1.0, 1.0, 1.0, Color.a);
    lightMapColor = vec2(UV2) / 256.0;
}
