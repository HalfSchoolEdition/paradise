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

    // Every corner is clipped along its own actual source-to-vertex segment.
    // In particular, the top corners have a zero-length path while the bottom
    // corners trace the complete projected rain trajectory.
    float vertexProgress = verticalDistance / max(VerticalSpan, 1.0e-6);
    float ownHit = 1.0;
    float oppositeHit = 1.0;

    if (vertexProgress > 1.0e-5) {
        // Start just outside a source face. This lets wind directed back into
        // the emitting block hit that block, without treating the face itself
        // as an obstruction for outward-moving rain.
        vec3 traceStartOffset = SourceFaceNormal * 0.001;
        vec3 ownTraceStart = topPosition + traceStartOffset;
        vec3 ownTraceEnd = worldPosition + traceStartOffset;

        ownHit = traceFirstObstruction(
            ownTraceStart - VolumeOrigin,
            ownTraceEnd - VolumeOrigin
        );
        if (ownHit < 0.0) ownHit = 1.0;

        // Trace the corresponding corner on the opposite side as well. This
        // lets every invocation make the same whole-quad collapse decision.
        float oppositeSign = isLeftVertex ? 1.0 : -1.0;
        vec3 oppositeTop = topPosition + widthAxis * oppositeSign;
        vec3 oppositePosition = worldPosition + widthAxis * oppositeSign;
        vec3 oppositeTraceStart = oppositeTop + traceStartOffset;
        vec3 oppositeTraceEnd = oppositePosition + traceStartOffset;

        oppositeHit = traceFirstObstruction(
            oppositeTraceStart - VolumeOrigin,
            oppositeTraceEnd - VolumeOrigin
        );
        if (oppositeHit < 0.0) oppositeHit = 1.0;

        // Each blocked corner moves inward by the fraction of its own path
        // that lies beyond the first obstructed voxel. If the two insets meet,
        // the quad has collapsed and all four vertices are sent off-screen.
        float ownInset = (1.0 - ownHit) * vertexProgress;
        float oppositeInset = (1.0 - oppositeHit) * vertexProgress;
        if (ownInset + oppositeInset >= 1.0) {
            gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
            texCoord0 = UV0;
            vertexColor = Color;
            lightMapColor = vec2(UV2) / 256.0;
            return;
        }

        if (ownHit < 1.0) {
            // Stop this vertex at its own first obstructed voxel, then push it
            // toward the interior of the quad (left -> right, right -> left).
            float safeHit = max(0.0, ownHit - 0.001 / max(vertexProgress, 1.0e-6));
            worldPosition = mix(topPosition, worldPosition, safeHit);
            float inwardDistance = (1.0 - ownHit) * vertexProgress;
            worldPosition += widthAxis * (isLeftVertex ? inwardDistance : -inwardDistance);
        }
    }

    vec3 cameraRelativePosition = worldPosition - CameraPosition;
    gl_Position = ProjMat * ModelViewMat * vec4(cameraRelativePosition, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    lightMapColor = vec2(UV2) / 256.0;
}
