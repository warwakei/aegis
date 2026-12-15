#version 410 core

layout(std140) uniform Uniforms {
    mat4 uProjection;
    vec4 uRect;
    vec4 uParams;
    vec4 uParams2;
    vec4 uFillColor;
    vec4 uOutlineColor;
};

in vec2 vUV;
in vec2 vSize;

out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float sdArc(in vec2 p, in float sca, in float scb, in float ra, in float rb) {
    p.x = abs(p.x);
    float k = (scb * p.x > sca * p.y) ? length(p - vec2(sca, scb) * ra) : abs(length(p) - ra);
    return k - rb;
}

void main() {
    // local pixel space around the quad centre
    vec2 p = (vUV - 0.5) * vSize;

    float rotRad = radians(uParams.w);
    if (uParams.z <= 0.0 || uParams.y <= 0.0) discard;
    float degRad = radians(min(uParams.z, 360.0)) * 0.5;

    mat2 rotMat = mat2(cos(rotRad), -sin(rotRad), sin(rotRad), cos(rotRad));
    p = rotMat * p;

    float ra = uParams.x * 0.5 - uParams.y * 0.5;
    float rb = uParams.y * 0.5;
    float outlineThickness = max(uParams2.y, 0.0001);

    vec2 sc = vec2(sin(degRad), cos(degRad));

    float dist = sdArc(p, sc.x, sc.y, ra, rb);
    float edge = max(0.7 * length(vec2(dFdx(dist), dFdy(dist))), 0.0001);

    float arcAlpha = 1.0 - smoothstep(-edge, edge, dist);

    if (arcAlpha <= 0.0) {
        discard;
    }

    float inner = 1.0 - smoothstep(-edge, edge, dist + outlineThickness);
    float fill = inner * uFillColor.a;
    float border = max(arcAlpha - inner, 0.0) * uOutlineColor.a;
    float opacity = fill + border;
    vec3 rgb = (uFillColor.rgb * fill + uOutlineColor.rgb * border) / max(opacity, 0.00001);
    float dither = (hash12(floor(gl_FragCoord.xy)) - 0.5) / 255.0;
    fragColor = vec4(clamp(rgb + dither, 0.0, 1.0), opacity);
}
