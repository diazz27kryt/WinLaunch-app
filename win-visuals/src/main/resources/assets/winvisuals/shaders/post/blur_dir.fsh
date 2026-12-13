#version 330

// Win Visuals motion blur: averages the picture along a short line, which looks like the
// camera turning fast. Dir = (x step, y step) in picture units for the whole blur length.
// It only softens the picture; it never brightens, reveals or changes what is visible.

uniform sampler2D InSampler;

layout(std140) uniform BlurConfig {
    vec4 Dir;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -4; i <= 4; i++) {
        float t = float(i) / 4.0;
        float w = 1.0 - 0.55 * abs(t);
        vec2 uv = clamp(texCoord + Dir.xy * t * 0.5, vec2(0.001), vec2(0.999));
        sum += texture(InSampler, uv).rgb * w;
        total += w;
    }
    fragColor = vec4(sum / total, 1.0);
}
