#version 150

in vec2 texCoord;
in vec2 texelSize;
in float offset;

out vec4 fragColor;

uniform sampler2D Sampler0;

void main() {
    // Tent reconstruction with a continuous radius in source texels.
    vec2 stride = texelSize * max(0.35, offset) * 0.78;
    vec3 sum = vec3(0.0);
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            vec2 tap = vec2(float(x), float(y));
            float weight = (2.0 - abs(tap.x)) * (2.0 - abs(tap.y));
            vec2 uv = clamp(texCoord + tap * stride, texelSize * 0.5, 1.0 - texelSize * 0.5);
            vec3 c = texture(Sampler0, uv).rgb;
            sum += weight * c * c;
        }
    }
    fragColor = vec4(sqrt(sum / 16.0), 1.0);
}
