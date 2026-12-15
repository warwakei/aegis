#define NOMINMAX
#include <windows.h>
#include <dxgi1_6.h>
#include <d3d12.h>
#include <wrl/client.h>
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <stdexcept>
#include <vector>
#include <string>
#include <array>
#include <chrono>
#include <memory>
#include <mutex>
#include <unordered_map>
#include "trace.h"
#include "live_trace.h"

namespace {
using Microsoft::WRL::ComPtr;
using Buffer = ComPtr<ID3D12Resource>;
using Device = ComPtr<ID3D12Device5>;
void check(HRESULT hr) { if (FAILED(hr)) throw std::runtime_error("DXR HRESULT " + std::to_string(hr)); }

// Join DXGI -> CUDA -> NVML by adapter LUID and PCI bus, never by enumeration order.
struct Library {
    HMODULE h;
    Library(const wchar_t* name): h(LoadLibraryExW(name,nullptr,LOAD_LIBRARY_SEARCH_SYSTEM32)) {}
    ~Library(){ if(h) FreeLibrary(h); }
    template<class... T> int call(const char* name,T... args) {
        auto fn = h ? GetProcAddress(h,name) : nullptr;
        return fn ? reinterpret_cast<int(WINAPI*)(T...)>(fn)(args...) : -1;
    }
};
struct Loads {
    Library cu{L"nvcuda.dll"}, nv{L"nvml.dll"};
    bool ready = nv.call("nvmlInit_v2")==0;
    ~Loads(){ if(ready) nv.call("nvmlShutdown"); }
    int operator()(LUID luid) {
        int count=0;
        if(!ready || cu.call("cuInit",0u) || cu.call("cuDeviceGetCount",&count)) return 101;
        for(int i=0;i<count;i++){
            int dev;
            LUID id{};
            unsigned node;
            if(cu.call("cuDeviceGet",&dev,i) || cu.call("cuDeviceGetLuid",&id,&node,dev)
               || memcmp(&id,&luid,sizeof id)) continue;
            char pci[64]{};
            void* handle=nullptr;
            struct {unsigned gpu,mem;} util{};
            if(!cu.call("cuDeviceGetPCIBusId",pci,64,dev)
               && !nv.call("nvmlDeviceGetHandleByPciBusId_v2",pci,&handle)
               && !nv.call("nvmlDeviceGetUtilizationRates",handle,&util))
                return int(util.gpu);
        }
        return 101;
    }
};
struct Adapter {
    ComPtr<IDXGIAdapter1> gpu;
    DXGI_ADAPTER_DESC1 desc;
    int rank,load=101;
};
std::vector<Adapter> candidates() {
    ComPtr<IDXGIFactory1> factory;
    check(CreateDXGIFactory1(IID_PPV_ARGS(&factory)));
    std::vector<Adapter> list;
    for(UINT i=0;;i++){
        Adapter a{};
        auto hr=factory->EnumAdapters1(i,&a.gpu);
        if(hr==DXGI_ERROR_NOT_FOUND) break;
        check(hr);
        check(a.gpu->GetDesc1(&a.desc));
        if(a.desc.VendorId!=0x10de || (a.desc.Flags&DXGI_ADAPTER_FLAG_SOFTWARE)) continue;
        auto name=wcsstr(a.desc.Description,L"RTX ");
        if(!name) continue;
        a.rank=_wtoi(name+4);
        if(a.rank<2060 || a.rank>9999) continue;
        if(wcsstr(name,L"Ti")) a.rank++;
        if(wcsstr(name,L"SUPER")) a.rank++;
        list.push_back(a);
    }
    if(list.size()>1){
        Loads sample;
        for(auto& a:list) a.load=sample(a.desc.AdapterLuid);
    }
    std::stable_sort(list.begin(),list.end(),[](auto& a,auto& b){
        return a.rank!=b.rank ? a.rank>b.rank : a.load<b.load;
    });
    return list;
}
struct OpticalDevice {
    Device device;
    ComPtr<ID3D12GraphicsCommandList4> cmd;
    std::vector<Buffer> keep;
    Buffer buffer(UINT64 size, D3D12_HEAP_TYPE heap, D3D12_RESOURCE_STATES state, const void* src=nullptr) {
        D3D12_HEAP_PROPERTIES props{};
        props.Type=heap;
        props.CreationNodeMask=props.VisibleNodeMask=1;
        D3D12_RESOURCE_DESC desc{};
        desc.Dimension=D3D12_RESOURCE_DIMENSION_BUFFER;
        desc.Width=size; desc.Height=desc.DepthOrArraySize=desc.MipLevels=desc.SampleDesc.Count=1;
        desc.Layout=D3D12_TEXTURE_LAYOUT_ROW_MAJOR;
        if(heap==D3D12_HEAP_TYPE_DEFAULT) desc.Flags=D3D12_RESOURCE_FLAG_ALLOW_UNORDERED_ACCESS;
        Buffer b;
        check(device->CreateCommittedResource(&props,D3D12_HEAP_FLAG_NONE,&desc,state,nullptr,IID_PPV_ARGS(&b)));
        if(src){
            void* ptr;
            check(b->Map(0,nullptr,&ptr));
            memcpy(ptr,src,size);
            b->Unmap(0,nullptr);
        }
        keep.push_back(b);
        return b;
    }
    auto upload(const void* ptr,size_t bytes) {
        return buffer(bytes,D3D12_HEAP_TYPE_UPLOAD,D3D12_RESOURCE_STATE_GENERIC_READ,ptr)->GetGPUVirtualAddress();
    }
    auto buildAS(D3D12_BUILD_RAYTRACING_ACCELERATION_STRUCTURE_INPUTS inputs) {
        D3D12_RAYTRACING_ACCELERATION_STRUCTURE_PREBUILD_INFO info{};
        device->GetRaytracingAccelerationStructurePrebuildInfo(&inputs,&info);
        auto as=buffer(info.ResultDataMaxSizeInBytes,D3D12_HEAP_TYPE_DEFAULT,D3D12_RESOURCE_STATE_RAYTRACING_ACCELERATION_STRUCTURE);
        auto scratch=buffer(info.ScratchDataSizeInBytes,D3D12_HEAP_TYPE_DEFAULT,D3D12_RESOURCE_STATE_UNORDERED_ACCESS);
        D3D12_BUILD_RAYTRACING_ACCELERATION_STRUCTURE_DESC build{};
        build.Inputs=inputs;
        build.DestAccelerationStructureData=as->GetGPUVirtualAddress();
        build.ScratchAccelerationStructureData=scratch->GetGPUVirtualAddress();
        cmd->BuildRaytracingAccelerationStructure(&build,0,nullptr);
        D3D12_RESOURCE_BARRIER barrier{};
        barrier.Type=D3D12_RESOURCE_BARRIER_TYPE_UAV;
        barrier.UAV.pResource=as.Get();
        cmd->ResourceBarrier(1,&barrier);
        return build.DestAccelerationStructureData;
    }
    auto mesh(){
        struct Vertex {float x,y,z;};
        std::vector<Vertex> vertices;
        auto strip=[&](float x,float z,float u,float w){
            Vertex a{x,-1,z},b{x,1,z},c{u,-1,w},d{u,1,w};
            vertices.insert(vertices.end(),{a,b,c,c,b,d});
        };
        strip(-3,0,1,0);
        strip(-3,1.38f,0,1.38f);
        for(int i=0;i<256;i++){
            float a=i*1.570796327f/256,b=(i+1)*1.570796327f/256;
            strip(sinf(a),.38f+cosf(a),sinf(b),.38f+cosf(b));
        }
        D3D12_RAYTRACING_GEOMETRY_DESC geo{};
        geo.Flags=D3D12_RAYTRACING_GEOMETRY_FLAG_OPAQUE;
        geo.Triangles.VertexFormat=DXGI_FORMAT_R32G32B32_FLOAT;
        geo.Triangles.VertexCount=UINT(vertices.size());
        geo.Triangles.VertexBuffer={upload(vertices.data(),vertices.size()*sizeof(Vertex)),sizeof(Vertex)};
        D3D12_BUILD_RAYTRACING_ACCELERATION_STRUCTURE_INPUTS in{};
        in.Type=D3D12_RAYTRACING_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL;
        in.NumDescs=1; in.pGeometryDescs=&geo;
        D3D12_RAYTRACING_INSTANCE_DESC inst{};
        inst.Transform[0][0]=inst.Transform[1][1]=inst.Transform[2][2]=1;
        inst.InstanceMask=255;
        inst.AccelerationStructure=buildAS(in);
        in.Type=D3D12_RAYTRACING_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL;
        in.InstanceDescs=upload(&inst,sizeof inst);
        return buildAS(in);
    }
    void trace(IDXGIAdapter1* adapter,float* out) {
        check(D3D12CreateDevice(adapter,D3D_FEATURE_LEVEL_12_0,IID_PPV_ARGS(&device)));
        D3D12_FEATURE_DATA_D3D12_OPTIONS5 caps{};
        check(device->CheckFeatureSupport(D3D12_FEATURE_D3D12_OPTIONS5,&caps,sizeof caps));
        if(caps.RaytracingTier<D3D12_RAYTRACING_TIER_1_1) throw std::runtime_error("DXR 1.1 unavailable");
        ComPtr<ID3D12CommandQueue> queue;
        D3D12_COMMAND_QUEUE_DESC q{};
        check(device->CreateCommandQueue(&q,IID_PPV_ARGS(&queue)));
        ComPtr<ID3D12CommandAllocator> alloc;
        check(device->CreateCommandAllocator(q.Type,IID_PPV_ARGS(&alloc)));
        check(device->CreateCommandList(0,q.Type,alloc.Get(),nullptr,IID_PPV_ARGS(&cmd)));
        auto tlas=mesh();
        constexpr UINT bytes=512*sizeof(float);
        auto result=buffer(bytes,D3D12_HEAP_TYPE_DEFAULT,D3D12_RESOURCE_STATE_UNORDERED_ACCESS);
        auto readback=buffer(bytes,D3D12_HEAP_TYPE_READBACK,D3D12_RESOURCE_STATE_COPY_DEST);
        D3D12_ROOT_PARAMETER params[2]{};
        params[0].ParameterType=D3D12_ROOT_PARAMETER_TYPE_SRV;
        params[1].ParameterType=D3D12_ROOT_PARAMETER_TYPE_UAV;
        D3D12_ROOT_SIGNATURE_DESC layout{2,params};
        ComPtr<ID3DBlob> blob;
        check(D3D12SerializeRootSignature(&layout,D3D_ROOT_SIGNATURE_VERSION_1,&blob,nullptr));
        ComPtr<ID3D12RootSignature> sig;
        check(device->CreateRootSignature(0,blob->GetBufferPointer(),blob->GetBufferSize(),IID_PPV_ARGS(&sig)));
        D3D12_COMPUTE_PIPELINE_STATE_DESC desc{};
        desc.pRootSignature=sig.Get(); desc.CS={traceCode,sizeof traceCode};
        ComPtr<ID3D12PipelineState> pipeline;
        check(device->CreateComputePipelineState(&desc,IID_PPV_ARGS(&pipeline)));
        cmd->SetComputeRootSignature(sig.Get());
        cmd->SetPipelineState(pipeline.Get());
        cmd->SetComputeRootShaderResourceView(0,tlas);
        cmd->SetComputeRootUnorderedAccessView(1,result->GetGPUVirtualAddress());
        cmd->Dispatch(2,1,1);
        D3D12_RESOURCE_BARRIER barrier{};
        barrier.Transition={result.Get(),0,D3D12_RESOURCE_STATE_UNORDERED_ACCESS,D3D12_RESOURCE_STATE_COPY_SOURCE};
        cmd->ResourceBarrier(1,&barrier);
        cmd->CopyResource(readback.Get(),result.Get());
        check(cmd->Close());
        ComPtr<ID3D12Fence> fence;
        check(device->CreateFence(0,D3D12_FENCE_FLAG_NONE,IID_PPV_ARGS(&fence)));
        ID3D12CommandList* cmds[]={cmd.Get()};
        queue->ExecuteCommandLists(1,cmds);
        check(queue->Signal(fence.Get(),1));
        check(fence->SetEventOnCompletion(1,nullptr));
        check(device->GetDeviceRemovedReason());
        void* data;
        check(readback->Map(0,nullptr,&data));
        memcpy(out,data,bytes);
        readback->Unmap(0,nullptr);
    }
};
}
extern "C" JNIEXPORT jstring JNICALL Java_rich_util_render_RtGlass_bake(JNIEnv* env,jclass,jfloatArray output) {
    if(!output || env->GetArrayLength(output)!=512) return nullptr;
    try {
        for(auto& a:candidates()){
            try {
                std::array<float,512> data{};
                OpticalDevice{}.trace(a.gpu.Get(),data.data());
                if(!(data[1]>1.f && data[508]>.1f)) continue;
                env->SetFloatArrayRegion(output,0,512,data.data());
                auto name=std::wstring(a.desc.Description)+L" #"+std::to_wstring(a.desc.AdapterLuid.LowPart);
                if(a.load<=100) name+=L" ("+std::to_wstring(a.load)+L"%)";
                return env->NewString(reinterpret_cast<const jchar*>(name.data()),jsize(name.size()));
            } catch(const std::exception& e){ fprintf(stderr,"Aegis glass: %s\n",e.what()); }
        }
    } catch(...) {}
    return nullptr;
}

// Per-pixel live glass. All D3D12 calls stay on the Java worker. A frame uses
// one command list, one fence, and one tightly packed copy for the entire HUD.
namespace {
constexpr UINT MaxPixels=1048576, MaxPanels=64;
constexpr UINT64 TimerOffset=MaxPixels*8;
struct Panel {
    UINT offset,w,h;
    float logicalW,logicalH,radius,bevel,jitter,centerX,centerY;
};
struct Constants {
    Panel panel;
    UINT bounces;
    float time;
};
static_assert(sizeof(Panel)==40 && sizeof(Constants)==48);

struct LiveDevice : OpticalDevice {
    ComPtr<ID3D12CommandQueue> queue;
    ComPtr<ID3D12CommandAllocator> alloc;
    ComPtr<ID3D12RootSignature> sig;
    ComPtr<ID3D12PipelineState> pipeline;
    ComPtr<ID3D12Fence> fence;
    ComPtr<ID3D12QueryHeap> timer;
    UINT64 serial=0, frequency=0;
    D3D12_GPU_VIRTUAL_ADDRESS tlas;
    Buffer result,readback;
    BYTE* mapped=nullptr;

    void submit() {
        check(cmd->Close());
        ID3D12CommandList* cmds[]={cmd.Get()};
        queue->ExecuteCommandLists(1,cmds);
        check(queue->Signal(fence.Get(),++serial));
        // A null event makes this a blocking wait, on the worker only.
        if (fence->GetCompletedValue()<serial) check(fence->SetEventOnCompletion(serial,nullptr));
        check(device->GetDeviceRemovedReason());
    }

    explicit LiveDevice(IDXGIAdapter1* adapter) {
        check(D3D12CreateDevice(adapter,D3D_FEATURE_LEVEL_12_0,IID_PPV_ARGS(&device)));
        D3D12_FEATURE_DATA_D3D12_OPTIONS5 caps{};
        check(device->CheckFeatureSupport(D3D12_FEATURE_D3D12_OPTIONS5,&caps,sizeof caps));
        if(caps.RaytracingTier<D3D12_RAYTRACING_TIER_1_1) throw std::runtime_error("DXR 1.1 unavailable");

        D3D12_COMMAND_QUEUE_DESC q{};
        check(device->CreateCommandQueue(&q,IID_PPV_ARGS(&queue)));
        check(device->CreateCommandAllocator(q.Type,IID_PPV_ARGS(&alloc)));
        check(device->CreateCommandList(0,q.Type,alloc.Get(),nullptr,IID_PPV_ARGS(&cmd)));
        check(device->CreateFence(0,D3D12_FENCE_FLAG_NONE,IID_PPV_ARGS(&fence)));
        tlas=mesh();
        submit();

        D3D12_ROOT_PARAMETER params[3]{};
        params[0].ParameterType=D3D12_ROOT_PARAMETER_TYPE_SRV;
        params[1].ParameterType=D3D12_ROOT_PARAMETER_TYPE_UAV;
        params[2].ParameterType=D3D12_ROOT_PARAMETER_TYPE_32BIT_CONSTANTS;
        params[2].Constants.Num32BitValues=sizeof(Constants)/sizeof(UINT);
        D3D12_ROOT_SIGNATURE_DESC layout{3,params};
        ComPtr<ID3DBlob> blob;
        check(D3D12SerializeRootSignature(&layout,D3D_ROOT_SIGNATURE_VERSION_1,&blob,nullptr));
        check(device->CreateRootSignature(0,blob->GetBufferPointer(),blob->GetBufferSize(),IID_PPV_ARGS(&sig)));
        D3D12_COMPUTE_PIPELINE_STATE_DESC desc{};
        desc.pRootSignature=sig.Get();
        desc.CS={liveCode,sizeof liveCode};
        check(device->CreateComputePipelineState(&desc,IID_PPV_ARGS(&pipeline)));

        D3D12_QUERY_HEAP_DESC queries{D3D12_QUERY_HEAP_TYPE_TIMESTAMP,2,0};
        if(SUCCEEDED(queue->GetTimestampFrequency(&frequency)) && frequency)
            device->CreateQueryHeap(&queries,IID_PPV_ARGS(&timer));
        result=buffer(TimerOffset,D3D12_HEAP_TYPE_DEFAULT,D3D12_RESOURCE_STATE_UNORDERED_ACCESS);
        readback=buffer(TimerOffset+16,D3D12_HEAP_TYPE_READBACK,D3D12_RESOURCE_STATE_COPY_DEST);
        void* data;
        check(readback->Map(0,nullptr,&data));
        mapped=static_cast<BYTE*>(data);
    }

    ~LiveDevice(){
        D3D12_RANGE noWrites{};
        if(mapped) readback->Unmap(0,&noWrites);
    }

    double frame(const Panel* panels,int count,void* out,UINT pixels,UINT bounces,float time) {
        auto start=std::chrono::steady_clock::now();
        check(alloc->Reset());
        check(cmd->Reset(alloc.Get(),pipeline.Get()));
        if(timer) cmd->EndQuery(timer.Get(),D3D12_QUERY_TYPE_TIMESTAMP,0);
        cmd->SetComputeRootSignature(sig.Get());
        cmd->SetComputeRootShaderResourceView(0,tlas);
        cmd->SetComputeRootUnorderedAccessView(1,result->GetGPUVirtualAddress());
        for(int i=0;i<count;i++){
            // Writes are disjoint, so no inter-panel UAV barriers are needed.
            Constants args{panels[i],bounces,time};
            cmd->SetComputeRoot32BitConstants(2,sizeof(args)/sizeof(UINT),&args,0);
            cmd->Dispatch((panels[i].w+7)/8,(panels[i].h+7)/8,1);
        }
        UINT bytes=pixels*8;
        D3D12_RESOURCE_BARRIER barrier{};
        barrier.Transition={result.Get(),0,D3D12_RESOURCE_STATE_UNORDERED_ACCESS,D3D12_RESOURCE_STATE_COPY_SOURCE};
        cmd->ResourceBarrier(1,&barrier);
        cmd->CopyBufferRegion(readback.Get(),0,result.Get(),0,bytes);
        std::swap(barrier.Transition.StateBefore,barrier.Transition.StateAfter);
        cmd->ResourceBarrier(1,&barrier);
        if(timer) {
            cmd->EndQuery(timer.Get(),D3D12_QUERY_TYPE_TIMESTAMP,1);
            cmd->ResolveQueryData(timer.Get(),D3D12_QUERY_TYPE_TIMESTAMP,0,2,readback.Get(),TimerOffset);
        }
        submit();
        memcpy(out,mapped,bytes);
        if(timer) {
            UINT64 ticks[2];
            memcpy(ticks,mapped+TimerOffset,sizeof ticks);
            if(ticks[1]>ticks[0]) return double(ticks[1]-ticks[0])*1000./double(frequency);
        }
        return std::chrono::duration<double,std::milli>(std::chrono::steady_clock::now()-start).count();
    }
};

// Never pass pointers to Java. Handles can be closed twice safely and stale
// jobs cannot access a new device that happens to reuse the same address.
std::mutex liveGuard;
std::unordered_map<jlong,std::unique_ptr<LiveDevice>> liveDevices;
jlong nextHandle=0;
}
extern "C" JNIEXPORT jlong JNICALL Java_rich_util_render_RtGlass_openLive(JNIEnv* env,jclass,jstring adapter) {
    if(!adapter) return 0;
    try {
        jsize size=env->GetStringLength(adapter);
        if(size<1 || size>256) return 0;
        std::wstring name(size,L'\0');
        env->GetStringRegion(adapter,0,size,reinterpret_cast<jchar*>(name.data()));
        if(env->ExceptionCheck()) return 0;
        for(auto& a:candidates()){
            auto id=std::wstring(a.desc.Description)+L" #"+std::to_wstring(a.desc.AdapterLuid.LowPart);
            if(name!=id && !name.starts_with(id+L" (")) continue;
            auto gpu=std::make_unique<LiveDevice>(a.gpu.Get());
            std::lock_guard lock(liveGuard);
            jlong key=++nextHandle;
            liveDevices.emplace(key,std::move(gpu));
            return key;
        }
    } catch (const std::exception& e){ fprintf(stderr,"Aegis live DXR init: %s\n",e.what()); }
    catch (...) {}
    return 0;
}

extern "C" JNIEXPORT jdouble JNICALL Java_rich_util_render_RtGlass_traceLive(
        JNIEnv* env,jclass,jlong handle,jobject panels,jint count,jobject result,jint pixels,jint bounces,jfloat time) {
    if(!handle || !panels || !result || count<1 || count>int(MaxPanels) || pixels<1 || pixels>int(MaxPixels)
        || bounces<0 || bounces>4 || !std::isfinite(time)) return -1;
    if(env->GetDirectBufferCapacity(panels)<jlong(count)*40 || env->GetDirectBufferCapacity(result)<jlong(pixels)*8)
        return -1;
    auto input=env->GetDirectBufferAddress(panels);
    auto output=env->GetDirectBufferAddress(result);
    if(!input || !output) return -1;
    Panel local[MaxPanels];
    memcpy(local,input,count*sizeof(Panel));
    UINT64 end=0;
    for(int i=0;i<count;i++){
        auto& p=local[i];
        if(p.offset!=end || !p.w || !p.h || p.w>65535*8 || p.h>65535*8 ||
           !std::isfinite(p.logicalW) || !std::isfinite(p.logicalH) || p.logicalW<=0 || p.logicalH<=0 ||
           !std::isfinite(p.radius) || !std::isfinite(p.bevel) || !std::isfinite(p.jitter) ||
           !std::isfinite(p.centerX) || !std::isfinite(p.centerY)) return -1;
        end+=UINT64(p.w)*p.h;
    }
    if(end!=UINT64(pixels)) return -1;
    try {
        std::lock_guard lock(liveGuard);
        auto it=liveDevices.find(handle);
        if(it==liveDevices.end()) return -1;
        return it->second->frame(local,count,output,pixels,bounces,time);
    } catch(const std::exception& e){ fprintf(stderr,"Aegis live DXR frame: %s\n",e.what()); }
    catch (...) {}
    return -1;
}
extern "C" JNIEXPORT void JNICALL Java_rich_util_render_RtGlass_closeLive(JNIEnv*,jclass,jlong handle) {
    std::lock_guard lock(liveGuard);
    liveDevices.erase(handle);
}
