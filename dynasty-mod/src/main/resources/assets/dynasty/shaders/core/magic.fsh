#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec2 texCoord0;
layout(location = 3) in vec4 vertexColor;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif
    return color;
}

void main() {
    vec4 texel = texture(Sampler0, texCoord0);
    #if defined(BURNING)
    // Red is heat, green the light on the smoke: soot, then a dark glow, then the colour of the fire, then its heart.
    vec3 body = vertexColor.rgb;
    vec3 gas = vec3(0.17, 0.155, 0.15) * (0.45 + texel.g);
    gas = mix(gas, pow(body, vec3(1.6)) * 0.62, smoothstep(0.02, 0.2, texel.r));
    gas = mix(gas, body, smoothstep(0.16, 0.5, texel.r));
    gas = mix(gas, body * 0.3 + 0.7, smoothstep(0.45, 0.95, texel.r));
    vec4 color = vec4(gas, texel.a * vertexColor.a) * ColorModulator;
    #elif defined(COLD)
    vec4 color = vec4(vertexColor.rgb * (0.62 + 0.62 * texel.g), texel.a * vertexColor.a) * ColorModulator;
    #else
    vec4 color = texel * vertexColor * ColorModulator;
    #endif
    // Light and smoke thin out in fog instead of taking its colour.
    color.a *= 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    if (color.a < 0.004) {
        discard;
    }
    #ifdef HOT
    // The heart of a light burns out towards white.
    color.rgb = mix(color.rgb, vec3(1.0), smoothstep(0.7, 1.0, color.a) * 0.6);
    #endif
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
