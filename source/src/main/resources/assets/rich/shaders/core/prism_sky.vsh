#version 150
layout(std140) uniform SkyData { vec4 screen; vec4 look; };
out vec2 uv;
void main(){
    vec2 points[6]=vec2[](vec2(0,0),vec2(1,0),vec2(1,1),vec2(0,0),vec2(1,1),vec2(0,1));
    uv=points[gl_VertexID];
    gl_Position=vec4(uv*2.-1.,0.,1.);
}
