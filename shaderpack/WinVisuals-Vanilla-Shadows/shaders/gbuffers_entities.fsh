#version 120

#define SHADOWS // Sun and moon shadows
#define SHADOW_SOFT // Soft shadow edges (9 samples, heavier)
const int shadowMapResolution = 2048; // [1024 1536 2048 3072]
const float shadowDistance = 96.0; // [48.0 64.0 96.0 128.0 192.0]
const float sunPathRotation = 30.0;

uniform sampler2D texture;
uniform sampler2D lightmap;
uniform sampler2D shadowtex1;
uniform mat4 gbufferModelViewInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform float rainStrength;
uniform vec4 entityColor;

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 viewNormal;
varying vec3 viewPos;

vec2 distort(vec2 p) {
    return p / (length(p) * 0.85 + 0.15);
}

float lit(vec3 sc, float bias) {
    return step(sc.z - bias, texture2D(shadowtex1, sc.xy).r);
}

void main() {
    vec4 color = texture2D(texture, texcoord) * glcolor;
    if (color.a < 0.1) discard;
    color.rgb = mix(color.rgb, entityColor.rgb, entityColor.a);

    color.rgb *= texture2D(lightmap, lmcoord).rgb;

    // How strongly the sun (or moon) casts here: needs open sky, daylight and no heavy rain.
    float sunUp = dot(normalize(sunPosition), normalize(upPosition));
    float day = smoothstep(-0.05, 0.25, sunUp);
    float skyL = smoothstep(0.55, 0.95, lmcoord.y);
    float strength = skyL * day * (1.0 - rainStrength * 0.8);

    vec3 L = normalize(shadowLightPosition);
    float nl = length(viewNormal);
    vec3 N = nl > 0.001 ? viewNormal / nl : L;
    float ndl = dot(N, L);
    float shadow = 1.0;

#ifdef SHADOWS
    if (strength > 0.01) {
        vec3 p = viewPos + N * 0.08;
        vec3 feet = (gbufferModelViewInverse * vec4(p, 1.0)).xyz;
        vec4 sp = shadowProjection * (shadowModelView * vec4(feet, 1.0));
        sp.xyz /= sp.w;
        sp.xy = distort(sp.xy);
        sp.xyz = sp.xyz * 0.5 + 0.5;
        float bias = 0.0006 + 0.0016 * (1.0 - clamp(ndl, 0.0, 1.0));
        float s = 1.0;
        if (sp.x > 0.0 && sp.x < 1.0 && sp.y > 0.0 && sp.y < 1.0 && sp.z < 1.0) {
            float texel = 1.0 / float(shadowMapResolution);
#ifdef SHADOW_SOFT
            s = 0.0;
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    s += lit(vec3(sp.xy + vec2(float(x), float(y)) * texel * 1.25, sp.z), bias);
                }
            }
            s /= 9.0;
#else
            s = lit(sp.xyz, bias);
#endif
        }
        float dist = length(feet.xz) / shadowDistance;
        shadow = mix(s, 1.0, smoothstep(0.8, 1.0, dist));
        shadow = min(shadow, smoothstep(0.0, 0.2, ndl) * 0.85 + 0.15);
    }
#endif

    float shaded = strength * (1.0 - shadow);
    float sunny = strength * shadow;
    color.rgb *= 1.0 - 0.42 * shaded;
    color.rgb *= mix(vec3(1.0), vec3(0.88, 0.94, 1.05), shaded);
    color.rgb *= vec3(1.0 + 0.05 * sunny, 1.0 + 0.02 * sunny, 1.0 - 0.04 * sunny);

    // Vanilla fog (also covers water, lava and blindness).
    float fs = gl_Fog.start;
    float fe = gl_Fog.end;
    if (fe > fs && fe > 0.0) {
        float f = clamp((fe - length(viewPos)) / (fe - fs), 0.0, 1.0);
        color.rgb = mix(gl_Fog.color.rgb, color.rgb, f);
    }

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color.rgb, color.a);
}
