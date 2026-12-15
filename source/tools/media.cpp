#include <jni.h>
#include <winrt/Windows.Foundation.h>
#include <winrt/Windows.Foundation.Collections.h>
#include <winrt/Windows.Media.Control.h>
#include <string>

using namespace winrt;
using namespace Windows::Media::Control;
using Manager = GlobalSystemMediaTransportControlsSessionManager;
using Status = GlobalSystemMediaTransportControlsSessionPlaybackStatus;

extern "C" JNIEXPORT jobjectArray JNICALL Java_rich_util_sounds_WindowsMedia_snapshot(JNIEnv* env, jclass) {
    // All calls run on the same dedicated Java daemon thread.
    static thread_local Manager manager{nullptr};
    try {
        static thread_local bool initialized = (init_apartment(apartment_type::multi_threaded), true);
        if (!manager) manager = Manager::RequestAsync().get();
        auto session = manager.GetCurrentSession();
        auto playing = [](auto const& s) {
            return s && s.GetPlaybackInfo().PlaybackStatus() == Status::Playing;
        };
        if (!playing(session)) {
            for (auto const& candidate : manager.GetSessions()) {
                if (playing(candidate)) { session = candidate; break; }
            }
        }
        if (!session) return nullptr;
        auto status = session.GetPlaybackInfo().PlaybackStatus();
        if (status != Status::Playing && status != Status::Paused) return nullptr;
        auto props = session.TryGetMediaPropertiesAsync().get();
        if (!props || props.Title().empty()) return nullptr;
        auto timeline = session.GetTimelineProperties();
        auto pos = timeline.Position() - timeline.StartTime();
        auto length = timeline.EndTime() - timeline.StartTime();
        hstring values[] = {session.SourceAppUserModelId(), props.Title(), props.Artist(),
            to_hstring(pos.count()), to_hstring(length.count()), status == Status::Paused ? L"1" : L"0"};
        auto cls = env->FindClass("java/lang/String");
        if (!cls) return nullptr;
        auto result = env->NewObjectArray(6,cls,nullptr);
        if (!result) return nullptr;
        for (int i=0;i<6;i++) {
            auto str = env->NewString(reinterpret_cast<const jchar*>(values[i].c_str()), values[i].size());
            if (!str) return nullptr;
            env->SetObjectArrayElement(result,i,str);
        }
        return result;
    } catch (...) {
        manager = nullptr;
        return nullptr;
    }
}
