#version 150

in vec2 texCoord;

out vec4 fragColor;

uniform sampler2D BeforeSampler;
uniform sampler2D AfterSampler;
uniform sampler2D DepthBeforeSampler;
uniform sampler2D DepthAfterSampler;

layout(std140) uniform MaskData {
    vec4 params; // xy = target size
};

void main() {
    float depthBefore = texture(DepthBeforeSampler, texCoord).r;
    float depthAfter = texture(DepthAfterSampler, texCoord).r;

    // depth is the cheap path: anything drawn closer than the scene is geometry
    float depthDiff = depthBefore - depthAfter;
    float result = smoothstep(0.00003, 0.00016, depthDiff);
    if (result < 1.0) {
        vec3 delta = abs(texture(AfterSampler, texCoord).rgb - texture(BeforeSampler, texCoord).rgb);
        float peak = max(delta.r, max(delta.g, delta.b));
        result = max(result, smoothstep(1.5 / 255.0, 5.0 / 255.0, peak));
    }
    fragColor = vec4(vec3(result), 1.0);
}
