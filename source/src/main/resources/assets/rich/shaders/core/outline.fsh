#version 150

layout(std140) uniform OutlineData {
    vec4 rect;
    vec4 screen;
    vec4 radii;
    vec4 colors[8];
    vec4 thicknesses;
    vec4 thicknesses2;
    vec4 glowColor;
    vec4 glowParams;
};

in vec2 fragCoord;
in vec2 pixelCoord;

out vec4 fragColor;

const float PI = 3.14159265359;

// ---------------------------------------------------------------------------
// sdf
// ---------------------------------------------------------------------------

float roundedBoxSDF(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.yz : r.xw;
    r.x = (p.y > 0.0) ? r.y : r.x;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

// ---------------------------------------------------------------------------
// perimeter gradient
// ---------------------------------------------------------------------------

float getPerimeterPosition(vec2 center, vec2 halfSize) {
    vec2 normCenter = center / max(halfSize, vec2(0.001));
    float angle = dot(normCenter, normCenter) < 1e-10 ? 0.0 : atan(normCenter.y, normCenter.x);
    return fract((angle + PI) / (2.0 * PI) + 0.125);
}

vec4 getPerimeterColor(float t) {
    float segment = t * 8.0;
    int idx = int(floor(segment));
    float frac = fract(segment);

    int idx1 = idx % 8;
    int idx2 = (idx + 1) % 8;

    float blend = smoothstep(0.0, 1.0, frac);
    vec4 a = colors[idx1], b = colors[idx2];
    float opacity = mix(a.a, b.a, blend);
    vec3 rgb = mix(a.rgb * a.a, b.rgb * b.a, blend) / max(opacity, 0.00001);
    return vec4(rgb, opacity);
}

float getPerimeterThickness(float t) {
    float segment = t * 8.0;
    int idx = int(floor(segment));
    float frac = fract(segment);

    int idx1 = idx % 8;
    int idx2 = (idx + 1) % 8;

    vec4 t1 = (idx1 < 4) ? thicknesses : thicknesses2;
    vec4 t2 = (idx2 < 4) ? thicknesses : thicknesses2;

    float th1 = ((idx1 % 4) == 0) ? t1.x : ((idx1 % 4) == 1) ? t1.y : ((idx1 % 4) == 2) ? t1.z : t1.w;
    float th2 = ((idx2 % 4) == 0) ? t2.x : ((idx2 % 4) == 1) ? t2.y : ((idx2 % 4) == 2) ? t2.z : t2.w;

    return mix(th1, th2, smoothstep(0.0, 1.0, frac));
}

// ---------------------------------------------------------------------------

void main() {
    vec2 halfRectSize = rect.zw * 0.5;
    vec2 center = pixelCoord - halfRectSize;

    float maxRadius = min(halfRectSize.x, halfRectSize.y);
    vec4 currentRadii = min(radii, vec4(maxRadius));

    float dist = roundedBoxSDF(center, halfRectSize, currentRadii);
    float perimeterPos = getPerimeterPosition(center, halfRectSize);
    vec4 outlineColor = getPerimeterColor(perimeterPos);
    float outlineThickness = getPerimeterThickness(perimeterPos);

    // честный одно-пиксельный AA как у rect.fsh: fwidth(dist) ~ 1 физический
    // пиксель, минимум — половина GUI-пикселя при мелком guiScale
    float pixelWidth = 0.72 * length(vec2(dFdx(dist), dFdy(dist)));
    float smoothing = max(pixelWidth, 0.5 / screen.w);

    float outerEdge = smoothstep(-smoothing, smoothing, dist);
    float innerEdge = smoothstep(-smoothing, smoothing, dist + outlineThickness);
    float outlineMask = max(innerEdge - outerEdge, 0.0);

    fragColor = vec4(outlineColor.rgb, outlineColor.a * outlineMask);
}