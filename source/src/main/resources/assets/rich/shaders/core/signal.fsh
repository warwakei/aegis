#version 150
layout(std140) uniform SignalData {
    vec4 rect;
    vec4 viewport;
    vec4 lowColor;
    vec4 highColor;
    vec4 levels[12];
};
in vec2 uv;
out vec4 fragColor;

float level(int index) {
    int i = clamp(index, 0, int(viewport.z)-1);
    return clamp(levels[i / 4][i % 4],0.0,1.0);
}

// Quadratic B-spline through adjacent magnitudes. Use Euclidean distance
// to the curve so steep segments keep the same thickness as flat ones.
float curve(int i, float t) {
    float a = level(i-1), b = level(i), c = level(i+1);
    return 0.5 * (a + b) + (b-a)*t + (a - 2.0*b + c) * (0.5*t*t);
}

void main() {
    float x = uv.x * viewport.z;
    float y = (1.0 - uv.y) * rect.w;
    float aa = max(0.25, fwidth(y) * 0.68);
    int mode = int(viewport.w);
    vec4 color = mix(lowColor,highColor,smoothstep(0.0,1.0,uv.x));
    if (mode >= 2) {
        float pitch = rect.z / viewport.z;
        int i = int(floor(x));
        float amp = curve(i, fract(x));
        float dy = y - (1.0 + amp * (rect.w-2.0));
        vec2 p = vec2(x*pitch, y);
        float squared = 1e5;
        for (int j = -1; j <= 1; ++j) {
            vec2 previous = vec2(float(i+j)*pitch,1.0 + curve(i+j,0.0)*(rect.w-2.0));
            for (int s = 1; s <= 6; ++s) {
                float t = float(s)/6.0;
                vec2 next = vec2((float(i+j)+t)*pitch,1.0+curve(i+j,t)*(rect.w-2.0));
                vec2 seg = next - previous;
                vec2 d = p - previous;
                d -= seg * clamp(dot(d,seg)/dot(seg,seg),0.0,1.0);
                squared = min(squared,dot(d,d));
                previous = next;
            }
        }
        float dist = sqrt(squared);
        float line = 1.0 - smoothstep(0.16, 0.88, dist);
        float fill = 0.31 * (1.0-uv.y) * (1.0-smoothstep(-aa,aa,dy));
        if (mode == 3) color.rgb = mix(color.rgb,vec3(1.0,0.42,0.27), smoothstep(0.5,0.92,amp));
        color.a *= clamp(line + fill + 0.25 * exp(-dist * 0.7),0.0,1.0);
    } else {
        float pitch = rect.z / viewport.z;
        float h = 1.2 + level(int(x)) * (rect.w-1.6);
        float center = mode == 1 ? rect.w * 0.5 : h * 0.5 + 0.2;
        vec2 halfSize = vec2(pitch * 0.335,h*0.5);
        float r = min(halfSize.x,halfSize.y);
        vec2 q = abs(vec2((fract(x)-0.5)*pitch,y-center))-halfSize+r;
        float sdf = length(max(q,0.0)) + min(max(q.x,q.y),0.0) - r;
        color.rgb = mix(color.rgb,vec3(1.0),0.16*smoothstep(0.4,1.0,1.0-uv.y));
        color.a *= 1.0 - smoothstep(-aa,aa,sdf);
    }
    fragColor = color;
}
