#version 150

in vec2 pixelCoord;
in vec2 rectSize;
in vec4 cornerRadii;
in float thickness;
in float guiScale;
in float timeSeconds;
in float speed;
in float saturation;
in float value;
in float alphaMul;

out vec4 outColor;

float roundedBoxSDF(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.yz : r.xw;
    r.x = (p.y > 0.0) ? r.y : r.x;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// walked position along the outline, 0..1
float perimeterCoord(vec2 uv) {
    // Project every fragment to the edge of the rectangle, not just pixels
    // whose UV happens to be within 0.0005 of the boundary.
    vec2 ray = uv * 2.0 - 1.0;
    vec2 edge = 0.5 + 0.5 * ray / max(max(abs(ray.x), abs(ray.y)), 0.0001);
    vec2 size = max(rectSize, vec2(1.0));
    vec2 pt = edge * size;
    float halfLength = size.x + size.y;
    float along = abs(ray.x) > abs(ray.y)
        ? (ray.x > 0.0 ? size.x + pt.y : 2.0 * halfLength - pt.y)
        : (ray.y > 0.0 ? halfLength + size.x - pt.x : pt.x);
    return fract(along / (2.0 * halfLength));
}

void main() {
    vec2 halfSize = rectSize * 0.5;
    vec2 center = pixelCoord - halfSize;

    float maxRadius = min(halfSize.x, halfSize.y);
    vec4 radii = min(cornerRadii, vec4(maxRadius));

    float dist = roundedBoxSDF(center, halfSize, radii);

    float pixelWidth = 0.72 * length(vec2(dFdx(dist), dFdy(dist)));
    float smoothing = max(pixelWidth, 0.5 / guiScale);

    float outerEdge = smoothstep(-smoothing, smoothing, dist);
    float innerEdge = smoothstep(-smoothing, smoothing, dist + thickness);
    float outlineMask = max(innerEdge - outerEdge, 0.0);

    if (outlineMask < 0.01) {
        discard;
    }

    vec2 uv = pixelCoord / max(rectSize, vec2(1.0));
    float p = perimeterCoord(uv);
    float t = timeSeconds * speed;

    // 0 at the outer edge, 1 at the inner edge
    float across = clamp(-dist / max(thickness, 0.0001), 0.0, 1.0);

    // primary hue: perimeter sweep plus a few harmonics to break up flatness
    float hue = fract(p + t);
    float harmonicA = sin((p + t) * 12.0) * 0.04;
    float harmonicB = sin((p * 5.3 - t * 1.9) * 3.14159) * 0.025;
    float harmonicC = cos((p * 8.7 + t * 0.6) * 2.0) * 0.018;
    hue = fract(hue + harmonicA + harmonicB + harmonicC);

    vec3 col = hsv2rgb(vec3(hue, saturation, value));

    // secondary and tertiary hues add spectral depth without going neon
    float hueB = fract(hue + 0.13 + sin((p + t * 0.7) * 20.0) * 0.018 + cos(p * 11.0 - t * 0.4) * 0.012);
    vec3 colB = hsv2rgb(vec3(hueB, saturation * 0.78, value * 1.05));
    col = mix(col, colB, 0.40);

    float hueC = fract(hue + 0.37 + sin((p * 14.0 + t * 0.3) * 1.5) * 0.022);
    vec3 colC = hsv2rgb(vec3(hueC, saturation * 0.60, value * 1.10));
    col = mix(col, colC, 0.15);

    // focal gradient: bright glass rim outside, softer body inside
    col *= mix(1.14, 0.86, across);
    col = mix(col, col * vec3(0.82, 0.90, 1.10), across * 0.35);

    // brightness pulse travels with the sweep
    float pulse = 0.80 + 0.20 * sin((t + p) * 6.28318);
    col *= pulse;

    // sparse sparkle, keeps long outlines from looking too clean
    float sparkle = step(0.985, hash12(floor(pixelCoord * 1.5)));
    float sparkleStreak = step(0.96, hash12(floor(pixelCoord * 3.0)));
    col += (sparkle * 0.12 + sparkleStreak * 0.06) * pulse;
    col = clamp(col, vec3(0.0), vec3(1.0));

    // gentle corner lift, corners catch the eye first
    vec2 cornerDist = abs(uv - 0.5) * 2.0;
    float cornerBoost = max(cornerDist.x, cornerDist.y);
    float cornerGlow = pow(cornerBoost, 3.0) * 0.06;
    col += cornerGlow * hsv2rgb(vec3(fract(hue + 0.5), saturation * 0.5, value * 0.8));
    col = clamp(col, vec3(0.0), vec3(1.0));

    // dither the alpha, hue gradients band otherwise
    float alphaDither = (hash12(floor(pixelCoord * 0.5)) - 0.5) * (0.7 / 255.0);

    outColor = vec4(col, outlineMask * clamp(alphaMul + alphaDither, 0.0, 1.0));
}
