#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// Win Visuals night sky. One opaque pass: dark gradient, nebulae, stars, horizon haze and a
// procedural animated aurora. Parameters travel in the standard dynamic-transform uniforms:
//   ColorModulator = (time seconds, aurora intensity, nebula intensity, stars intensity)
//   ModelOffset    = (haze amount, star rotation angle, sky preset index)
// Presets (VisualsConfig.SkyPreset ordinal): 1 blood, 2 storm, 3 full moon, 4 cosmic (default), 5 galaxy,
// 6 black hole, 7 ancient cosmos, 8 aurora, 9 meteor shower, 10 eclipse, 11 crystal. 0 (vanilla) is not drawn.

in vec3 skyDir;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i);
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
               mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float fbm3(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise3(p);
        p = p * 2.03 + vec3(11.7, 5.3, 8.1);
        a *= 0.5;
    }
    return v;
}

vec3 rotateX(vec3 v, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
}

// Twinkling procedural stars on a 3D cell grid.
float stars(vec3 dir, float t) {
    float total = 0.0;
    for (int layer = 0; layer < 2; layer++) {
        float scale = layer == 0 ? 70.0 : 150.0;
        vec3 p = dir * scale;
        vec3 cell = floor(p);
        vec3 rnd = hash33(cell + float(layer) * 17.0);
        float present = layer == 0 ? 0.80 : 0.86;
        if (rnd.x > present) {
            vec3 pos = vec3(0.5) + (hash33(cell + 3.7) - 0.5) * 0.7;
            float d = length(fract(p) - pos);
            float size = layer == 0 ? 0.30 : 0.22;
            float star = smoothstep(size, 0.0, d);
            float twinkle = 0.65 + 0.35 * sin(t * (1.5 + rnd.y * 3.5) + rnd.z * 40.0);
            float bright = layer == 0 ? 0.45 + 0.9 * rnd.y * rnd.y : 0.25 + 0.5 * rnd.y;
            total += star * star * twinkle * bright;
        }
    }
    return total;
}

vec3 starTint(vec3 dir) {
    float h = hash31(floor(dir * 70.0));
    return mix(vec3(0.65, 0.78, 1.0), vec3(1.0, 0.92, 0.75), h);
}

// Layered curtain aurora. y is the sine of the elevation, u the azimuth as a unit vector
// (so there is no seam when the angle wraps around).
vec3 aurora(vec3 dir, float t) {
    float y = dir.y;
    if (y <= 0.0) return vec3(0.0);
    vec2 u = normalize(dir.xz + vec2(1e-4));
    vec3 col = vec3(0.0);

    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float seed = fi * 7.31;

        // Slowly breathing, wandering base height of the curtain.
        float wander = 0.07 * sin(u.x * 2.3 + u.y * 1.7 + t * 0.21 + fi * 1.9)
                     + 0.06 * noise3(vec3(u * 3.0, t * 0.07 + seed));
        float base = 0.16 + 0.13 * fi + wander;
        float d = y - base;
        if (d < -0.02) continue;

        // Bright sharp lower edge that fades out upwards.
        float edge = smoothstep(-0.015, 0.03, d);
        float fade = exp(-max(d, 0.0) * (4.8 - fi * 0.9));

        // Vertical rays: stretched noise that drifts sideways with time.
        float rays = noise3(vec3(u * (9.0 + fi * 3.0), t * 0.35 + seed));
        rays = 0.35 + 0.95 * rays * rays + 0.35 * noise3(vec3(u * 26.0, t * 0.8 + seed));
        // Patchy coverage so the curtains do not wrap the whole sky evenly.
        float coverage = smoothstep(0.30, 0.68, noise3(vec3(u * 1.7, t * 0.045 + seed * 1.3)));

        float strength = edge * fade * rays * coverage;
        // Colour: green at the base, cyan in the middle, violet / magenta at the top.
        float h = clamp(d * 3.2, 0.0, 1.0);
        vec3 c = mix(vec3(0.10, 1.00, 0.45), vec3(0.15, 0.85, 0.95), h);
        c = mix(c, vec3(0.65, 0.25, 0.95), smoothstep(0.35, 0.95, h) * 0.85);
        col += c * strength;
    }
    // Fade out near the horizon so it hangs above the terrain.
    col *= smoothstep(0.0, 0.12, y);
    return col;
}

float sq(float x) {
    return x * x;
}

// Offsets of a direction around a centre direction: x runs along the horizon, y points up.
vec2 localXY(vec3 dir, vec3 c) {
    vec3 hx = normalize(cross(vec3(0.0, 1.0, 0.0), c));
    vec3 hy = cross(c, hx);
    return vec2(dot(dir, hx), dot(dir, hy));
}

// One falling meteor per slot; every slot restarts at a new random place after its streak is over.
float meteors(vec3 dir, float t) {
    float total = 0.0;
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float period = 3.2 + fi * 0.8;
        float cyc = t / period + fi * 0.37;
        float ph = fract(cyc);
        vec3 r = hash33(vec3(floor(cyc), fi, 9.1));
        vec3 sd = normalize(vec3(r.x * 2.0 - 1.0, 0.3 + r.y * 0.65, r.z * 2.0 - 1.0));
        vec3 tv = normalize(cross(sd, vec3(0.0, 1.0, 0.0)) * (r.x > 0.5 ? 1.0 : -1.0) + vec3(0.0, -0.5, 0.0));
        tv = normalize(tv - sd * dot(tv, sd));
        vec3 nv = cross(sd, tv);
        float facing = dot(dir, sd);
        if (facing < 0.4) continue;
        float gx = dot(dir, tv) / facing;
        float gy = dot(dir, nv) / facing;
        float head = ph * 0.9 - 0.2;
        float trail = smoothstep(head - 0.28, head, gx) * step(gx, head);
        float line = smoothstep(0.0045, 0.0, abs(gy));
        float life = sin(ph * 3.14159);
        total += trail * line * life * 2.2;
        total += smoothstep(0.012, 0.0, length(vec2(gx - head, gy))) * life * 2.5;
    }
    return total;
}

void main() {
    vec3 dir = normalize(skyDir);
    float t = ColorModulator.x;
    float auroraAmt = ColorModulator.y;
    float nebulaAmt = ColorModulator.z;
    float starAmt = ColorModulator.w;
    float haze = ModelOffset.x;
    float starAngle = ModelOffset.y;
    int preset = int(ModelOffset.z + 0.5);

    // Palette of the chosen preset.
    vec3 zenith = vec3(0.004, 0.006, 0.018);
    vec3 horizonCol = vec3(0.022, 0.030, 0.070);
    vec3 groundCol = vec3(0.006, 0.008, 0.016);
    vec3 nebA = vec3(0.20, 0.06, 0.42);
    vec3 nebB = vec3(0.04, 0.22, 0.55);
    vec3 hazeCol = vec3(0.10, 0.13, 0.24);
    float nebStrength = 0.42;
    float starMul = 1.0;
    float auroraMul = 1.0;
    if (preset == 1) {
        zenith = vec3(0.020, 0.000, 0.002); horizonCol = vec3(0.30, 0.03, 0.02);
        nebA = vec3(0.55, 0.04, 0.04); nebB = vec3(0.25, 0.00, 0.10); hazeCol = vec3(0.55, 0.06, 0.04);
        nebStrength = 0.75; starMul = 0.45;
    } else if (preset == 2) {
        zenith = vec3(0.016, 0.020, 0.034); horizonCol = vec3(0.10, 0.12, 0.18);
        nebA = vec3(0.24, 0.26, 0.34); nebB = vec3(0.10, 0.12, 0.20); hazeCol = vec3(0.16, 0.19, 0.28);
        nebStrength = 1.15; starMul = 0.0; auroraMul = 0.0;
    } else if (preset == 3) {
        zenith = vec3(0.008, 0.016, 0.050); horizonCol = vec3(0.05, 0.09, 0.20);
        nebA = vec3(0.08, 0.12, 0.30); nebB = vec3(0.04, 0.10, 0.22); nebStrength = 0.25; starMul = 1.15;
    } else if (preset == 5) {
        zenith = vec3(0.006, 0.006, 0.026); horizonCol = vec3(0.020, 0.020, 0.050); nebStrength = 0.0; starMul = 1.5;
    } else if (preset == 6) {
        zenith = vec3(0.003, 0.003, 0.010); horizonCol = vec3(0.020, 0.014, 0.030); nebStrength = 0.15;
    } else if (preset == 7) {
        zenith = vec3(0.016, 0.026, 0.034); horizonCol = vec3(0.07, 0.06, 0.05);
        nebA = vec3(0.75, 0.48, 0.12); nebB = vec3(0.10, 0.42, 0.46); hazeCol = vec3(0.22, 0.16, 0.08); nebStrength = 0.55;
    } else if (preset == 8) {
        zenith = vec3(0.000, 0.010, 0.032); horizonCol = vec3(0.020, 0.060, 0.100); nebStrength = 0.10; auroraMul = 1.9;
    } else if (preset == 9) {
        zenith = vec3(0.004, 0.006, 0.024); horizonCol = vec3(0.030, 0.040, 0.090); nebStrength = 0.20; starMul = 1.2;
    } else if (preset == 10) {
        zenith = vec3(0.004, 0.004, 0.010); horizonCol = vec3(0.20, 0.085, 0.035);
        hazeCol = vec3(0.45, 0.20, 0.08); nebStrength = 0.10; starMul = 0.5;
    } else if (preset == 11) {
        zenith = vec3(0.016, 0.040, 0.120); horizonCol = vec3(0.08, 0.04, 0.20);
        nebA = vec3(0.20, 0.50, 0.90); nebB = vec3(0.60, 0.25, 0.90); nebStrength = 0.50; starMul = 1.3;
    }

    // Only the cosmic and aurora skies show the northern lights.
    if (preset != 4 && preset != 8) auroraMul = 0.0;

    float y = dir.y;
    float horizon = pow(1.0 - clamp(abs(y), 0.0, 1.0), 3.0);
    vec3 col = mix(zenith, horizonCol, horizon);
    if (y < 0.0) {
        col = mix(col, groundCol, clamp(-y * 3.0, 0.0, 1.0));
    }

    vec3 sdir = rotateX(dir, starAngle);

    if (nebulaAmt > 0.0 && nebStrength > 0.0 && y > -0.1) {
        float n = fbm3(sdir * 2.6 + vec3(t * 0.004, 0.0, 0.0));
        float n2 = fbm3(sdir * 4.2 + 31.7);
        float cloud = smoothstep(0.46, 0.92, n);
        vec3 neb = mix(nebA, nebB, n2);
        if (preset == 4 || preset == 0) {
            neb += vec3(0.35, 0.10, 0.30) * smoothstep(0.62, 0.95, n2) * cloud;
        }
        col += neb * cloud * nebStrength * nebulaAmt * smoothstep(-0.1, 0.25, y);
    }

    float band = 0.0;
    if (preset == 5) {
        // Milky way: a bright tilted band with dust lanes, a warm core and extra stars along it.
        vec3 bn = normalize(vec3(0.30, 0.80, 0.50));
        float d = dot(sdir, bn);
        band = exp(-(d / 0.17) * (d / 0.17));
        float dust = fbm3(sdir * 6.0 + 4.0);
        float lanes = smoothstep(0.50, 0.70, fbm3(sdir * 11.0 + 19.0));
        vec3 bc = mix(vec3(0.50, 0.34, 0.80), vec3(0.95, 0.55, 0.75), fbm3(sdir * 3.0 + 7.0));
        col += band * (0.35 + 0.9 * dust) * bc * 0.55 * (1.0 - 0.65 * lanes) * starAmt;
        float core = exp(-sq(dot(sdir, normalize(vec3(0.62, 0.0, -0.78))) * 3.2 - 3.2) * 0.5);
        col += vec3(1.0, 0.82, 0.62) * band * core * 0.35 * starAmt;
    }

    if (starAmt > 0.0 && y > -0.05 && starMul > 0.0) {
        float s = stars(sdir, t);
        s *= 1.0 + band * 2.2;
        col += starTint(sdir) * s * starAmt * starMul * smoothstep(-0.05, 0.08, y);
    }

    if (auroraAmt > 0.0 && auroraMul > 0.0) {
        col += aurora(dir, t) * auroraAmt * auroraMul * 0.9;
    }

    if (haze > 0.0) {
        col += hazeCol * exp(-max(y, 0.0) * 8.0) * haze * 0.55;
    }

    if (preset == 1 || preset == 3 || preset == 10) {
        // Moon discs. They stay at a fixed place in the sky.
        vec3 moonDir = normalize(vec3(0.45, 0.50, -0.74));
        float ang = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
        float r = preset == 3 ? 0.115 : (preset == 1 ? 0.10 : 0.085);
        float disc = smoothstep(r + 0.004, r - 0.004, ang);
        if (preset == 3) {
            float cr = fbm3(dir * 38.0);
            col += vec3(0.30, 0.38, 0.62) * exp(-max(ang - r, 0.0) * 7.0) * 0.55;
            col = mix(col, vec3(0.94, 0.94, 0.88) * (0.80 + 0.35 * cr), disc);
        } else if (preset == 1) {
            col += vec3(0.65, 0.05, 0.03) * exp(-max(ang - r, 0.0) * 6.0) * 0.8;
            float cr = fbm3(dir * 30.0);
            col = mix(col, vec3(0.85, 0.06, 0.04) * (0.75 + 0.4 * cr), disc);
        } else {
            float k = max(ang - r, 0.0);
            col += vec3(1.0, 0.86, 0.58) * exp(-k * 20.0) * 0.85 * step(r, ang);
            col += vec3(0.9, 0.5, 0.2) * exp(-k * 5.0) * 0.30;
            col += vec3(1.0) * exp(-sq(k / 0.004)) * 1.3;
            col = mix(col, vec3(0.0), disc);
        }
    }

    if (preset == 2) {
        // Lightning: random flashes light the clouds, now and then a bolt strikes.
        float cell = floor(t * 0.55);
        float h = hash21(vec2(cell, 3.7));
        float phase = fract(t * 0.55);
        float flash = h > 0.42 ? exp(-phase * 9.0) * (0.65 + 0.35 * sin(phase * 70.0)) : 0.0;
        col += vec3(0.26, 0.30, 0.46) * flash * (0.5 + 0.8 * smoothstep(0.0, 0.7, y));
        float az = atan(dir.z, dir.x);
        float target = (hash21(vec2(cell, 8.1)) * 2.0 - 1.0) * 3.14159;
        float da = az - target;
        da = da - 6.28318 * floor((da + 3.14159) / 6.28318);
        float wob = 0.03 * sin(y * 34.0 + h * 50.0) + 0.015 * sin(y * 83.0 + h * 11.0);
        float bolt = smoothstep(0.012, 0.0, abs(da - wob)) * step(0.06, y) * step(y, 0.8);
        col += vec3(0.75, 0.82, 1.0) * bolt * flash * 2.2;
    }

    if (preset == 6) {
        // Black hole: a dark disc, a bright photon ring, a lensed accretion disc.
        vec3 bh = normalize(vec3(0.45, 0.38, -0.81));
        float cd = dot(dir, bh);
        float ang = acos(clamp(cd, -1.0, 1.0));
        float r0 = 0.115;
        if (cd > 0.0) {
            vec2 l = localXY(dir, bh);
            float ring = exp(-sq((ang - r0 * 1.45) / 0.022));
            float halo = exp(-sq((ang - r0 * 1.45) / 0.085));
            float doppler = 0.65 + 0.45 * smoothstep(-0.2, 0.2, l.x);
            col += vec3(1.0, 0.62, 0.22) * ring * 1.5 * doppler;
            col += vec3(1.0, 0.42, 0.12) * halo * 0.22;
            float streak = exp(-sq(l.y / 0.011)) * exp(-sq(l.x / 0.34)) * smoothstep(r0 * 0.9, r0 * 1.3, abs(l.x));
            col += vec3(1.0, 0.82, 0.55) * streak * 1.3 * doppler;
            col *= 1.0 - smoothstep(r0, r0 - 0.006, ang);
        }
    }

    if (preset == 7) {
        // Ringed gas giant with a warm lit side.
        vec3 pd = normalize(vec3(-0.50, 0.32, -0.80));
        float cd = dot(dir, pd);
        if (cd > 0.0) {
            vec2 l = localXY(dir, pd) / 0.16;
            float rr = length(l);
            vec2 q = vec2(l.x / 2.3, (l.y + l.x * 0.18) / 0.42);
            float rg = length(q);
            float ring = exp(-sq((rg - 1.0) / 0.10)) * 0.8 + exp(-sq((rg - 0.78) / 0.05)) * 0.5
                       + exp(-sq((rg - 1.2) / 0.035)) * 0.4;
            bool onDisc = rr < 1.0;
            bool behind = (l.y + l.x * 0.18) > 0.0;
            if (!(onDisc && behind)) col += vec3(0.85, 0.72, 0.50) * ring * 0.7;
            if (onDisc) {
                vec3 nrm = vec3(l, sqrt(max(1.0 - rr * rr, 0.0)));
                float lit = max(0.08, dot(nrm, normalize(vec3(-0.55, 0.35, 0.75))));
                float bandv = 0.80 + 0.20 * sin(l.y * 13.0 + 3.0 * noise3(vec3(l * 2.0, 1.0)));
                col = mix(col, vec3(0.80, 0.55, 0.26) * lit * bandv, smoothstep(1.0, 0.97, rr));
            }
        }
    }

    if (preset == 9) {
        col += meteors(dir, t) * vec3(1.0, 0.92, 0.78) * starAmt;
    }

    if (preset == 11) {
        // Crystal facets: a voronoi lattice whose edges shimmer.
        vec3 p = sdir * 5.0;
        vec3 ip = floor(p);
        float f1 = 9.0;
        float f2 = 9.0;
        vec3 best = vec3(0.0);
        for (int k = 0; k < 27; k++) {
            vec3 o = vec3(float(k % 3) - 1.0, float((k / 3) % 3) - 1.0, float(k / 9) - 1.0);
            vec3 cid = ip + o;
            vec3 c = cid + hash33(cid);
            float d = length(p - c);
            if (d < f1) { f2 = f1; f1 = d; best = cid; } else if (d < f2) { f2 = d; }
        }
        float edge = exp(-(f2 - f1) * 26.0);
        float shimmer = 0.6 + 0.4 * sin(t * 1.3 + hash31(best) * 40.0);
        col += vec3(0.45, 0.72, 1.0) * edge * 0.30 * shimmer * smoothstep(-0.1, 0.2, y);
        col += vec3(0.20, 0.30, 0.55) * (hash31(best) - 0.5) * 0.10 * smoothstep(-0.1, 0.2, y);
    }

    // Soft tone mapping keeps bright aurora from clipping harshly.
    col = 1.0 - exp(-col * 1.5);
    fragColor = vec4(col, 1.0);
}
