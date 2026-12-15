#version 150

layout(std140) uniform RectData {
    vec4 rect;
    vec4 screen;
    vec4 radii;
    vec4 colors[9];
    vec4 shadowColor;
    vec4 shadowOffsetAndRadius; // xy = offset, z = radius, w = padding
};

in vec2 fragCoord;
in vec2 pixelCoord;

out vec4 fragColor;

// ---------------------------------------------------------------------------
// helpers
// ---------------------------------------------------------------------------

float roundedBoxSDF(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.yz : r.xw;
    r.x = (p.y > 0.0) ? r.y : r.x;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

vec3 toLinear(vec3 srgb) {
    return srgb * srgb;
}

vec3 toSRGB(vec3 linear) {
    return sqrt(max(linear, vec3(0.0)));
}

vec4 toLinear(vec4 srgb) {
    return vec4(toLinear(srgb.rgb), srgb.a);
}

vec4 toSRGB(vec4 linear) {
    return vec4(toSRGB(linear.rgb), linear.a);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float smootherstep(float t) {
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
}

// ---------------------------------------------------------------------------
// gradient
// ---------------------------------------------------------------------------

vec4 sampleGradientAt(vec2 uv) {
    vec2 coord = clamp(uv, 0.0, 1.0);
    coord = vec2(smootherstep(coord.x), smootherstep(coord.y));

    vec4 c0 = toLinear(colors[0]);
    vec4 c1 = toLinear(colors[1]);
    vec4 c2 = toLinear(colors[2]);
    vec4 c3 = toLinear(colors[3]);
    vec4 c4 = toLinear(colors[4]);
    vec4 c5 = toLinear(colors[5]);
    vec4 c6 = toLinear(colors[6]);
    vec4 c7 = toLinear(colors[7]);
    vec4 c8 = toLinear(colors[8]);

    vec4 top = mix(mix(c0, c1, coord.x), mix(c1, c2, coord.x), coord.x);
    vec4 middle = mix(mix(c3, c4, coord.x), mix(c4, c5, coord.x), coord.x);
    vec4 bottom = mix(mix(c6, c7, coord.x), mix(c7, c8, coord.x), coord.x);

    return mix(mix(top, middle, coord.y), mix(middle, bottom, coord.y), coord.y);
}

vec4 sampleGradient(vec2 uv) {
    if (screen.w <= 0.0) {
        return toSRGB(sampleGradientAt(uv));
    }

    float blur = screen.w * 0.01;
    vec4 sum = vec4(0.0);
    float weightSum = 0.0;

    sum += sampleGradientAt(uv) * 4.0;
    weightSum += 4.0;

    sum += sampleGradientAt(uv + vec2(-blur, 0.0)) * 2.0;
    sum += sampleGradientAt(uv + vec2(blur, 0.0)) * 2.0;
    sum += sampleGradientAt(uv + vec2(0.0, -blur)) * 2.0;
    sum += sampleGradientAt(uv + vec2(0.0, blur)) * 2.0;
    weightSum += 8.0;

    sum += sampleGradientAt(uv + vec2(-blur, -blur));
    sum += sampleGradientAt(uv + vec2(blur, -blur));
    sum += sampleGradientAt(uv + vec2(-blur, blur));
    sum += sampleGradientAt(uv + vec2(blur, blur));
    weightSum += 4.0;

    float wideBlur = blur * 2.0;
    sum += sampleGradientAt(uv + vec2(-wideBlur, 0.0)) * 0.5;
    sum += sampleGradientAt(uv + vec2(wideBlur, 0.0)) * 0.5;
    sum += sampleGradientAt(uv + vec2(0.0, -wideBlur)) * 0.5;
    sum += sampleGradientAt(uv + vec2(0.0, wideBlur)) * 0.5;
    weightSum += 2.0;

    return toSRGB(sum / weightSum);
}

// ---------------------------------------------------------------------------

void main() {
    vec2 uv = fragCoord * 0.5 + 0.5;
    vec2 halfRectSize = rect.zw * 0.5;
    vec2 center = pixelCoord - halfRectSize;

    float maxRadius = min(halfRectSize.x, halfRectSize.y);
    vec4 currentRadii = min(radii, vec4(maxRadius));

    float rectSDF = roundedBoxSDF(center, halfRectSize, currentRadii);
    float pixelWidth = 0.72 * length(vec2(dFdx(rectSDF), dFdy(rectSDF)));
    float smoothing = max(pixelWidth, 0.5 / screen.z);
    float rectAlpha = 1.0 - smoothstep(-smoothing, smoothing, rectSDF);

    vec4 rectColor = sampleGradient(uv);

    // soft inner light keeps flat panels from looking like plastic
    vec2 edgeUv = abs(uv * 2.0 - 1.0);
    float edgeFactor = 1.0 - clamp(max(edgeUv.x, edgeUv.y), 0.0, 1.0);
    float innerLight = pow(edgeFactor, 1.6) * 0.22;
    rectColor.rgb += (1.0 - rectColor.rgb) * innerLight * vec3(0.50, 0.55, 0.65);

    // top sheen line, barely there
    float rim = smoothstep(0.0, 1.6, pixelCoord.y) * (1.0 - smoothstep(1.6, 5.0, pixelCoord.y));
    rectColor.rgb += rim * 0.035 * vec3(0.9, 0.95, 1.0);

    // ditherified grain so wide gradients never band
    float grain = hash12(floor(gl_FragCoord.xy)) - 0.5;
    rectColor.rgb += grain * (0.9 / 255.0) * rectColor.a;

    rectColor.a *= rectAlpha;

    // shadow: broadened penumbra for a softer, premium falloff
    vec2 shadowFragCoord = pixelCoord - shadowOffsetAndRadius.xy - halfRectSize;
    float shadowSDF = roundedBoxSDF(shadowFragCoord, halfRectSize, currentRadii);
    if (shadowColor.a <= 0.0) {
        fragColor = rectColor;
        return;
    }
    float softness = max(shadowOffsetAndRadius.z, 0.001);
    float shadowAlpha = 1.0 - smoothstep(-softness, softness, shadowSDF);

    vec4 finalShadowColor = shadowColor;
    finalShadowColor.a *= shadowAlpha;

    float penumbra = smoothstep(softness * 0.3, softness * 2.0, abs(shadowSDF));
    finalShadowColor.a *= (1.0 - penumbra * 0.50);

    float behind = finalShadowColor.a * (1.0 - rectColor.a);
    float alpha = rectColor.a + behind;
    fragColor = vec4((rectColor.rgb * rectColor.a + finalShadowColor.rgb * behind) / max(alpha, 0.00001), alpha);
}
