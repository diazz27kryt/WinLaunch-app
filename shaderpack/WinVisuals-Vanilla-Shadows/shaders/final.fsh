#version 120

#define SATURATION 1.10 // [1.00 1.05 1.10 1.20 1.30]

uniform sampler2D colortex0;

varying vec2 texcoord;

void main() {
    vec3 c = texture2D(colortex0, texcoord).rgb;
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(l), c, SATURATION);
    gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
