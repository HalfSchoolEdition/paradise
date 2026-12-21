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

// Traverses the complete source-to-vertex segment. Every occupied voxel
// contributes a lateral offset based on the distance needed to move the
// actual intersection point out of that voxel in the inward direction.
// Returns true once the accumulated offset consumes the entire quad width.
float distanceToExitVoxel(vec3 point, ivec3 voxel, vec3 inwardDirection) {
    float distance = 1.0e30;

    if (inwardDirection.x > 1.0e-6) {
        distance = min(distance, (float(voxel.x + 1) - point.x) / inwardDirection.x);
    } else if (inwardDirection.x < -1.0e-6) {
        distance = min(distance, (float(voxel.x) - point.x) / inwardDirection.x);
    }

    if (inwardDirection.z > 1.0e-6) {
        distance = min(distance, (float(voxel.z + 1) - point.z) / inwardDirection.z);
    } else if (inwardDirection.z < -1.0e-6) {
        distance = min(distance, (float(voxel.z) - point.z) / inwardDirection.z);
    }

    return max(distance, 0.0);
}

bool traceCumulativeClip(vec3 startPosition, vec3 endPosition,
                         vec3 widthAxis, float inwardSign,
                         out float accumulatedOffset) {
    vec3 ray = endPosition - startPosition;
    vec3 inwardDirection = widthAxis * inwardSign;

    ivec3 stepDirection = ivec3(
        ray.x > 0.0 ? 1 : (ray.x < 0.0 ? -1 : 0),
        ray.y > 0.0 ? 1 : (ray.y < 0.0 ? -1 : 0),
        ray.z > 0.0 ? 1 : (ray.z < 0.0 ? -1 : 0)
    );

    ivec3 voxel = ivec3(floor(startPosition));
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

    accumulatedOffset = 0.0;
    float progress = 0.0;

    // Visit every voxel along this vertex's own segment, continuing after
    // each obstruction so multiple blocks cumulatively clip the same edge.
    for (int i = 0; i < 512; ++i) {
        float nextProgress = min(tMax.x, min(tMax.y, tMax.z));
        float segmentEnd = min(nextProgress, 1.0);

        if (isBlockedVoxel(voxel)) {
            // Use an interior point from this ray/voxel intersection. The
            // required lateral displacement is the distance from that point
            // to the voxel's exit face in this vertex's inward direction.
            float intersectionProgress = (progress + segmentEnd) * 0.5;
            vec3 intersectionPoint = startPosition + ray * intersectionProgress;
            accumulatedOffset += distanceToExitVoxel(
                intersectionPoint, voxel, inwardDirection
            ) + 0.001;

            if (accumulatedOffset >= 1.0) {
                return true;
            }
        }

        if (nextProgress > 1.0 || nextProgress >= 1.0e29) {
            break;
        }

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

    return false;
}

void main() {
    vec3 worldPosition = Position + CameraPosition;
    float verticalDistance = clamp(TopY - worldPosition.y, 0.0, VerticalSpan);
    vec3 topPosition = vec3(
        worldPosition.x - FallDirection.x * verticalDistance,
        TopY,
        worldPosition.z - FallDirection.y * verticalDistance
    );

    // UV0.x encodes the side of the quad: left U is in [0, 1), right U
    // is in [1, 2). Recover the side so each vertex can trace its own path.
    bool isLeftVertex = UV0.x < 1.0;

    // Reconstruct the same width axis used to build the CPU quad. Side-face
    // leakage uses the face tangent; ordinary weather remains camera-facing.
    vec2 cameraColumn = worldPosition.xz
        + FallDirection * (worldPosition.y - CameraPosition.y);
    vec2 initialView = cameraColumn - CameraPosition.xz;
    float initialViewLength = length(initialView);
    vec2 initialWidth = initialViewLength > 1.0e-5
        ? vec2(initialView.y, -initialView.x) / initialViewLength
        : vec2(1.0, 0.0);

    cameraColumn += (isLeftVertex ? initialWidth : -initialWidth) * 0.5;
    vec2 viewDirection = cameraColumn - CameraPosition.xz;
    float viewLength = length(viewDirection);
    vec3 widthAxis = viewLength > 1.0e-5
        ? normalize(vec3(viewDirection.y, 0.0, -viewDirection.x))
        : vec3(1.0, 0.0, 0.0);

    if (abs(SourceFaceNormal.x) > 0.5) {
        // Match renderInternal(): EAST/WEST sheets use the +Z tangent.
        widthAxis = vec3(0.0, 0.0, 1.0);
    } else if (abs(SourceFaceNormal.z) > 0.5) {
        // NORTH/SOUTH sheets use the +X tangent.
        widthAxis = vec3(1.0, 0.0, 0.0);
    }

    // Trace this vertex's complete path back toward its source. Each
    // obstructed voxel contributes a geometry-derived inward offset; unlike
    // first-hit clipping, traversal continues and accumulates every hit.
    float vertexProgress = verticalDistance / max(VerticalSpan, 1.0e-6);
    float ownOffset = 0.0;
    float oppositeOffset = 0.0;

    if (vertexProgress > 1.0e-5) {
        vec3 traceStartOffset = SourceFaceNormal * 0.001;
        vec3 ownTraceStart = topPosition + traceStartOffset;
        vec3 ownTraceEnd = worldPosition + traceStartOffset;

        float ownInwardSign = isLeftVertex ? 1.0 : -1.0;
        bool ownFullyBlocked = traceCumulativeClip(
            ownTraceStart - VolumeOrigin,
            ownTraceEnd - VolumeOrigin,
            widthAxis,
            ownInwardSign,
            ownOffset
        );

        // Evaluate the other edge too, so every invocation makes the same
        // decision about whether cumulative clipping has collapsed the quad.
        float oppositeInwardSign = -ownInwardSign;
        vec3 oppositeShift = widthAxis * (isLeftVertex ? 1.0 : -1.0);
        vec3 oppositeTraceStart = topPosition + oppositeShift + traceStartOffset;
        vec3 oppositeTraceEnd = worldPosition + oppositeShift + traceStartOffset;

        bool oppositeFullyBlocked = traceCumulativeClip(
            oppositeTraceStart - VolumeOrigin,
            oppositeTraceEnd - VolumeOrigin,
            widthAxis,
            oppositeInwardSign,
            oppositeOffset
        );

        if (ownFullyBlocked || oppositeFullyBlocked
                || ownOffset + oppositeOffset >= 1.0) {
            gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
            texCoord0 = UV0;
            vertexColor = Color;
            lightMapColor = vec2(UV2) / 256.0;
            return;
        }

        // Apply the sum of all per-voxel intersection offsets to this vertex.
        worldPosition += widthAxis * ownInwardSign * ownOffset;
    }

    vec3 cameraRelativePosition = worldPosition - CameraPosition;
    gl_Position = ProjMat * ModelViewMat * vec4(cameraRelativePosition, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    lightMapColor = vec2(UV2) / 256.0;
}
