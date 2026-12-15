#version 150
layout(std140) uniform SignalData {
    vec4 rect;
    vec4 viewport;
    vec4 lowColor;
    vec4 highColor;
    vec4 levels[12];
};
out vec2 uv;
void main() {
    vec2 corners[6] = vec2[](vec2(0,0),vec2(1,0),vec2(1,1),vec2(0,0),vec2(1,1),vec2(0,1));
    uv = corners[gl_VertexID];
    vec2 p = (rect.xy + uv * rect.zw) / viewport.xy;
    gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0);
}
