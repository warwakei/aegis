#version 150

layout(std140) uniform BlurData {
    vec4 rect;
    vec4 screen; // xy = screen size, z = gui scale, w = blur radius
    vec4 framebufferSize;
    vec4 radii;
    vec4 color; // tint
    vec4 lens;     // bend, width, dispersion, specular
    vec4 grade;    // saturation, contrast, exposure, automatic tint
    vec4 finish;   // grain, light angle, edge diffusion, jitter
    vec4 material; // tint, diffusion, dark edge, clarity
    vec4 pointer;  // local position, intensity, reserved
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
in vec2 resolution;

out vec4 fragColor;

uniform sampler2D Sampler0;

const int BLUR_PAIRS = 48;

float roundedBoxSDF(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.yz : r.xw;
    r.x = (p.y > 0.0) ? r.y : r.x;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// ---------------------------------------------------------------------------
// blur
// ---------------------------------------------------------------------------

vec4 sampleQualityBlur(vec2 uv, float radius, vec2 jitter) {
    vec4 accum = vec4(0.0);
    float weightSum = 0.0;

    vec2 direction = vec2(cos(jitter.x), sin(jitter.x));
    mat2 rotate = mat2(-0.73736888, 0.67549029, -0.67549029, -0.73736888);
    vec2 limit = texelSize * 0.5;
    for (int i = 0; i < BLUR_PAIRS; ++i) {
        float t = (float(i) + 0.5 + 0.3 * jitter.y) / float(BLUR_PAIRS);
        vec2 shift = sqrt(t) * radius * direction * texelSize;
        vec4 a = texture(Sampler0, clamp(uv + shift, limit, 1.0 - limit));
        vec4 b = texture(Sampler0, clamp(uv - shift, limit, 1.0 - limit));
        float w = exp(-2.0 * t);
        accum += vec4(a.rgb*a.rgb + b.rgb*b.rgb, a.a+b.a) * w;
        weightSum += 2.0 * w;
        direction = rotate * direction;
    }
    accum /= weightSum;
    return vec4(sqrt(accum.rgb), accum.a);
}

void main() {
    vec2 halfSize = rectSize * 0.5;
    vec2 center = pixelCoord - halfSize;

    float maxRadius = min(halfSize.x, halfSize.y);
    vec4 rRadii = min(cornerRadii, vec4(maxRadius));

    float dist = roundedBoxSDF(center, halfSize, rRadii);

    float pixelWidth = 0.72 * length(vec2(dFdx(dist), dFdy(dist)));
    float smoothing = max(pixelWidth, 0.5 / guiScale);
    float alpha = 1.0 - smoothstep(-smoothing, smoothing, dist);

    if (alpha < 0.01) {
        discard;
    }

    vec2 jitter = vec2(
    hash12(floor(gl_FragCoord.xy) + vec2(3.17, 9.31)) - 0.5,
    hash12(floor(gl_FragCoord.yx) + vec2(6.77, 1.29)) - 0.5
    );

    vec4 blurred = sampleQualityBlur(texCoord, max(0.85, blurRadius * 1.35), jitter);

    // keep a hint of the sharp source so text behind the blur does not die
    vec4 centerSample = texture(Sampler0, texCoord);
    vec3 enhanced = mix(blurred.rgb, centerSample.rgb, 0.055);

    // local contrast lift plus a gentle vignette keeps glass from looking flat
    float vignette = 1.0 - smoothstep(0.15, 1.30, length((fragCoord - 0.5) * vec2(1.08, 0.92)));
    float localContrast = dot(abs(centerSample.rgb - blurred.rgb), vec3(0.3333));
    enhanced += (0.055 + localContrast * 0.18) * vignette * (0.50 + 0.50 * tintColor.a);

    vec3 finalColor = mix(enhanced, tintColor.rgb, tintColor.a * 0.94);

    // ordered-ish dither, cheaper on the eyes than raw noise
    finalColor += (hash12(floor(gl_FragCoord.xy)) - 0.5) * (1.0 / 255.0);
    finalColor = clamp(finalColor, vec3(0.0), vec3(1.0));

    fragColor = vec4(finalColor, alpha);
}
