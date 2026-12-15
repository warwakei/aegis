#version 150

in vec2 texCoord;
in vec2 texelSize;

out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform GlassData {
    vec4 resolution; // xy = framebuffer, z = saturation, w = reflect toggle
    vec4 tintColor;
    vec4 settings; // x = tint, y = edge glow
};

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// ---------------------------------------------------------------------------
// glass
// ---------------------------------------------------------------------------

vec3 adjustSaturation(vec3 color, float saturation) {
    float gray = dot(color, vec3(0.299, 0.587, 0.114));
    return mix(vec3(gray), color, saturation);
}

// combined sobel over the mask, gives a stable rim and a normal-ish gradient
vec3 boundary(vec2 uv) {
    vec2 bounds = texelSize * 0.5;
    vec2 gradient = vec2(0.0);
    float mean = 0.0;
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            vec2 pos = vec2(x, y);
            float mask = texture(MaskSampler, clamp(uv + pos * texelSize, bounds, 1.0 - bounds)).r;
            vec2 weight = 2.0 - abs(pos);
            gradient += pos * weight.yx * mask;
            mean += mask * weight.x * weight.y;
        }
    }
    return vec3(gradient * 0.25, mean / 16.0);
}

void main() {
    vec4 scene = texture(SceneSampler, texCoord);
    float maskValue = texture(MaskSampler, texCoord).r;

    if (maskValue < 0.001) {
        fragColor = scene;
        return;
    }

    float saturation = resolution.z;
    float doReflect = resolution.w;
    float tintIntensity = settings.x;
    float edgeGlowIntensity = settings.y;

    // optional mirror flip, gives the slab a sense of thickness
    vec2 blurUV = texCoord;
    if (doReflect > 0.5) {
        vec2 offset = texCoord - vec2(0.5);
        blurUV = vec2(0.5) + offset * 0.7;
    }

    vec3 profile = boundary(texCoord);
    vec2 refraction = profile.xy * texelSize * 9.0;
    vec2 limit = texelSize * 0.5;

    // chromatic split, red sits closest to the surface, blue deepest
    vec3 blurChromatic = vec3(
    texture(BlurSampler, clamp(blurUV + refraction * 1.40, limit, 1.0 - limit)).r,
    texture(BlurSampler, clamp(blurUV + refraction * 1.00, limit, 1.0 - limit)).g,
    texture(BlurSampler, clamp(blurUV + refraction * 0.60, limit, 1.0 - limit)).b
    );
    vec3 blurBase = texture(BlurSampler, clamp(blurUV, limit, 1.0 - limit)).rgb;
    vec3 blurMix = mix(blurBase, blurChromatic, 0.50);

    vec3 glassColor = adjustSaturation(blurMix, saturation);

    if (tintIntensity > 0.001) {
        glassColor = mix(glassColor, tintColor.rgb, tintIntensity);
    }

    float edge = clamp(length(profile.xy) + 0.45 * abs(maskValue - profile.z), 0.0, 1.0);

    if (edgeGlowIntensity > 0.001) {
        vec3 glowColor = (tintColor.a < 0.01) ? vec3(1.0) : tintColor.rgb;
        glassColor += edge * glowColor * edgeGlowIntensity * 1.25;
    }

    // fresnel rim plus a faint internal sheen, both edge driven
    float fresnel = pow(edge, 1.8) * 0.35;
    glassColor += fresnel * 0.12;
    glassColor += pow(edge, 4.0) * 0.05 * vec3(0.85, 0.92, 1.0);

    // a couple of glints only along the rim, never inside the slab
    float glint = step(0.9965, hash12(floor(texCoord * resolution.xy * 0.85)));
    glassColor += glint * 0.06 * edge;

    glassColor = clamp(glassColor, vec3(0.0), vec3(1.0));
    glassColor += (hash12(floor(texCoord * resolution.xy)) - 0.5) * (1.0 / 255.0);

    fragColor = mix(scene, vec4(clamp(glassColor, 0.0, 1.0), 1.0), maskValue);
}
