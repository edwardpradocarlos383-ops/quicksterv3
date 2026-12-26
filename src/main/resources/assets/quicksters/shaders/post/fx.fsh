#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D DataSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

vec4 data(int x, int y) {
    return texelFetch(DataSampler, ivec2(x, y), 0);
}

float word(float high, float low) {
    return (floor(high * 255.0 + 0.5) * 256.0 + floor(low * 255.0 + 0.5));
}

vec2 point(int x, int y) {
    vec4 d = data(x, y);
    return vec2(word(d.r, d.g), word(d.b, d.a)) / 65535.0 * 2.0 - 0.5;
}

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    vec4 g0 = data(0, 0);
    vec4 g1 = data(1, 0);
    vec4 g2 = data(2, 0);
    vec4 g3 = data(3, 0);

    float vib = g0.r;
    float quick = g0.g;
    float rew = g0.b;
    float tunnel = g1.r;
    float dodge = (g1.g * 255.0 - 128.0) / 127.0;
    float dir = floor((g1.b * 255.0 - 128.0) / 127.0 + 0.5);
    float pulse = g1.a;
    float time = word(g2.r, g2.g) / 100.0;
    bool firstPerson = g2.b > 0.5;
    int trailCount = int(g3.r * 255.0 + 0.5);
    int waveCount = int(g3.g * 255.0 + 0.5);
    int hazeCount = int(g3.b * 255.0 + 0.5);

    vec2 uv = texCoord;
    float aspect = OutSize.x / OutSize.y;
    vec2 scale = vec2(aspect, 1.0);
    vec2 p = uv * scale;
    vec2 centered = (uv - 0.5) * scale;
    float radius = length(centered);
    vec2 radial = centered / max(radius, 0.0001);
    float edge = smoothstep(0.18, 0.85, radius);

    vec2 offset = vec2(0.0);
    float aberration = 0.0;
    float white = 0.0;

    // ---- Rastro da supervelocidade: o ar sendo cortado ----
    float best = 10.0;
    float bestStrength = 0.0;
    float bestAlong = 0.0;
    float bestWidth = 0.0;
    vec2 bestNormal = vec2(0.0);

    for (int i = 1; i < trailCount; i++) {
        vec4 info = data(i * 2 + 1, 1);
        if (info.b > 0.5) {
            continue;
        }
        vec4 before = data((i - 1) * 2 + 1, 1);
        vec2 a = point((i - 1) * 2, 1) * scale;
        vec2 b = point(i * 2, 1) * scale;
        vec2 ab = b - a;
        float len2 = max(dot(ab, ab), 0.000001);
        float t = clamp(dot(p - a, ab) / len2, 0.0, 1.0);
        vec2 diff = p - (a + ab * t);
        float width = max(mix(before.r, info.r, t) * 0.25, 0.004);
        float d = length(diff) / width;

        if (d < best) {
            vec2 normal = normalize(vec2(-ab.y, ab.x) + vec2(0.000001));
            best = d;
            bestStrength = mix(before.g, info.g, t);
            bestAlong = float(i) + t;
            bestWidth = width;
            bestNormal = normal * sign(dot(diff, normal) + 0.000001);
        }
    }

    if (best < 1.8) {
        float body = smoothstep(1.8, 0.0, best) * bestStrength;
        float ripple = sin(best * 9.0 - time * 28.0 + noise(vec2(bestAlong * 5.0, time * 6.0)) * 6.0);
        offset += bestNormal / scale * ripple * body * bestWidth * 0.55;
        offset.x += (noise(p * 40.0 + vec2(time * 14.0, 0.0)) - 0.5) * body * bestWidth * 0.35;
        aberration += body * 0.008;
        white += exp(-best * best * 5.0) * bestStrength * 0.26;

        // Filamentos finos e quase brancos serpenteando no rastro.
        float side = best * sign(dot(bestNormal, vec2(0.7, 0.71)));
        for (int k = 0; k < 3; k++) {
            float wander = (noise(vec2(bestAlong * 3.0 - time * 11.0, float(k) * 7.3)) - 0.5) * 1.9;
            white += smoothstep(0.11, 0.0, abs(side - wander)) * bestStrength * 0.42;
        }
    }

    // ---- Ondas de choque (ativação, aceleração, esquiva) ----
    for (int i = 0; i < waveCount; i++) {
        vec2 c = point(i * 2, 2) * scale;
        vec4 info = data(i * 2 + 1, 2);
        float r = info.r * 2.0;
        vec2 diff = p - c;
        float d = length(diff);
        float thickness = 0.018 + r * 0.09;
        float x = (d - r) / thickness;
        float ring = exp(-x * x) * info.g;
        offset -= diff / max(d, 0.0001) / scale * ring * x * 0.06;
        aberration += ring * 0.008;
        white += ring * 0.13;
    }

    // ---- Calor/tremor em volta de quem vibra ----
    for (int i = 0; i < hazeCount; i++) {
        vec2 c = point(i * 2, 3) * scale;
        vec4 info = data(i * 2 + 1, 3);
        vec2 q = (p - c) / max(info.rg, vec2(0.005));
        float m = smoothstep(1.4, 0.3, length(q)) * info.b;
        offset.x += sin(uv.y * 260.0 + time * (55.0 + info.b * 90.0)) * m * info.g * 0.028;
        offset.y += (noise(p * 55.0 + time * 17.0) - 0.5) * m * info.g * 0.018;
        aberration += m * 0.006;
    }

    // ---- Vibração do próprio jogador ----
    if (vib > 0.0) {
        float own = firstPerson ? 1.0 : 0.3;
        float shake = vib * own;
        offset += vec2(sin(time * 97.0), cos(time * 131.0)) * shake * 0.0022;
        float band = noise(vec2(floor(uv.y * 110.0), floor(time * 45.0)));
        offset.x += (band - 0.5) * shake * (0.004 + edge * 0.018);
        aberration += shake * (0.002 + edge * 0.01);
    }

    // ---- Dentro do Quickmind / rebobinando ----
    float warp = max(quick, rew);
    if (warp > 0.0) {
        offset += centered / scale * sin(time * 1.4) * 0.004 * quick;
        aberration += warp * radius * radius * 0.009;
        if (quick > 0.0 && pulse < 1.0) {
            float r = pulse * 1.5;
            float x = (radius - r) / 0.09;
            float ring = exp(-x * x) * (1.0 - pulse);
            offset -= radial / scale * ring * x * 0.09;
            aberration += ring * 0.03;
            white += ring * 0.5 + pow(1.0 - pulse, 4.0) * 0.6;
        }
    }
    if (rew > 0.0) {
        // Ondas correm para dentro ao voltar e para fora ao avançar.
        float flow = dir == 0.0 ? 0.0 : -dir;
        float ripple = sin(radius * 38.0 - time * 13.0 * flow);
        offset += radial / scale * ripple * edge * rew * 0.007;
        float swirl = rew * edge * (0.025 + 0.012 * sin(time * 2.0)) * (dir > 0.0 ? -1.0 : 1.0);
        offset += vec2(-radial.y, radial.x) / scale * swirl * abs(dir);
        float tear = step(0.93, noise(vec2(floor(uv.y * 48.0), floor(time * 14.0))));
        offset.x += tear * rew * abs(dir) * 0.035;
    }

    // Viajante do tempo: parado, mas o corpo sente a corrida.
    float running = rew * tunnel;
    offset += vec2(sin(time * 7.0) * 0.004, abs(sin(time * 14.0)) * 0.008 - 0.004) * running;

    vec2 base = uv + offset;
    vec2 split = radial / scale * aberration;
    if (rew > 0.0) {
        split.x += rew * abs(dir) * 0.004;
    }

    vec3 color;
    color.r = texture(InSampler, base + split).r;
    color.g = texture(InSampler, base).g;
    color.b = texture(InSampler, base - split).b;

    // Visão dupla da vibração.
    if (vib > 0.0) {
        vec2 ghost = vec2(sin(time * 71.0), sin(time * 53.0) * 0.3) * vib * (firstPerson ? 0.011 : 0.003);
        vec3 doubled = (texture(InSampler, base + ghost).rgb + texture(InSampler, base - ghost).rgb) * 0.5;
        color = mix(color, doubled, 0.5);
    }

    // Borrão radial de túnel na supervelocidade.
    float blur = max(tunnel * edge * 0.09, warp * edge * 0.025);
    if (blur > 0.0005) {
        vec3 sum = color;
        for (int i = 1; i <= 9; i++) {
            sum += texture(InSampler, base - radial / scale * blur * float(i) / 9.0).rgb;
        }
        color = mix(color, sum / 10.0, edge);
    }

    // Rastro lateral da esquiva.
    if (abs(dodge) > 0.02) {
        vec3 sum = color;
        for (int i = 1; i <= 6; i++) {
            sum += texture(InSampler, base + vec2(dodge * 0.011 * float(i), 0.0)).rgb;
        }
        color = mix(color, sum / 7.0, min(0.8, abs(dodge)));
        aberration += abs(dodge) * 0.01;
    }

    if (tunnel > 0.0) {
        float angle = atan(centered.y, centered.x);
        float lane = noise(vec2(angle * 42.0, floor(time * 24.0)));
        float streak = smoothstep(0.72, 0.95, lane) * noise(vec2(radius * 9.0 - time * 16.0, angle * 30.0));
        white += streak * edge * tunnel * 0.55;
    }

    // ---- Cor de "flashtime" ----
    if (warp > 0.0) {
        float lum = dot(color, vec3(0.299, 0.587, 0.114));
        vec3 graded = mix(color, vec3(lum), 0.68);
        vec3 shadows = mix(vec3(0.52, 0.72, 1.28), vec3(0.78, 0.56, 1.3), rew);
        vec3 lights = vec3(1.04, 0.99, 0.9);
        graded *= mix(shadows, lights, smoothstep(0.12, 0.78, lum));
        graded = (graded - 0.45) * 1.16 + 0.43;
        // Brilho ao redor das partes claras.
        vec3 bloom = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            bloom += max(texture(InSampler, base + vec2(cos(a), sin(a)) / scale * 0.012).rgb - 0.68, 0.0);
        }
        graded += bloom * vec3(0.12, 0.16, 0.28);
        graded *= 1.0 - smoothstep(0.35, 1.05, radius) * 0.62;
        color = mix(color, graded, warp);

        // Partículas de poeira quase paradas no ar.
        vec2 cell = p * 26.0 + vec2(time * 0.09, time * -0.05);
        vec2 id = floor(cell);
        float speck = step(0.92, hash(id)) * smoothstep(0.12, 0.0, length(fract(cell) - vec2(hash(id + 3.0), hash(id + 9.0)) * 0.7 - 0.15));
        color += vec3(0.75, 0.85, 1.0) * speck * warp * 0.55;

        // Eletricidade presa nas bordas da visão.
        float flick = floor(time * 9.0);
        for (int k = 0; k < 4; k++) {
            float seed = float(k) * 17.0 + flick;
            if (hash(vec2(seed, 2.0)) < 0.55) {
                continue;
            }
            bool vertical = k < 2;
            float along = vertical ? uv.y : uv.x;
            float across = vertical ? (k == 0 ? uv.x : 1.0 - uv.x) : (k == 2 ? uv.y : 1.0 - uv.y);
            float jag = (noise(vec2(along * 11.0, seed)) - 0.5) * 0.07 + (noise(vec2(along * 47.0, seed)) - 0.5) * 0.022;
            float d = abs(across - 0.055 - jag);
            float window = smoothstep(0.25, 0.0, abs(along - hash(vec2(seed, 5.0))));
            vec3 bolt = mix(vec3(0.5, 0.65, 1.0), vec3(1.0, 0.86, 0.45), step(0.5, hash(vec2(seed, 8.0))));
            color += (bolt * exp(-d * 260.0) * 0.7 + vec3(1.0) * smoothstep(0.0022, 0.0, d)) * window * warp;
        }
    }

    if (rew > 0.0) {
        float angle = atan(centered.y, centered.x);
        float spoke = smoothstep(0.9, 1.0, sin(angle * 12.0 + time * 3.0 * -dir));
        color += vec3(0.45, 0.3, 0.75) * spoke * edge * rew * 0.2 * abs(dir);
        color *= 1.0 - rew * 0.07 * step(0.5, fract(uv.y * OutSize.y * 0.25 + time * 6.0 * -dir));
    }

    // Força de aceleração: raios azuis e dourados girando em volta.
    if (running > 0.0) {
        float angle = atan(centered.y, centered.x);
        for (int k = 0; k < 7; k++) {
            float jag = (noise(vec2(radius * 14.0 - time * 9.0, float(k) * 5.7 + floor(time * 12.0))) - 0.5) * 0.55;
            float turn = float(k) * 0.8976 + time * 1.6 + radius * 2.2 + jag;
            float d = abs(sin((angle - turn) * 0.5)) * radius * 2.0;
            vec3 bolt = k % 2 == 0 ? vec3(0.45, 0.65, 1.0) : vec3(1.0, 0.82, 0.35);
            float mask = smoothstep(0.22, 0.6, radius) * running;
            color += (bolt * exp(-d * 85.0) * 0.65 + vec3(1.0) * smoothstep(0.006, 0.0, d) * 0.8) * mask;
        }
    }

    if (vib >= 0.99 && firstPerson) {
        float lum = dot(color, vec3(0.299, 0.587, 0.114));
        color = mix(color, vec3(lum) * vec3(0.85, 1.08, 1.15), 0.45);
        color += vec3(0.2, 0.75, 0.9) * edge * (0.07 + 0.05 * sin(time * 40.0));
    }

    color = mix(color, vec3(0.93, 0.97, 1.0), clamp(white, 0.0, 0.85));
    fragColor = vec4(color, 1.0);
}
