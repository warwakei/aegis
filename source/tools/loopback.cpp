#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#include <ks.h>
#include <ksmedia.h>
#include <wrl/client.h>
#include <jni.h>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <cwchar>
#include <memory>

namespace {
using Microsoft::WRL::ComPtr;
struct FreeTask {
    void operator()(void* p) const noexcept { CoTaskMemFree(p); }
};
template<class T> using TaskPtr = std::unique_ptr<T, FreeTask>;

struct Mix {
    UINT channels = 0, stride = 0, bytes = 0;
    bool floating = false;
    bool parse(const WAVEFORMATEX& fmt) {
        channels = fmt.nChannels;
        stride = fmt.nBlockAlign;
        bytes = fmt.wBitsPerSample / 8;
        if (!channels || !bytes || channels * bytes != stride || fmt.wBitsPerSample % 8) return false;
        if (fmt.nSamplesPerSec < 8000 || fmt.nSamplesPerSec > 192000) return false;
        WORD tag = fmt.wFormatTag;
        if (tag == WAVE_FORMAT_EXTENSIBLE) {
            if (fmt.cbSize < sizeof(WAVEFORMATEXTENSIBLE) - sizeof(WAVEFORMATEX)) return false;
            const GUID& sub = reinterpret_cast<const WAVEFORMATEXTENSIBLE&>(fmt).SubFormat;
            if (sub == KSDATAFORMAT_SUBTYPE_IEEE_FLOAT) tag = WAVE_FORMAT_IEEE_FLOAT;
            else if (sub == KSDATAFORMAT_SUBTYPE_PCM) tag = WAVE_FORMAT_PCM;
        }
        floating = tag == WAVE_FORMAT_IEEE_FLOAT;
        return floating ? bytes == sizeof(float) : tag == WAVE_FORMAT_PCM && bytes <= 4;
    }

    float read(const BYTE* p) const {
        if (floating) {
            float value;
            std::memcpy(&value, p, sizeof(value));
            return value;
        }
        if (bytes == 1) return (float(*p) - 128.f) / 128.f;
        // PCM with fewer valid bits is left-aligned in the sample container.
        int32_t sample = 0;
        std::memcpy(reinterpret_cast<BYTE*>(&sample) + 4 - bytes, p, bytes);
        return float(sample) / 2147483648.f;
    }

    void stereo(const BYTE* p, float* dst) const {
        dst[0] = read(p);
        dst[1] = channels == 1 ? dst[0] : read(p + bytes);
        // Include center, bass and surround information in the meter.
        for (UINT c = 2; c < channels; ++c) dst[c % 2] += read(p + c * bytes);
        if (channels > 2) {
            dst[0] /= float((channels + 1) / 2);
            dst[1] /= float(channels / 2);
        }
    }
};

HRESULT endpoint(IMMDeviceEnumerator* devices, IMMDevice** result, TaskPtr<wchar_t>& id) {
    HRESULT hr = devices->GetDefaultAudioEndpoint(eRender, eConsole, result);
    if (FAILED(hr)) return hr;
    LPWSTR value = nullptr;
    hr = (*result)->GetId(&value);
    id.reset(value);
    return hr;
}

// Own the stream and every COM interface on the same Java daemon thread.
// No native handles escape this stack, even on device removal or JNI exceptions.
HRESULT listen(JNIEnv* env, jobject receiver, jmethodID update, float* output, UINT capacity) {
    ComPtr<IMMDeviceEnumerator> devices;
    HRESULT hr = CoCreateInstance(__uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL,
                                  IID_PPV_ARGS(&devices));
    if (FAILED(hr)) return hr;
    ComPtr<IMMDevice> speakers;
    TaskPtr<wchar_t> active;
    hr = endpoint(devices.Get(), speakers.GetAddressOf(), active);
    if (FAILED(hr)) return hr;
    ComPtr<IAudioClient> stream;
    hr = speakers->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr,
                            reinterpret_cast<void**>(stream.GetAddressOf()));
    if (FAILED(hr)) return hr;
    WAVEFORMATEX* raw = nullptr;
    hr = stream->GetMixFormat(&raw);
    TaskPtr<WAVEFORMATEX> format(raw);
    if (FAILED(hr)) return hr;
    Mix mix;
    if (!mix.parse(*format)) return AUDCLNT_E_UNSUPPORTED_FORMAT;
    // LOOPBACK on a render endpoint only. Never open an input device.
    hr = stream->Initialize(AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK,
                            1000000, 0, format.get(), nullptr);
    if (FAILED(hr)) return hr;
    ComPtr<IAudioCaptureClient> buffer;
    hr = stream->GetService(IID_PPV_ARGS(&buffer));
    if (FAILED(hr)) return hr;
    hr = stream->Start();
    if (FAILED(hr)) return hr;
    struct Stop { IAudioClient* client; ~Stop() { client->Stop(); } } stop{stream.Get()};
    ULONGLONG nextCheck = GetTickCount64() + 1000;
    for (;;) {
        UINT count = 0;
        for (unsigned packet = 0; packet < 32; ++packet) {
            BYTE* samples = nullptr;
            UINT frames = 0;
            DWORD flags = 0;
            hr = buffer->GetBuffer(&samples, &frames, &flags, nullptr, nullptr);
            if (hr == AUDCLNT_S_BUFFER_EMPTY) break;
            if (FAILED(hr)) return hr;
            // Keep the most recent samples if the reader was delayed.
            UINT take = std::min(frames, capacity);
            UINT keep = std::min(count, capacity - take);
            if (keep && keep < count)
                std::memmove(output, output + 2 * (count - keep), 2 * keep * sizeof(float));
            count = keep;
            if ((flags & AUDCLNT_BUFFERFLAGS_SILENT) || !samples) {
                std::fill_n(output + 2 * count, 2 * take, 0.f);
            } else {
                for (UINT i = 0; i < take; ++i)
                    mix.stereo(samples + (frames - take + i) * mix.stride, output + 2 * (count + i));
            }
            count += take;
            hr = buffer->ReleaseBuffer(frames);
            if (FAILED(hr)) return hr;
        }
        // Even when Windows sends no silence packets Java can expire the mix.
        jboolean keep = env->CallBooleanMethod(receiver, update, jint(format->nSamplesPerSec), jint(count));
        if (env->ExceptionCheck() || !keep) return S_OK;
        if (GetTickCount64() >= nextCheck) {
            ComPtr<IMMDevice> next;
            TaskPtr<wchar_t> id;
            hr = endpoint(devices.Get(), next.GetAddressOf(), id);
            if (FAILED(hr)) return hr;
            if (std::wcscmp(id.get(), active.get()) != 0) return S_FALSE;
            nextCheck = GetTickCount64() + 1000;
        }
        Sleep(10);
    }
}
}

extern "C" JNIEXPORT jint JNICALL Java_rich_util_sounds_SystemSpectrum_capture(
        JNIEnv* env, jobject self, jobject samples) {
    jclass type = env->GetObjectClass(self);
    if (!type) return E_FAIL;
    jmethodID callback = env->GetMethodID(type, "update", "(II)Z");
    if (!callback) return E_FAIL;
    auto* out = static_cast<float*>(env->GetDirectBufferAddress(samples));
    jlong capacity = env->GetDirectBufferCapacity(samples); // FloatBuffer units
    if (!out || capacity < 2 || capacity > 8192) return E_INVALIDARG;
    HRESULT hr = CoInitializeEx(nullptr, COINIT_MULTITHREADED);
    if (FAILED(hr)) return hr;
    hr = listen(env, self, callback, out, UINT(capacity / 2));
    SecureZeroMemory(out, size_t(capacity) * sizeof(float));
    CoUninitialize();
    return hr;
}
