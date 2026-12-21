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
uniform vec3 SourceFaceNormal;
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

    // The logical world window moves while the physical 3D texture remains
    // fixed. Translate logical X/Z coordinates into the ring-buffer slots.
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
    float verticalDistance = clamp(TopY - worldPosition.y, 0.0, VerticalSpan);
    vec3 topPosition = vec3(
        worldPosition.x - FallDirection.x * verticalDistance,
        TopY,
        worldPosition.z - FallDirection.y * verticalDistance
    );

    // Match the CPU billboard basis: the quad width is perpendicular to the
    // horizontal camera-to-rain-column direction, not radial around its source.
    bool isLeftVertex = UV0.x < 1.0;
    vec2 cameraColumn = worldPosition.xz
        + FallDirection * (worldPosition.y - CameraPosition.y);
    vec2 initialView = cameraColumn - CameraPosition.xz;
    float initialViewLength = length(initialView);
    vec2 initialWidth = initialViewLength > 1.0e-5
        ? vec2(initialView.y, -initialView.x) / initialViewLength
        : vec2(1.0, 0.0);

    // The incoming vertex is already on one edge. Undo that half-width
    // offset to recover the shared column centre before building its basis.
    cameraColumn += (isLeftVertex ? initialWidth : -initialWidth) * 0.5;
    vec2 viewDirection = cameraColumn - CameraPosition.xz;
    float viewLength = length(viewDirection);
    vec3 billboardWidthAxis = viewLength > 1.0e-5
        ? normalize(vec3(viewDirection.y, 0.0, -viewDirection.x))
        : vec3(1.0, 0.0, 0.0);
    vec3 faceWidthAxis = normalize(cross(vec3(0.0, 1.0, 0.0), SourceFaceNormal));
    vec3 widthAxis = length(SourceFaceNormal.xz) > 0.5
        ? faceWidthAxis
        : billboardWidthAxis;

    // Trace both complete edge trajectories, rather than stopping each
    // vertex independently at its own current height.
    vec3 rayEndOffset = vec3(FallDirection.x * VerticalSpan,
                             -VerticalSpan,
                             FallDirection.y * VerticalSpan);
    vec3 topCenter = topPosition + (isLeftVertex ? widthAxis : -widthAxis) * 0.5;
    vec3 leftTop = topCenter - widthAxis * 0.5;
    vec3 rightTop = topCenter + widthAxis * 0.5;

    // Start source trajectories a tiny distance outside their emitting face.
    // This makes the voxel traversal classify the source block according to
    // the actual wind direction: outward/tangent paths escape, inward paths
    // immediately hit the source block and are clipped.
    vec3 traceStartOffset = SourceFaceNormal * 0.001;
    vec3 leftTraceStart = leftTop + traceStartOffset;
    vec3 rightTraceStart = rightTop + traceStartOffset;
    float leftHit = traceFirstObstruction(leftTraceStart - VolumeOrigin,
                                          leftTraceStart + rayEndOffset - VolumeOrigin);
    float rightHit = traceFirstObstruction(rightTraceStart - VolumeOrigin,
                                           rightTraceStart + rayEndOffset - VolumeOrigin);
    if (leftHit < 0.0) leftHit = 1.0;
    if (rightHit < 0.0) rightHit = 1.0;

    // Each edge moves inward by the amount of its blocked travel. If the
    // resulting edges meet or cross, every vertex rejects the whole quad.
    if (leftHit + rightHit <= 1.0) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        texCoord0 = UV0;
        vertexColor = Color;
        lightMapColor = vec2(UV2) / 256.0;
        return;
    }

    float ownHit = isLeftVertex ? leftHit : rightHit;
    vec3 ownTop = isLeftVertex ? leftTop : rightTop;

    if (verticalDistance / max(VerticalSpan, 1.0e-6) > ownHit) {
        // Stop the vertex at the first obstructed voxel, then pull it toward
        // the opposite edge. The opposite edge uses the mirrored displacement.
        float safeHit = max(0.0, ownHit - 0.001 / max(VerticalSpan, 1.0e-6));
        worldPosition = ownTop + rayEndOffset * safeHit;
        float inward = 1.0 - ownHit;
        worldPosition += widthAxis * (isLeftVertex ? inward : -inward);
    }

    vec3 cameraRelativePosition = worldPosition - CameraPosition;
    gl_Position = ProjMat * ModelViewMat * vec4(cameraRelativePosition, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    lightMapColor = vec2(UV2) / 256.0;
}
