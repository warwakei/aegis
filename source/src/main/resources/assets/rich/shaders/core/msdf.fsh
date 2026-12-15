#version 150

in vec2 texCoord;
in vec4 charColor;
in float outlineWidth;
in vec4 outColor;
in float pxRange;
in vec2 atlasSize;

out vec4 fragColor;

uniform sampler2D Sampler0;

float median(float r, float g, float b) {
    return max(min(r, g), min(max(r, g), b));
}

// Integrate four subpixel samples. Resolve the median before averaging so
// independent MSDF edge channels do not bleed into each other at corners.
float distanceAt(vec2 uv, float scale) {
    vec3 rgb = texture(Sampler0, uv).rgb;
    return (median(rgb.r, rgb.g, rgb.b) - 0.5) * scale;
}

float coverage(vec4 distances) {
    return dot(clamp(distances / 0.68 + 0.5, 0.0, 1.0), vec4(0.25));
}

void main() {
    vec2 dx = dFdx(texCoord);
    vec2 dy = dFdy(texCoord);
    float footprint = max(length(dx * atlasSize), length(dy * atlasSize));
    float scale = max(pxRange / max(footprint, 0.0001), 0.68);
    vec2 a = 0.375 * dx + 0.125 * dy;
    vec2 b = 0.125 * dx - 0.375 * dy;
    vec4 distances = vec4(distanceAt(texCoord + a, scale), distanceAt(texCoord - a, scale),
                          distanceAt(texCoord + b, scale), distanceAt(texCoord - b, scale));
    // Tiny and rotated glyphs benefit from a second rotated sample pattern.
    vec4 other = distances;
    if (footprint > 2.0) {
        vec2 c = 0.375 * dx - 0.125 * dy;
        vec2 d = 0.125 * dx + 0.375 * dy;
        other = vec4(distanceAt(texCoord+c, scale), distanceAt(texCoord-c, scale),
                     distanceAt(texCoord+d, scale), distanceAt(texCoord-d, scale));
    }
    float blend = 0.5 * smoothstep(2.0, 3.5, footprint);
    float fill = mix(coverage(distances), coverage(other), blend);
    float alpha = fill * charColor.a;
    vec3 color = charColor.rgb;
    if (outlineWidth > 0.0) {
        float outer = mix(coverage(distances + outlineWidth), coverage(other + outlineWidth), blend);
        float border = max(0.0, outer - fill) * outColor.a;
        color = (color * alpha + outColor.rgb * border) / max(alpha + border, 0.0001);
        alpha += border;
    }
    if (alpha < 0.004) discard;
    fragColor = vec4(color, alpha);
}
