/*
   Copyright 2025 Kyant

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
 */

package com.rawr.camera.ui

// Adapted from Kyant0/AndroidLiquidGlass (Backdrop) Shaders.kt with optical
// meniscus refraction, corner-weighted chromatic dispersion, circular Gaussian
// diffusion, viewfinder-bounds masking (preventing mirrored artifacts outside
// the live preview), and dual-directional Apple iOS 26 specular rim lighting.
private const val RoundedRectSDF = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0) + float2(0.0001));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

internal const val LiquidLens = """
uniform shader content;
uniform float2 size;
uniform float2 origin;
uniform float2 vfSize;
uniform float2 scale;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float blurRadius;
uniform float density;
uniform float angle;
uniform float hasLive;
uniform float materialMode;
uniform float4 tintColor;
uniform float press;
uniform float2 pressPos;

$RoundedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half3 sampleClamped(float2 localPt) {
    float2 maxPt = max(float2(0.5), vfSize * scale - float2(0.5));
    float2 uv = clamp((origin + localPt) * scale, float2(0.5), maxPt);
    return content.eval(uv).rgb;
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    grad = normalize(grad + 0.22 * centeredCoord / max(1.0, length(centeredCoord)) + float2(0.0001));

    // Distance to the live viewfinder rectangle in viewfinder pixel space.
    // Smoothly zeroes out live sampling for controls sitting on pure black
    // outside the viewfinder so no mirrored camera stripes appear.
    float2 vfHalf = max(float2(1.0), vfSize * 0.5);
    float2 vfD = abs((origin + coord) - vfHalf) - vfHalf;
    float outsideVf = length(max(vfD, 0.0)) + min(max(vfD.x, vfD.y), 0.0);
    float liveMask = hasLive == 1.0 ? 1.0 - smoothstep(-4.0 * density, 10.0 * density, outsideVf) : 0.0;

    // True optical rim refraction confined to the meniscus band; flat interior stays calm.
    float edgeT = saturate(1.0 + sd / max(1.0, refractionHeight));
    float d = circleMap(edgeT) * refractionAmount;
    float2 p = coord + d * grad;

    // Neutral studio obsidian ambient for controls over black (zero brown/navy stripes).
    float vGrad = saturate(coord.y / max(1.0, size.y));
    half3 obsidianAmbient = mix(half3(0.118, 0.121, 0.132), half3(0.068, 0.070, 0.078), vGrad);

    half3 liveRgb = obsidianAmbient;
    if (liveMask > 0.001) {
        // 8-tap Golden-Angle Fibonacci Gaussian disc with clear refractive rim taper + 12% sharp core mix.
        float r = max(0.0, blurRadius) * (1.0 - 0.68 * pow(edgeT, 1.5));
        // Fixed disc offsets and normalized weights avoid per-fragment trig and exponentials.
        half3 blurred = sampleClamped(p + float2(0.0905937, 0.2330081) * r) * 0.2200766;
        blurred += sampleClamped(p + float2(-0.3883184, -0.1915956) * r) * 0.1824499;
        blurred += sampleClamped(p + float2(0.5367371, -0.1562474) * r) * 0.1512563;
        blurred += sampleClamped(p + float2(-0.3434044, 0.5653082) * r) * 0.1253959;
        blurred += sampleClamped(p + float2(-0.1458692, -0.7356780) * r) * 0.1039568;
        blurred += sampleClamped(p + float2(0.6683029, 0.4907863) * r) * 0.0861832;
        blurred += sampleClamped(p + float2(-0.8961164, 0.0973420) * r) * 0.0714484;
        blurred += sampleClamped(p + float2(0.6391484, -0.7273166) * r) * 0.0592328;
        half3 sharp = sampleClamped(p);
        liveRgb = mix(sharp, blurred, 0.88);

        // Edge & corner-weighted spectral dispersion across clear, frosted & chrome glass rims.
        if (edgeT > 0.05 && materialMode < 2.5) {
            float cornerFactor = (centeredCoord.x * centeredCoord.y) / max(1.0, halfSize.x * halfSize.y);
            float edgeDisp = 0.14 + 0.24 * abs(cornerFactor);
            float2 disp = d * grad * edgeDisp;
            float w = (materialMode < 1.5 ? 0.34 : 0.22) * edgeT * liveMask;
            liveRgb.r += (sampleClamped(p + disp).r - liveRgb.r) * w;
            liveRgb.b += (sampleClamped(p - disp).b - liveRgb.b) * w;
        }
    }

    half3 rgb = mix(obsidianAmbient, liveRgb, liveMask);
    float luma = dot(rgb, half3(0.213, 0.715, 0.072));
    float topLift = mix(0.032, -0.015, vGrad);

    if (materialMode < 0.5) {
        // Clear liquid glass over live viewfinder.
        rgb = mix(half3(luma), rgb, 1.38);
        rgb = rgb * 0.78 + half3(0.038, 0.041, 0.048) + half3(topLift);
    } else if (materialMode < 1.5) {
        // Creamy translucent smoked drawer/sheet glass with vivid background bleed.
        rgb = mix(half3(luma), rgb, 1.38);
        rgb = rgb * (0.58 - 0.18 * smoothstep(0.32, 0.88, luma)) + half3(0.044, 0.048, 0.058) + half3(topLift * 0.9);
    } else if (materialMode < 2.5) {
        // Smoked chrome dock / top bar glass.
        rgb = mix(half3(luma), rgb, 1.24);
        rgb = rgb * 0.62 + half3(0.070, 0.074, 0.086) + half3(topLift * 1.1);
    } else {
        // Tinted active glass (e.g. active Control Center tile).
        rgb = mix(rgb * 0.35, half3(tintColor.rgb), tintColor.a);
    }

    if (hasLive > 1.5) {
        float2 uv = clamp(p / size, 0.0, 1.0) * float2(5.0, 1.4) + float2(1.5, 3.1);
        half3 scene = content.eval(uv).rgb * 0.50
            + content.eval(uv + float2(1.0, -1.2)).rgb * 0.25
            + content.eval(uv - float2(1.0, 1.2)).rgb * 0.25;
        float gray = dot(scene, half3(0.21, 0.72, 0.07));
        rgb = rgb * 0.74 + clamp((scene - gray) * 0.42 + gray * 0.16, -0.035, 0.23);
    }

    // Dual-directional Apple specular rim lighting + meniscus caustic + bottom depth.
    float rimBand = smoothstep(-1.15 * density, -0.30 * density, sd) *
                    (1.0 - smoothstep(-0.12 * density, 0.30 * density, sd));
    float2 lightDir = float2(cos(angle), sin(angle));
    float primarySpec = pow(max(0.0, dot(grad, lightDir)), 2.2);
    float secondarySpec = pow(max(0.0, dot(grad, -lightDir)), 3.0);

    float rimStrength = materialMode < 0.5 ? 1.0 : (materialMode < 1.5 ? 0.92 : (materialMode < 2.5 ? 0.76 : 0.58));
    float rimLight = rimBand * rimStrength * (
        0.075 +
        (0.48 + 0.18 * press) * primarySpec +
        (0.20 + 0.08 * press) * secondarySpec
    );
    float caustic = pow(edgeT, 3.6) * (0.018 + 0.105 * primarySpec) * rimStrength;
    float innerDepth = smoothstep(-5.0 * density, 0.0, sd) * max(0.0, grad.y) * 0.065;

    float touchGlow = 0.0;
    if (press > 0.001) {
        float touchDist = length(coord - pressPos) / max(1.0, max(size.x, size.y));
        touchGlow = press * exp(-touchDist * touchDist * 5.0) * 0.13;
    }

    half3 outRgb = saturate(rgb - half3(innerDepth) + half3(rimLight + caustic + touchGlow));
    return half4(outRgb, 1.0);
}
"""
