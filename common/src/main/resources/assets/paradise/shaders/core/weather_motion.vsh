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

bool isBlocked(vec3 worldPosition) {
    vec3 localPosition = worldPosition - VolumeOrigin;

    // Above the build ceiling there is no obstruction. Below the dimension's
    // floor, or outside the horizontal working volume, fail closed.
    if (localPosition.y >= VolumeSize.y) return false;
    if (localPosition.y < 0.0) return true;
    if (localPosition.x < 0.0 || localPosition.z < 0.0
            || localPosition.x >= VolumeSize.x || localPosition.z >= VolumeSize.z) {
        return true;
    }

    ivec3 voxel = ivec3(floor(localPosition));
    if (all(equal(voxel, SourceBlock))) return false;
    return texelFetch(Sampler1, voxel, 0).r > 0.5;
}

void main() {
    vec3 worldPosition = Position + CameraPosition;
    float verticalDistance = clamp(TopY - worldPosition.y, 0.0, VerticalSpan);
    vec3 topPosition = vec3(
        worldPosition.x - FallDirection.x * verticalDistance,
        TopY,
        worldPosition.z - FallDirection.y * verticalDistance
    );
    vec3 trajectory = worldPosition - topPosition;

    float maxAxisDistance = max(abs(trajectory.x), max(abs(trajectory.y), abs(trajectory.z)));
    int steps = clamp(int(ceil(maxAxisDistance * 2.0)), 1, 192);
    float previous = 0.0;
    float hit = 1.0;
    bool foundHit = isBlocked(topPosition);

    if (foundHit) {
        hit = 0.0;
    } else {
        for (int i = 1; i <= 192; ++i) {
            if (i > steps) break;
            float sampleProgress = float(i) / float(steps);
            if (isBlocked(topPosition + trajectory * sampleProgress)) {
                float low = previous;
                float high = sampleProgress;

                for (int j = 0; j < 6; ++j) {
                    float middle = (low + high) * 0.5;
                    if (isBlocked(topPosition + trajectory * middle)) {
                        high = middle;
                    } else {
                        low = middle;
                    }
                }

                hit = max(0.0, low - 0.002);
                foundHit = true;
                break;
            }
            previous = sampleProgress;
        }
    }

    if (foundHit) {
        worldPosition = topPosition + trajectory * hit;
    }

    vec3 cameraRelativePosition = worldPosition - CameraPosition;
    gl_Position = ProjMat * ModelViewMat * vec4(cameraRelativePosition, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    lightMapColor = vec2(UV2) / 256.0;
}
