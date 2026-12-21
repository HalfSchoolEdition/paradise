#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler2;

in vec2 texCoord0;
in vec4 vertexColor;
in vec2 lightMapColor;

out vec4 fragColor;

void main() {
    vec4 weatherColor = texture(Sampler0, texCoord0) * vertexColor;
    vec3 lightColor = texture(Sampler2, lightMapColor).rgb;
    fragColor = vec4(weatherColor.rgb * lightColor, weatherColor.a);
}
