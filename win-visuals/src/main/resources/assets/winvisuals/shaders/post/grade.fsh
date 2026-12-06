#version 330

// Win Visuals colour grading, one pass over the finished world picture (before the HUD).
//   Grade = (saturation, contrast, vignette strength, bloom strength)
//   Tint  = (red, green, blue multiplier, sharpen strength)
// Cosmetic only: the tint multipliers never exceed 1, contrast pivots on mid grey and darkens the
// shadows, bloom only spreads light that is already bright. Dark areas are never lifted.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GradeConfig {
    vec4 Grade;
    vec4 Tint;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 px = 1.0 / InSize;
    vec3 c = texture(InSampler, texCoord).rgb;

    if (Tint.w > 0.0) {
        vec3 around = texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb
            + texture(InSampler, texCoord - vec2(px.x, 0.0)).rgb
            + texture(InSampler, texCoord + vec2(0.0, px.y)).rgb
            + texture(InSampler, texCoord - vec2(0.0, px.y)).rgb;
        c += (c - around * 0.25) * Tint.w * 1.5;
    }

    if (Grade.w > 0.0) {
        float scale = max(1.0, InSize.y / 540.0);
        vec3 glow = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float a = 6.2831853 * float(i) / 8.0;
            float r = (i % 2 == 0 ? 5.0 : 11.0) * scale;
            vec3 s = texture(InSampler, texCoord + vec2(cos(a), sin(a)) * r * px).rgb;
            glow += max(s - vec3(0.72), vec3(0.0));
        }
        c += glow * 0.125 * Grade.w * 2.5;
    }

    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(lum), c, Grade.x);
    c = (c - 0.5) * Grade.y + 0.5;
    c *= Tint.rgb;

    float d = distance(texCoord, vec2(0.5)) * 1.4142;
    c *= 1.0 - Grade.z * smoothstep(0.35, 1.0, d);

    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
