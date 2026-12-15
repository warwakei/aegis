#version 150

in vec2 texCoord;
in vec2 texelSize;
in float offset;

out vec4 fragColor;

uniform sampler2D Sampler0;

void main() {
    // Thirteen taps. The central box suppresses subpixel flicker; the outer
    // ring catches fine, bright details before each 2x reduction.
    vec2 stride = texelSize * max(0.55, offset);
    vec3 sum = vec3(0.0);
    for (int y = -2; y <= 2; ++y) {
        for (int x = -2; x <= 2; ++x) {
            if ((abs(x) + abs(y)) % 2 != 0) continue;
            vec2 tap = vec2(float(x), float(y));
            float r = dot(tap, tap);
            float weight = r == 0.0 ? 4.0 : r == 2.0 ? 4.0 : r == 4.0 ? 2.0 : 1.0;
            vec2 uv = clamp(texCoord + tap * stride, texelSize * 0.5, 1.0 - texelSize * 0.5);
            vec3 c = texture(Sampler0, uv).rgb;
            sum += weight * c * c;
        }
    }
    fragColor = vec4(sqrt(sum / 32.0), 1.0);
}
