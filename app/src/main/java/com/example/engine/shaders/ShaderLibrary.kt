package com.example.engine.shaders

import android.opengl.GLES30
import android.util.Log

class ShaderLibrary {
    val worldProgram: Int
    val glassProgram: Int
    val terrainProgram: Int
    val waterProgram: Int
    val skyProgram: Int

    init {
        worldProgram = createProgram(WORLD_VS, WORLD_FS)
        glassProgram = createProgram(GLASS_VS, GLASS_FS)
        terrainProgram = createProgram(TERRAIN_VS, TERRAIN_FS)
        waterProgram = createProgram(WATER_VS, WATER_FS)
        skyProgram = createProgram(SKY_VS, SKY_FS)
    }

    fun release() {
        GLES30.glDeleteProgram(worldProgram)
        GLES30.glDeleteProgram(glassProgram)
        GLES30.glDeleteProgram(terrainProgram)
        GLES30.glDeleteProgram(waterProgram)
        GLES30.glDeleteProgram(skyProgram)
    }

    private fun createProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog)
            Log.e("ShaderLibrary", "Link error: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            Log.e("ShaderLibrary", "Compile error ($type): $log")
        }
        return shader
    }

    companion object {
        private const val WORLD_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNorm;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aJoints;
layout(location = 4) in vec4 aWeights;

uniform mat4 uMvp;
uniform mat4 uModel;
uniform int uUseSkinning;
uniform mat4 uJointMatrices[54];
uniform float uTime;
uniform float uWindStrength;
uniform float uModelHeight;

out vec3 vWorldPos;
out vec3 vWorldNorm;
out vec2 vUv;

void main() {
    vec4 localPos = vec4(aPos, 1.0);
    vec3 localNorm = aNorm;

    if (uUseSkinning == 1) {
        ivec4 j = ivec4(clamp(aJoints, vec4(0.0), vec4(53.0)));
        mat4 skinMat = aWeights.x * uJointMatrices[j.x]
                     + aWeights.y * uJointMatrices[j.y]
                     + aWeights.z * uJointMatrices[j.z]
                     + aWeights.w * uJointMatrices[j.w];
        localPos = skinMat * localPos;
        localNorm = mat3(skinMat) * localNorm;
    }

    if (uWindStrength > 0.001) {
        float hFactor = clamp(localPos.y / max(0.5, uModelHeight), 0.0, 1.2);
        float sway = sin(uTime * 1.9 + localPos.x * 1.3 + localPos.z * 0.9) * uWindStrength * hFactor * hFactor;
        float flutter = cos(uTime * 3.4 + localPos.y * 2.1 + localPos.z) * (uWindStrength * 0.35) * hFactor;
        localPos.x += sway + flutter;
        localPos.z += flutter * 0.65;
    }

    vec4 worldPos = uModel * localPos;
    vWorldPos = worldPos.xyz;
    vWorldNorm = normalize(mat3(uModel) * localNorm);
    vUv = aUv;
    gl_Position = uMvp * localPos;
}
"""

        private const val WORLD_FS = """#version 300 es
precision mediump float;

in vec3 vWorldPos;
in vec3 vWorldNorm;
in vec2 vUv;

uniform vec4 uBaseColor;
uniform float uMetallic;
uniform float uRoughness;
uniform int uHasTexture;
uniform sampler2D uTexture;
uniform float uAlphaCutoff;
uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform float uEmissiveBoost;

out vec4 fragColor;

void main() {
    vec4 texCol = (uHasTexture == 1) ? texture(uTexture, vUv) : vec4(1.0);
    if (uAlphaCutoff > 0.01 && texCol.a < uAlphaCutoff) {
        discard;
    }

    vec3 albedo = texCol.rgb * uBaseColor.rgb;
    vec3 N = normalize(vWorldNorm);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    vec3 H = normalize(L + V);

    float ndotl = max(dot(N, L), 0.0);
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(vec3(0.22, 0.24, 0.28), vec3(0.56, 0.64, 0.78), hemi);

    float specPow = mix(96.0, 12.0, clamp(uRoughness, 0.05, 1.0));
    float spec = pow(max(dot(N, H), 0.0), specPow) * mix(0.28, 0.75, uMetallic);
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.16;

    vec3 sunCol = vec3(1.08, 0.98, 0.84);
    vec3 lit = albedo * (ambient * 0.72 + sunCol * ndotl * 1.15)
             + sunCol * spec
             + vec3(0.92, 0.76, 0.42) * rim
             + albedo * uEmissiveBoost;

    float dist = length(uCameraPos - vWorldPos);
    float fog = clamp((dist - 55.0) / 95.0, 0.0, 0.72);
    vec3 fogCol = vec3(0.52, 0.66, 0.84);
    vec3 finalRgb = mix(lit, fogCol, fog);

    fragColor = vec4(finalRgb, texCol.a * uBaseColor.a);
}
"""

        // Ultra-Realistic Optical Crystal Glass Shader:
        // IOR = 1.52 -> Schlick Fresnel F0 = ((1 - 1.52)/(1 + 1.52))^2 = 0.0426
        // Roughness 0.02..0.08 micro-surface noise, Clearcoat 1.0 (roughness 0.02),
        // Specular 1.0, edge chromatic dispersion & dynamic sky/sun reflection.
        private const val GLASS_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNorm;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vWorldNorm;
out vec2 vUv;

void main() {
    vec4 worldPos = uModel * vec4(aPos, 1.0);
    vWorldPos = worldPos.xyz;
    vWorldNorm = normalize(mat3(uModel) * aNorm);
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

        private const val GLASS_FS = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNorm;
in vec2 vUv;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform float uTime;
uniform vec3 uTintColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 sampleSkyEnv(vec3 dir, vec3 sunDir) {
    float up = clamp(dir.y, -1.0, 1.0);
    vec3 zenith = vec3(0.22, 0.48, 0.88);
    vec3 horizon = vec3(0.95, 0.82, 0.58);
    vec3 ground = vec3(0.18, 0.24, 0.16);
    vec3 sky = (up >= 0.0) ? mix(horizon, zenith, pow(up, 0.55)) : mix(horizon * 0.6, ground, pow(-up, 0.5));
    float sunAmt = max(dot(normalize(dir), sunDir), 0.0);
    sky += vec3(1.5, 1.28, 0.92) * pow(sunAmt, 140.0) * 1.45;
    sky += vec3(1.0, 0.82, 0.52) * pow(sunAmt, 16.0) * 0.35;
    return sky;
}

void main() {
    vec3 N0 = normalize(vWorldNorm);
    if (!gl_FrontFacing) N0 = -N0;
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    // Subtle micro-surface noise (roughness 0.02 - 0.08) + micro-normal perturbation
    float micro = noise2(vWorldPos.xz * 28.0 + vWorldPos.y * 19.0);
    float micro2 = noise2(vWorldPos.xy * 42.0 - vWorldPos.z * 23.0);
    vec3 perturb = vec3(micro - 0.5, (micro2 - 0.5) * 0.6, micro2 - 0.5) * 0.045;
    vec3 N = normalize(N0 + perturb);

    float ndotv = clamp(dot(N, V), 0.001, 1.0);
    // IOR 1.52 -> Schlick Fresnel F0 = 0.0426
    float F0 = 0.0426;
    float fresnel = F0 + (1.0 - F0) * pow(1.0 - ndotv, 5.0);

    // Chromatic dispersion along grazing crystal edges
    vec3 reflR = reflect(-V, normalize(N + vec3(0.018, 0.0, 0.0)));
    vec3 reflG = reflect(-V, N);
    vec3 reflB = reflect(-V, normalize(N - vec3(0.018, 0.0, 0.012)));

    vec3 envRefl = vec3(
        sampleSkyEnv(reflR, L).r,
        sampleSkyEnv(reflG, L).g,
        sampleSkyEnv(reflB, L).b
    );

    // Edge prism dispersion shimmer
    float edgeFactor = pow(1.0 - ndotv, 3.2);
    vec3 prismDispersion = vec3(0.95, 0.55, 0.25) * edgeFactor * 0.22
                         + vec3(0.28, 0.88, 1.0) * pow(1.0 - ndotv, 4.5) * 0.38;

    // Clearcoat (1.0, roughness 0.02) + Specular (1.0)
    vec3 H = normalize(L + V);
    float ndoth = max(dot(N, H), 0.0);
    float baseSpec = pow(ndoth, mix(180.0, 72.0, micro)) * 1.15;
    float clearcoatSpec = pow(ndoth, 340.0) * 2.2;

    float shimmer = 0.92 + 0.08 * sin(uTime * 2.2 + vWorldPos.y * 4.0);
    vec3 glassColor = mix(uTintColor * 0.45, envRefl, clamp(fresnel * 1.25 + 0.14, 0.0, 1.0))
                    + prismDispersion * shimmer
                    + vec3(1.0, 0.96, 0.88) * (baseSpec + clearcoatSpec);

    // Crisp optical transparency: transparent center (~0.24), bright reflective rim (~0.88)
    float alpha = clamp(0.18 + fresnel * 0.85 + (baseSpec + clearcoatSpec) * 0.45, 0.18, 0.94);
    fragColor = vec4(glassColor, alpha);
}
"""

        // Multi-Biome Procedural Terrain ("Jameen" - 150m x 150m)
        private const val TERRAIN_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNorm;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;

out vec3 vWorldPos;
out vec3 vWorldNorm;
out vec2 vUv;

void main() {
    vWorldPos = aPos;
    vWorldNorm = aNorm;
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

        private const val TERRAIN_FS = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNorm;
in vec2 vUv;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p *= 2.07;
        a *= 0.5;
    }
    return v;
}

float sdSegment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

void main() {
    vec2 p = vWorldPos.xz;
    float n1 = fbm(p * 0.09);
    float n2 = fbm(p * 0.45);
    float micro = noise(p * 3.8);

    // Biome base: deep meadow green + sunlit grass + warm earthy soil trails
    vec3 deepMeadow = vec3(0.14, 0.34, 0.14);
    vec3 sunlitGrass = vec3(0.29, 0.50, 0.19);
    vec3 soilTrail = vec3(0.45, 0.34, 0.22);

    vec3 ground = mix(deepMeadow, sunlitGrass, smoothstep(0.28, 0.72, n1));
    ground = mix(ground, soilTrail, smoothstep(0.62, 0.88, n2) * 0.36);
    ground *= 0.90 + 0.20 * micro;

    // Carved sandstone cobblestone roads + golden curb borders
    float dMainNS = sdSegment(p, vec2(0.0, 62.0), vec2(0.0, -68.0));
    float dWestAshram = sdSegment(p, vec2(0.0, 0.0), vec2(-28.0, -14.0));
    float dEastMarket = sdSegment(p, vec2(0.0, 0.0), vec2(30.0, 8.0));
    float dKnowledge = sdSegment(p, vec2(0.0, -14.0), vec2(24.0, -24.0));
    float dRoad = min(min(dMainNS, dWestAshram), min(dEastMarket, dKnowledge));

    float roadHalfWidth = 3.2;
    float curbWidth = 0.45;
    float inRoad = 1.0 - smoothstep(roadHalfWidth - 0.25, roadHalfWidth + 0.15, dRoad);
    float inCurb = (1.0 - smoothstep(roadHalfWidth + curbWidth - 0.15, roadHalfWidth + curbWidth + 0.15, dRoad)) * (1.0 - inRoad);

    // Central Mandapa Square (0, 0) radial sandstone courtyard
    float distCenter = length(p);
    float inSquare = 1.0 - smoothstep(10.8, 11.4, distCenter);
    float inSquareCurb = (1.0 - smoothstep(11.4, 12.1, distCenter)) * (1.0 - inSquare);

    // Cobblestone tile pattern
    vec2 cobbleGrid = fract(p * 0.85) - 0.5;
    float cobbleEdge = smoothstep(0.36, 0.47, max(abs(cobbleGrid.x), abs(cobbleGrid.y)));
    vec3 sandstoneBase = vec3(0.76, 0.64, 0.44) * (0.92 + 0.15 * noise(floor(p * 0.85)));
    vec3 sandstoneMortar = vec3(0.49, 0.39, 0.26);
    vec3 roadColor = mix(sandstoneBase, sandstoneMortar, cobbleEdge * 0.55);

    // Mandala rings in Mandapa Square
    float ring1 = 1.0 - smoothstep(0.15, 0.30, abs(distCenter - 4.2));
    float ring2 = 1.0 - smoothstep(0.15, 0.30, abs(distCenter - 8.4));
    vec3 goldCurb = vec3(0.88, 0.70, 0.30);
    vec3 squareColor = mix(roadColor, goldCurb, max(ring1, ring2) * 0.75);

    float roadMask = clamp(max(inRoad, inSquare), 0.0, 1.0);
    float curbMask = clamp(max(inCurb, inSquareCurb) * (1.0 - roadMask), 0.0, 1.0);

    vec3 surface = mix(ground, mix(roadColor, squareColor, inSquare), roadMask);
    surface = mix(surface, goldCurb * (0.9 + 0.15 * micro), curbMask);

    // Kund Pond shore sandy mud tint near (0, -44)
    float distPond = length(p - vec2(8.5, -45.0));
    float shoreWet = 1.0 - smoothstep(5.4, 7.6, distPond);
    surface = mix(surface, vec3(0.36, 0.30, 0.22), shoreWet * 0.75);

    // Micro-normal relief
    vec3 N = normalize(vWorldNorm + vec3((micro - 0.5) * 0.18, 0.0, (n2 - 0.5) * 0.18));
    vec3 L = normalize(uSunDir);
    float ndotl = max(dot(N, L), 0.0);
    vec3 lit = surface * (vec3(0.34, 0.39, 0.46) + vec3(1.05, 0.96, 0.84) * ndotl);

    float distCam = length(uCameraPos - vWorldPos);
    float fog = clamp((distCam - 55.0) / 95.0, 0.0, 0.72);
    vec3 finalCol = mix(lit, vec3(0.52, 0.66, 0.84), fog);
    fragColor = vec4(finalCol, 1.0);
}
"""

        // Sacred Water Pond ("Kund") Shader
        private const val WATER_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNorm;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform float uTime;

out vec3 vWorldPos;
out vec2 vUv;

void main() {
    vec3 p = aPos;
    p.y += sin(uTime * 2.2 + p.x * 1.6 + p.z * 1.4) * 0.022;
    vWorldPos = p;
    vUv = aUv;
    gl_Position = uMvp * vec4(p, 1.0);
}
"""

        private const val WATER_FS = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec2 vUv;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform float uTime;

out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    float w1 = sin(p.x * 3.1 + uTime * 2.4) * cos(p.y * 2.7 - uTime * 1.9);
    float w2 = sin((p.x + p.y) * 5.2 - uTime * 3.1);
    vec3 N = normalize(vec3((w1 + w2) * 0.09, 1.0, (w1 - w2) * 0.09));
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    float ndotv = clamp(dot(N, V), 0.01, 1.0);
    float fresnel = 0.02 + 0.98 * pow(1.0 - ndotv, 5.0);

    vec3 R = reflect(-V, N);
    vec3 skyRefl = mix(vec3(0.86, 0.78, 0.56), vec3(0.24, 0.52, 0.86), clamp(R.y, 0.0, 1.0));
    vec3 deepWater = vec3(0.05, 0.34, 0.42);
    vec3 shallowWater = vec3(0.14, 0.58, 0.62);

    float radial = length(vUv - 0.5) * 2.0;
    vec3 waterCol = mix(deepWater, shallowWater, smoothstep(0.3, 0.95, radial));
    waterCol = mix(waterCol, skyRefl, fresnel * 0.78);

    vec3 H = normalize(L + V);
    float spec = pow(max(dot(N, H), 0.0), 180.0) * 1.5;
    float foam = smoothstep(0.88, 0.99, radial + 0.04 * w1) * 0.35;

    vec3 finalRgb = waterCol + vec3(1.0, 0.95, 0.82) * spec + vec3(0.85, 0.95, 0.98) * foam;
    fragColor = vec4(finalRgb, clamp(0.82 + fresnel * 0.16, 0.80, 0.96));
}
"""

        private const val SKY_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uMvp;
out vec3 vDir;
void main() {
    vDir = aPos;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

        private const val SKY_FS = """#version 300 es
precision mediump float;
in vec3 vDir;
uniform vec3 uSunDir;
out vec4 fragColor;
void main() {
    vec3 d = normalize(vDir);
    float h = clamp(d.y, 0.0, 1.0);
    vec3 zenith = vec3(0.14, 0.34, 0.68);
    vec3 midSky = vec3(0.36, 0.58, 0.86);
    vec3 horizon = vec3(0.86, 0.78, 0.64);
    vec3 col = mix(horizon, midSky, smoothstep(0.0, 0.35, h));
    col = mix(col, zenith, smoothstep(0.3, 0.95, h));
    float sunDot = max(dot(d, normalize(uSunDir)), 0.0);
    col += vec3(1.1, 0.94, 0.68) * pow(sunDot, 220.0) * 1.2;
    col += vec3(0.95, 0.76, 0.45) * pow(sunDot, 16.0) * 0.25;
    fragColor = vec4(col, 1.0);
}
"""
    }
}
