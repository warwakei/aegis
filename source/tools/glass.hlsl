// Unit cross-section of a rounded glass slab. The CPU builds the matching
// extruded mesh. One trace table serves all straight edges and corner normals.
RaytracingAccelerationStructure slab : register(t0);
RWStructuredBuffer<float4> profile : register(u0);

bool hit(float3 p, float3 d, out float3 pos) {
    RayDesc ray = {p, .00001, d, 8.0};
    RayQuery<RAY_FLAG_FORCE_OPAQUE> q;
    q.TraceRayInline(slab, RAY_FLAG_NONE, 255, ray);
    while (q.Proceed()) {}
    if (q.CommittedStatus() != COMMITTED_TRIANGLE_HIT) { pos = p; return false; }
    pos = p + d * q.CommittedRayT();
    return true;
}

[numthreads(64,1,1)]
void main(uint3 id : SV_DispatchThreadID) {
    float4 sum = 0;
    for (int i=0; i<4; ++i) {
        float x = (id.x + (i+.5)/4.) / 128.;
        float3 front, back;
        float3 eye = float3(0,0,-1);
        if (!hit(float3(x,0,2), eye, front)) continue;
        float3 n = normalize(front - float3(0,0,.38));
        float3 inside = refract(eye,n,1./1.52);
        if (!hit(front,inside,back)) continue;
        float path = distance(front,back);
        float f = .04258 + .95742 * pow(1-saturate(n.z),5);
        // Trace a secondary internal return from the rear plane.
        float3 bounce;
        float ghost = hit(back,reflect(inside,float3(0,0,1)),bounce)
            ? x-bounce.x : 0.;
        sum += float4(x-back.x,path,f,ghost);
    }
    profile[id.x] = sum*.25;
}
