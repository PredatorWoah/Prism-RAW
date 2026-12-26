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

// Adapted from Kyant0/AndroidLiquidGlass 1.0.6 Shaders.kt.
// Fuse the refracting lens, dispersion and normal-based highlight into
// one pass. Project the Vulkan preview into the control's local space.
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
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

internal const val LiquidLens = """
uniform shader content;
uniform float2 size;
uniform float2 origin;
uniform float2 scale;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float density;
uniform float angle;

$RoundedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half3 sampleAt(float2 p) {
    return content.eval((origin + p) * scale).rgb;
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    float z = saturate(1.0 + sd / refractionHeight);
    float d = circleMap(z) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    grad = normalize(grad + 0.28 * centeredCoord / max(1.0, length(centeredCoord)) + float2(0.0001));
    float2 p = coord + d * grad;
    float2 delta = d * grad * 0.085;
    float2 b = float2(mix(5.0, 0.65, z) * density, 0.0);
    half3 rgb = sampleAt(p) * 0.25;
    rgb += (sampleAt(p+b) + sampleAt(p-b) + sampleAt(p+b.yx) + sampleAt(p-b.yx)) * 0.125;
    rgb += (sampleAt(p+b+b.yx) + sampleAt(p-b-b.yx) + sampleAt(p+b-b.yx) + sampleAt(p-b+b.yx)) * 0.0625;
    rgb.r += (sampleAt(p+delta).r - sampleAt(p).r) * 0.45;
    rgb.b += (sampleAt(p-delta).b - sampleAt(p).b) * 0.45;
    float intensity = pow(abs(dot(grad, float2(cos(angle), sin(angle)))), 3.5);
    float rim = smoothstep(-1.1*density, 0.0, sd) * (0.21 + 0.78 * intensity);
    float glow = pow(z, 3.0) * (0.03 + 0.16 * intensity);
    rgb = mix(half3(dot(rgb, half3(0.213, 0.715, 0.072))), rgb, 1.28);
    rgb = rgb * (0.54 + 0.24*z) + half3(0.084, 0.089, 0.104);
    return half4(rgb + half3(rim + glow), 1.0);
}
"""
