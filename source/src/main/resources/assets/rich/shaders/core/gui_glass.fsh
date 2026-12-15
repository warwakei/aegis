#version 150

layout(std140) uniform BlurData {
    vec4 rect;
    vec4 screen;
    vec4 framebufferSize; // z selects captured glass, w is its layer opacity
    vec4 radii;
    vec4 color;
    vec4 lens;     // bend, width, dispersion, specular
    vec4 grade;    // saturation, contrast, exposure, automatic tint
    vec4 finish;   // grain, light angle, edge diffusion, jitter
    vec4 material; // tint, diffusion, dark edge, clarity
    vec4 pointer;  // local position, intensity, material expansion
};

in vec2 fragCoord;
in vec2 pixelCoord;
in vec2 texCoord;
in vec2 rectSize;
in vec4 cornerRadii;
in float guiScale;
in float blurRadius;
in vec2 texelSize;
in vec4 tintColor;

out vec4 fragColor;
uniform sampler2D Sampler0;
uniform sampler2D OriginalScene;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

// Estimate clutter over a larger footprint than the primary blur. This keeps
// text legible over foliage while letting smooth skies retain their colour.
vec4 surround(vec2 uv) {
    vec2 span = texelSize * (4.0 + 1.65 * blurRadius);
    vec3 mean = vec3(0.0);
    float second = 0.0;
    for (int i = 0; i < 12; ++i) {
        float phi = 2.39996323 * float(i);
        vec2 tap = span * vec2(cos(phi), sin(phi)) * sqrt((float(i) + 0.5) / 12.0);
        vec2 coord = clamp(uv + tap, texelSize * 0.5, 1.0 - texelSize * 0.5);
        vec3 local = texture(Sampler0, coord).rgb;
        mean += local;
        float value = dot(local, LUMA);
        second += value * value;
    }
    mean /= 12.0;
    float avg = dot(mean, LUMA);
    float variance = max(0.0, second / 12.0 - avg * avg);
    return vec4(mean, smoothstep(0.0004, 0.024, variance));
}

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

vec2 pixelJitter() {
    vec2 pixel = floor(gl_FragCoord.xy);
    return fract(52.9829189 * fract(vec2(
        dot(pixel, vec2(0.06711056, 0.00583715)),
        dot(pixel, vec2(0.023052, 0.083245))
    ))) - 0.5;
}

vec3 maxBlur(vec2 uv, vec2 normal, float shoulder) {
    // Stretch the filter across the curved shoulder, preserving detail along the rim.
    vec2 tangent = vec2(-normal.y, normal.x);
    // Symmetric Vogel pairs cancel the centroid shift, even at maximal jitter.
    vec2 jitter = pixelJitter() * finish.w;
    float spread = max(blurRadius, 1.0) * 0.96;
    vec3 sum = vec3(0.0);
    float total = 0.0;
    vec2 bounds = texelSize * 0.5;
    for (int i = 0; i < 48; ++i) {
        float t = (float(i) + 0.5 + jitter.y * 0.38) / 48.0;
        float phase = float(i) * 2.39996323 + jitter.x * 0.32;
        vec2 tap = sqrt(t) * vec2(cos(phase), sin(phase));
        vec2 delta = mix(tap, normal * tap.x * (1.0 + shoulder * 1.7)
                + tangent * tap.y * (1.0 + shoulder * 0.5), min(shoulder * 2.0, 1.0));
        vec2 shift = delta * spread * texelSize;
        vec3 a = texture(Sampler0, clamp(uv + shift, bounds, 1.0 - bounds)).rgb;
        vec3 b = texture(Sampler0, clamp(uv - shift, bounds, 1.0 - bounds)).rgb;
        float weight = exp(-2.8 * t);
        sum += (a*a + b*b) * weight;
        total += 2.0 * weight;
    }
    return sqrt(sum / total);
}

void main() {
    vec2 center = pixelCoord - rectSize * 0.5;
    float radius = min(cornerRadii.x, min(rectSize.x, rectSize.y) * 0.5);
    float dist = roundedBox(center, rectSize * 0.5, radius);
    float feather = max(fwidth(dist), 0.5 / guiScale);
    float coverage = 1.0 - smoothstep(-feather, feather, dist);
    if (coverage <= 0.001) discard;

    // The bevel follows the closest straight edge and rounds off at the corners.
    vec2 edgeDistance = abs(center) - rectSize * 0.5 + radius;
    vec2 corner = max(edgeDistance, 0.0);
    float side = smoothstep(-1.75, 1.75, edgeDistance.x - edgeDistance.y);
    vec2 direction = normalize(vec2(side, 1.0 - side));
    if (dot(corner, corner) > 0.0001) direction = normalize(corner);
    vec2 normal = direction * mix(vec2(-1.0), vec2(1.0), step(vec2(0.0), center));
    float edge = 1.0 - smoothstep(0.0, 9.0, -dist);
    bool captured = abs(framebufferSize.z) > 0.5;
    bool legacy = framebufferSize.z < -0.5;
    int quality = captured ? int(abs(framebufferSize.z)) : 3;
    vec2 screenNormal = vec2(normal.x, -normal.y);
    float bevelWidth = clamp(min(rectSize.x, rectSize.y) * 0.32, 3.0, 15.0);
    bevelWidth = min(min(rectSize.x, rectSize.y) * 0.5, max(0.5, bevelWidth * lens.y));
    float bevel = 1.0 - clamp(-dist / bevelWidth, 0.0, 1.0);
    // Circle profile: the steep outer slope compresses background details at the lip.
    float curvedSlope = 1.0 - sqrt(max(0.0, 1.0 - bevel * bevel));
    float shoulder = legacy ? 0.0 : smoothstep(0.0, 1.0, bevel);
    float bend = legacy ? 0.0 : quality == 4 ? curvedSlope * bevelWidth * guiScale * 0.72 : edge * edge * 3.2;
    float flex = captured && !legacy ? pointer.w : 0.0;
    float thickness = 1.0 + min(flex, 0.0) + max(flex, 0.0) * 0.42;
    bend *= lens.x * thickness;
    float diffusion = shoulder * finish.z * thickness;
    vec2 uv = clamp(texCoord - screenNormal * texelSize * bend, texelSize, vec2(1.0) - texelSize);
    vec3 backdrop;
    if (quality == 4) {
        backdrop = maxBlur(uv, screenNormal, diffusion);
    } else {
        vec2 stepSize = texelSize * max(blurRadius, 1.0) * 0.38 * (1.0 + diffusion * 0.60);
        float weights[5] = float[](0.06136, 0.24477, 0.38774, 0.24477, 0.06136);
        backdrop = vec3(0.0);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                if (quality == 1 && abs(x - 2) + abs(y - 2) > 1) continue;
                if (quality == 2 && (abs(x - 2) > 1 || abs(y - 2) > 1)) continue;
                vec2 sampleUv = clamp(uv + vec2(float(x - 2), float(y - 2)) * stepSize,
                                      texelSize * 0.5, vec2(1.0) - texelSize * 0.5);
                backdrop += texture(Sampler0, sampleUv).rgb * weights[x] * weights[y];
            }
        }

        if (quality == 1) backdrop /= weights[2] * (weights[2] + 4.0 * weights[1]);
        if (quality == 2) backdrop /= pow(weights[2] + 2.0 * weights[1], 2.0);
    }
    bool modern = captured && !legacy;
    float complexity = 0.0;
    float broadRisk = 0.0;
    if (modern) {
        vec4 field = quality > 1 ? surround(uv) : vec4(backdrop, 0.0);
        vec3 scene = texture(OriginalScene, uv).rgb;
        // A preblurred field can miss small lettering, fence lines and leaf detail.
        // Measure original-scene contrast on two axes without tracking individual pixels.
        float textureRisk = 0.0;
        if (quality >= 3) {
            vec2 d = texelSize * 2.25;
            vec3 diffX = texture(OriginalScene, clamp(uv + vec2(d.x, 0), texelSize, 1.0-texelSize)).rgb
                       - texture(OriginalScene, clamp(uv - vec2(d.x, 0), texelSize, 1.0-texelSize)).rgb;
            vec3 diffY = texture(OriginalScene, clamp(uv + vec2(0, d.y), texelSize, 1.0-texelSize)).rgb
                       - texture(OriginalScene, clamp(uv - vec2(0, d.y), texelSize, 1.0-texelSize)).rgb;
            textureRisk = smoothstep(0.06, 0.58, length(vec2(dot(diffX,LUMA), dot(diffY,LUMA))));
        }
        broadRisk = field.a * material.y;
        complexity = material.y * max(field.a, textureRisk * 0.56);
        // Keep local edges out of the tint calculation to prevent ghost lettering.
        float core = material.w * (1.0 - 0.85 * complexity) * (1.0 - 0.38 * max(flex, 0.0)) * (1.0 - shoulder);
        backdrop = mix(backdrop, scene, core);
        backdrop = mix(backdrop, field.rgb, field.a * material.y * 0.68);
    }
    if (captured) {
        if (!legacy && lens.z > 0.0 && quality >= 3) {
            vec2 split = screenNormal * texelSize * lens.z * shoulder * guiScale;
            vec2 hi = vec2(1.0) - texelSize;
            vec2 spectral = vec2(texture(Sampler0, clamp(uv + split, texelSize, hi)).r,
                                 texture(Sampler0, clamp(uv - split, texelSize, hi)).b);
            backdrop.rb = mix(backdrop.rb, spectral, 0.18 * shoulder);
        }
        float gray = dot(backdrop, vec3(0.2126, 0.7152, 0.0722));
        backdrop = mix(vec3(gray), backdrop, grade.x);
        backdrop = clamp(((backdrop - 0.5) * grade.y + 0.5) * grade.z, 0.0, 1.0);
    }
    float angle = radians(finish.y);
    vec2 light = vec2(cos(angle), sin(angle));
    float tint = captured ? tintColor.a * 0.87 : 0.77;
    if (modern) {
        float base = material.x < 0.55 ? mix(0.035, tint, material.x / 0.55)
                                      : mix(tint, 1.0, (material.x - 0.55) / 0.45);
        tint = mix(base, 1.0, broadRisk * grade.w * 0.42);
    }
    vec3 shaded = mix(backdrop, tintColor.rgb, tint);
    float topLight = pow(1.0 - fragCoord.y, 3.0) * 0.035;
    float rim = edge * (0.012 + 0.027 * max(0.0, dot(normal, light)));
    if (captured) {
        float luminance = dot(backdrop, vec3(0.2126, 0.7152, 0.0722));
        // Bright scenery needs more tint to keep foreground labels readable.
        float risk = modern && dot(tintColor.rgb, LUMA) > 0.55 ? 1.0 - luminance : luminance;
        float protection = smoothstep(0.35, 0.9, risk) * tintColor.a * grade.w;
        shaded = mix(shaded, tintColor.rgb, protection * (modern ? 0.18 + 0.82 * material.x : 1.0));
        topLight += 0.019 * pow(1.0 - fragCoord.x, 3.0);
    }
    if (quality == 4 && !legacy) {
        float facing = max(0.0, dot(normal, light));
        rim += pow(bevel, 3.0) * (0.012 + facing * 0.036);
    }
    if (captured && !legacy) {
        float fresnel = pow(bevel, 4.0);
        float glint = pow(max(dot(normal, light), 0.0), 6.0);
        rim += lens.w * fresnel * (0.024 + 0.17 * glint);
    }
    if (legacy) { topLight *= 0.35; rim = 0.0; }
    if (captured && quality == 4 && !legacy) {
        float caustic = exp(-100.0 * (bevel - 0.72) * (bevel - 0.72));
        float bounce = pow(max(0.0, dot(-normal, light)), 3.0);
        shaded += lens.w * caustic * bounce * vec3(0.043, 0.053, 0.077);
        shaded *= 1.0 - 0.058 * shoulder * (1.0 - bevel);
    }
    if (modern) {
        // Separate the dark rim and the near-white crest in physical pixels.
        float depth = max(-dist * guiScale, 0.0);
        float trough = (depth - 2.8 * thickness) / (1.25 + 0.4 * thickness);
        float crest = (depth - 1.0) / 0.85;
        shaded *= 1.0 - material.z * 0.61 * exp(-trough * trough);
        vec2 toCursor = pointer.xy - pixelCoord;
        float falloff = exp(-dot(toCursor, toCursor) / 630.0) * pointer.z;
        float spec = pow(max(0.0, dot(normal, light)), 5.0);
        // A narrow reflection opposite the key light picks up nearby scene colour.
        vec2 outside = clamp(uv + screenNormal * texelSize * (4.0 + bend), texelSize, 1.0-texelSize);
        vec3 reflected = texture(Sampler0, outside).rgb;
        float grazing = pow(max(dot(-normal, light), 0.0), 4.0);
        shaded += (1.0 - shaded) * reflected * grazing * lens.w * 0.23 * pow(shoulder, 3.0);
        float energy = exp(-crest * crest) * thickness * (0.055 + spec * 0.19 + falloff * 0.42);
        shaded += (1.0 - shaded) * clamp(lens.w * (energy + 0.08 * falloff), 0.0, 0.85);
    }
    shaded += vec3(0.53, 0.68, 0.95) * (topLight + rim);
    float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    shaded = clamp(shaded + (noise - 0.5) * finish.x / 255.0, 0.0, 1.0);
    float opacity = captured ? framebufferSize.w : tintColor.a;
    fragColor = vec4(shaded, coverage * opacity);
}
