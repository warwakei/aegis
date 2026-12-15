// Per-frame optical transfer atlas. One thread per panel sample in top-left
// coordinates. Distances are in bevel widths, not physical screen pixels.
RaytracingAccelerationStructure slab : register(t0);
RWStructuredBuffer<uint2> atlas : register(u0);
cbuffer Panel : register(b0) {
    uint offset, w, h;
    float logicalW;
    float logicalH, radius, bevel, jitter;
    float centerX, centerY;
    uint bounces;
    float time;
};


static const float guiScale = 2.0;

// Match the texture-locked relief in gui_glass_rt.fsh, including its
// per-panel anchoring. Never use a clock or a frame number as a noise seed.
float seed(float2 p) {
    float3 v = frac(p.xyx * float3(.1031, .1030, .0973));
    v += dot(v, v.yzx + 33.33);
    return frac((v.x + v.y) * v.z) * 2. - 1.;
}
float field(float2 p) {
    float2 k = floor(p), f = frac(p);
    f = f*f*f*(f*(f*6.-15.)+10.);
    return lerp(lerp(seed(k),seed(k+float2(1,0)),f.x),
                lerp(seed(k+float2(0,1)),seed(k+1.),f.x), f.y);
}

bool hit(float3 p, float3 d, out float3 pos) {
    RayDesc ray = {p, .00003, d, 8.};
    RayQuery<RAY_FLAG_FORCE_OPAQUE> q;
    q.TraceRayInline(slab, RAY_FLAG_NONE, 255, ray);
    while (q.Proceed()) {}
    pos = p;
    if (q.CommittedStatus() != COMMITTED_TRIANGLE_HIT) return false;
    pos += d * q.CommittedRayT();
    return true;
}

// The mesh is an extrusion of a quarter round and two planes.
// Smooth the triangle normals, respecting the flat section at x <= 0.
float3 frontNormal(float3 p) {
    return normalize(float3(max(0., p.x), 0., max(.0001, p.z-.38)));
}

// Unpolarized glass/air reflectance. eta = n_in / n_out. TIR returns 1.
float fresnel(float c, float eta) {
    float t = sqrt(saturate(1. - eta*eta*(1. - c*c)));
    float2 a = float2(eta*c, c);
    float2 b = float2(t, eta*t);
    float2 r = (a-b) / max(a+b, .00001);
    return .5 * dot(r,r);
}

float4 spectral(float3 front,float3 eye,float3 normal,float ior,uint limit) {
    float3 back;
    float3 inside = refract(eye,normal,1./ior);
    if (!hit(front,inside,back)) return float4(0,0,0,0);
    float travel = front.x-back.x;
    float path = distance(front,back);
    float reflectivity = fresnel(saturate(-dot(eye,normal)), 1./ior);

    // Follow the reflected branch after the first rear hit. Both sides
    // contribute to the centroid of the return sampled from the live scene.
    // Avoid losing energy to the finite left edge of the unit mesh: once
    // inside the flat half and moving left, translate on the invariant planes.
    float3 origin = back;
    float3 dir = inside;
    float3 surface = float3(0.,0.,1.);
    float displacement = travel;
    float moment = 0., weight = 0., energy = 1.;
    [loop] for (uint i=0; i<limit; ++i) {
        dir = reflect(dir,surface);
        if (origin.x < 0. && dir.x < 0.) origin.x = -.001;
        float3 next;
        if (!hit(origin,dir,next)) break;
        displacement += origin.x-next.x;
        surface = next.z < .001 ? float3(0.,0.,1.) : frontNormal(next);
        float R = fresnel(saturate(abs(dot(surface,dir))), ior);
        float transmitted = energy*(1.-R);
        moment += displacement * transmitted;
        weight += transmitted;
        energy *= R;
        if (i>=1 && energy < .001) break;
        origin = next;
    }
    float ghost = weight > .0001 ? moment/weight : displacement;
    return float4(travel,path,reflectivity,ghost);
}

uint2 tracePixel(float2 uv) {
    float2 size = float2(logicalW, logicalH);
    float2 local = size * uv;
    float2 p = local - .5 * size;
    float halfMin = .5 * min(logicalW, logicalH);
    float r = min(halfMin, radius);
    float2 sd = abs(p) - size*.5 + r;
    float2 corner = max(sd, 0.);
    float dist = length(corner) + min(max(sd.x,sd.y),0.) - r;
    if (dist > 0.) return 0;

    float side = smoothstep(-1.75,1.75,sd.x-sd.y);
    float2 axis = dot(corner,corner) > .0001 ? corner : float2(side,1.-side);
    float2 n = normalize(axis) * (2.*step(0.,p)-1.);
    float width = max(.01, min(halfMin,clamp(halfMin*.64,3.,15.)*bevel));
    float spread = min(7.,width*guiScale*.27)*saturate(jitter*.5)/guiScale;
    // A normal ray crosses the two parallel planes at z=1.38 and z=0.
    // Its RGB travel and ghost are exactly zero and Fresnel is 0.04258.
    // Return the identical quantized pair without traversing the BVH.
    if (-dist >= width+spread) return uint2(0x800B8D00u,0x80808080u);
    if (-dist < width+spread && spread > 0.) {
        float2 anchor = (local - dist*n)*guiScale;
        float relief = .61*field(anchor/29.) + .23*field(anchor/10.) + .16*field(anchor/3.);
        width = min(width+spread*relief,halfMin);
    }
    float u = saturate(1. + dist/max(width,.0001));
    float x = min(.9961, u*u*(2.-u));
    // Tilt the incident ray toward a slowly moving viewpoint. Aim through
    // the front surface so that no lateral motion creeps into the flat core.
    float2 view = float2(centerX,centerY)*.077 + (uv-.5)*.064
                + float2(sin(time*.72),cos(time*.57))*.027;
    float3 eye = normalize(float3(dot(view,n)*smoothstep(0.,.55,u),0.,-1.));
    float3 aim = float3(x,0.,.38+sqrt(1.-x*x));
    float3 front, back;
    if (!hit(aim-eye, eye, front)) return 0;
    float3 normal = frontNormal(front);
    // At normal incidence the three paths coincide exactly.
    uint limit = u<=0. ? 0u : (u<.44 ? 1u : (u<.7 ? 2u : bounces));
    float4 green = spectral(front,eye,normal,1.52,limit);
    if(green.y<=0.) return 0;
    float4 delta=0;
    [branch] if(u>0.) {
        float4 red=spectral(front,eye,normal,1.51325,limit);
        float4 blue=spectral(front,eye,normal,1.53147,limit);
        if(red.y>0.) delta.xz=red.xw-green.xw;
        if(blue.y>0.) delta.yw=blue.xw-green.xw;
    }
    uint4 bands=uint4(128.5+127.*clamp(delta/float4(.04,.04,.5,.5),-1.,1.));
    uint3 rgb=uint3(saturate(green.xyz/float3(1.5,2.5,1.))*255.+.5);
    uint alpha=uint(128.5+clamp(green.w/3.,-1.,1.)*127.);
    return uint2(rgb.x|(rgb.y<<8)|(rgb.z<<16)|(alpha<<24),
                 bands.x|(bands.y<<8)|(bands.z<<16)|(bands.w<<24));
}

[numthreads(8,8,1)]
void main(uint3 id : SV_DispatchThreadID) {
    if (id.x >= w || id.y >= h) return;
    float2 uv = (float2(id.xy)+.5)/float2(w,h);
    atlas[offset + id.y*w + id.x] = tracePixel(uv);
}

