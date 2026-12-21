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
    return texelFetch(Sampler1, voxel, 0).r > 0.5;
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
    float verticalDistance = clamp(TopY - worldPosition.y, 0.0, VerticalSpan);
    vec3 topPosition = vec3(
        worldPosition.x - FallDirection.x * verticalDistance,
        TopY,
        worldPosition.z - FallDirection.y * verticalDistance
    );

    // DDA operates in occupancy-texture voxel coordinates. The origin is
    // subtracted once, so its integer cells correspond directly to texelFetch.
    vec3 localTopPosition = topPosition - VolumeOrigin;
    vec3 localWorldPosition = worldPosition - VolumeOrigin;
    float hit = traceFirstObstruction(localTopPosition, localWorldPosition);

    if (hit >= 0.0) {
        // Back the vertex off by a tiny world-space epsilon so it stays on the
        // visible side of the obstruction rather than z-fighting its boundary.
        float rayLength = length(localWorldPosition - localTopPosition);
        float safeHit = max(0.0, hit - 0.001 / max(rayLength, 1.0e-6));
        worldPosition = topPosition + (worldPosition - topPosition) * safeHit;
    }

    vec3 cameraRelativePosition = worldPosition - CameraPosition;
    gl_Position = ProjMat * ModelViewMat * vec4(cameraRelativePosition, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    lightMapColor = vec2(UV2) / 256.0;
}
