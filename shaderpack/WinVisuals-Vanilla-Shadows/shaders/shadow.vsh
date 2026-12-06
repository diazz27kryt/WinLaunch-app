#version 120

#define SHADOWS // Sun and moon shadows
#define SHADOW_SOFT // Soft shadow edges (9 samples, heavier)
const int shadowMapResolution = 2048; // [1024 1536 2048 3072]
const float shadowDistance = 96.0; // [48.0 64.0 96.0 128.0 192.0]
const float sunPathRotation = 30.0;

varying vec2 texcoord;
varying vec4 glcolor;

void main() {
    gl_Position = ftransform();
    gl_Position.xy = gl_Position.xy / (length(gl_Position.xy) * 0.85 + 0.15);
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    glcolor = gl_Color;
}
