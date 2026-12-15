#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

in vec4 texProj0;
out vec4 fragColor;

void main() {
    vec4 sky = textureProj(Sampler0, texProj0);
    vec2 weatherUv = gl_FragCoord.xy / vec2(textureSize(Sampler1, 0));
    vec4 weather = texture(Sampler1, weatherUv);

    // Weather is rendered with alpha blending so premultiply it's RGB
    fragColor = vec4(weather.rgb + sky.rgb * (1.0 - weather.a), sky.a);
}