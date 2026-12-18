#version 150

uniform sampler2D Sampler0;

in vec4 texProj0;
out vec4 fragColor;

void main() {
    fragColor = textureProj(Sampler0, texProj0);
}