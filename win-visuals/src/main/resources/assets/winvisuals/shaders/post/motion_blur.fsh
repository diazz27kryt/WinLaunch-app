#version 330

// Win Visuals motion blur. Dir.xy is how far the picture moved this frame (in picture units) because
// the camera turned. The picture is averaged along that line; nothing from earlier frames is used.

uniform sampler2D InSampler;

layout(std140) uniform BlurConfig {
    vec4 Dir;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -6; i <= 6; i++) {
        float t = float(i) / 6.0;
        float w = 1.0 - 0.6 * abs(t);
        vec2 uv = clamp(texCoord + Dir.xy * t * 0.5, vec2(0.002), vec2(0.998));
        sum += texture(InSampler, uv).rgb * w;
        total += w;
    }
    fragColor = vec4(sum / total, 1.0);
}
