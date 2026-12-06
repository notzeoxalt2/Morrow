#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <windows.h>
#include <dwmapi.h>
#include <shlobj.h>
#include <wrl.h>
#include <WebView2.h>
#include <jni.h>

#include <algorithm>
#include <cstdlib>
#include <atomic>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <cctype>
#include <cstdint>
#include <cstdio>
#include <cwctype>
#include <deque>
#include <functional>
#include <memory>
#include <mutex>
#include <sstream>
#include <stdexcept>
#include <string>
#include <thread>
#include <unordered_map>
#include <vector>

#ifdef __MINGW32__
#include "mingw_callback.h"
using morrow::Callback;
#else
using Microsoft::WRL::Callback;
#endif
using Microsoft::WRL::ComPtr;

extern "C" {
typedef struct mpv_handle mpv_handle;

typedef enum mpv_format {
    MPV_FORMAT_NONE = 0,
    MPV_FORMAT_STRING = 1,
    MPV_FORMAT_OSD_STRING = 2,
    MPV_FORMAT_FLAG = 3,
    MPV_FORMAT_INT64 = 4,
    MPV_FORMAT_DOUBLE = 5,
} mpv_format;

typedef enum mpv_event_id {
    MPV_EVENT_NONE = 0,
    MPV_EVENT_SHUTDOWN = 1,
} mpv_event_id;

typedef struct mpv_event {
    mpv_event_id event_id;
    int error;
    uint64_t reply_userdata;
    void *data;
} mpv_event;

// Subset of mpv/render.h used by the timeline preview (software renderer only).
typedef struct mpv_render_context mpv_render_context;
typedef struct mpv_render_param {
    int type;
    void *data;
} mpv_render_param;
}

// Event ids / render params used by the preview worker (values from mpv/client.h + render.h).
constexpr int kMpvEventEndFile = 7;
constexpr int kMpvEventPlaybackRestart = 21;
constexpr int kMpvRenderParamApiType = 1;
constexpr int kMpvRenderParamBlockForTargetTime = 12;
constexpr int kMpvRenderParamSwSize = 17;
constexpr int kMpvRenderParamSwFormat = 18;
constexpr int kMpvRenderParamSwStride = 19;
constexpr int kMpvRenderParamSwPointer = 20;
constexpr uint64_t kMpvRenderUpdateFrame = 1;

namespace {

HMODULE gModule = nullptr;
constexpr UINT WM_NUVIO_TASK = WM_APP + 0x4E50;
constexpr UINT_PTR NUVIO_TIMER_ID = 0x4E50;

// Caps on waiting for the player's own UI thread during teardown. Exceeding these means that
// thread is wedged; shutdown gives up rather than blocking the caller forever.
constexpr UINT kUiTaskTimeoutMs = 2000;
constexpr UINT kShutdownJoinTimeoutMs = 3000;
constexpr double kMaxVolumePercent = 200.0;

const wchar_t *kMessageWindowClass = L"NuvioPlayerBridgeMessageWindow";
const wchar_t *kContainerWindowClass = L"NuvioPlayerBridgeContainerWindow";
constexpr DWORD kDwmwaUseImmersiveDarkMode = 20;
constexpr DWORD kDwmwaUseImmersiveDarkModeLegacy = 19;
constexpr DWORD kDwmwaBorderColor = 34;
constexpr DWORD kDwmwaCaptionColor = 35;
constexpr DWORD kDwmwaTextColor = 36;

struct BorderlessFullscreenState {
    LONG_PTR style = 0;
    LONG_PTR exStyle = 0;
    WINDOWPLACEMENT placement = {};
};

std::mutex gBorderlessFullscreenMutex;
std::unordered_map<HWND, BorderlessFullscreenState> gBorderlessFullscreenStates;

// Remembered so the dark chrome can be restored after leaving borderless fullscreen:
// re-adding WS_CAPTION otherwise flashes a default white title bar.
struct DwmChromeColors {
    bool darkMode = false;
    COLORREF caption = 0;
    COLORREF border = 0;
    COLORREF text = 0;
};

std::mutex gDwmChromeMutex;
std::unordered_map<HWND, DwmChromeColors> gDwmChromeColors;

struct DisplaySleepInhibitRequest {
    std::mutex mutex;
    std::condition_variable condition;
    bool stop = false;
};

std::mutex gDisplaySleepInhibitMutex;
std::shared_ptr<DisplaySleepInhibitRequest> gDisplaySleepInhibitRequest;
std::thread *gDisplaySleepInhibitThread = nullptr;

void displaySleepInhibitThreadMain(std::shared_ptr<DisplaySleepInhibitRequest> request) {
    SetThreadExecutionState(ES_CONTINUOUS | ES_DISPLAY_REQUIRED | ES_SYSTEM_REQUIRED);

    std::unique_lock<std::mutex> lock(request->mutex);
    request->condition.wait(lock, [request] { return request->stop; });
    lock.unlock();

    SetThreadExecutionState(ES_CONTINUOUS);
}

bool setDisplaySleepInhibited(bool inhibited) {
    if (inhibited) {
        std::lock_guard<std::mutex> stateLock(gDisplaySleepInhibitMutex);
        if (gDisplaySleepInhibitThread != nullptr) return true;

        auto request = std::make_shared<DisplaySleepInhibitRequest>();
        try {
            gDisplaySleepInhibitThread = new std::thread(displaySleepInhibitThreadMain, request);
            gDisplaySleepInhibitRequest = request;
            return true;
        } catch (...) {
            gDisplaySleepInhibitRequest.reset();
            return false;
        }
    }

    std::shared_ptr<DisplaySleepInhibitRequest> request;
    std::thread *threadToJoin = nullptr;
    {
        std::lock_guard<std::mutex> stateLock(gDisplaySleepInhibitMutex);
        if (gDisplaySleepInhibitThread == nullptr) return true;

        request = gDisplaySleepInhibitRequest;
        threadToJoin = gDisplaySleepInhibitThread;
        gDisplaySleepInhibitThread = nullptr;
        gDisplaySleepInhibitRequest.reset();
    }

    if (request) {
        {
            std::lock_guard<std::mutex> requestLock(request->mutex);
            request->stop = true;
        }
        request->condition.notify_all();
    }
    if (threadToJoin != nullptr) {
        if (threadToJoin->joinable()) {
            threadToJoin->join();
        }
        delete threadToJoin;
    }
    return true;
}

std::wstring toWide(const std::string &value) {
    if (value.empty()) return std::wstring();
    int size = MultiByteToWideChar(CP_UTF8, 0, value.data(), (int)value.size(), nullptr, 0);
    if (size <= 0) return std::wstring();
    std::wstring result((size_t)size, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, value.data(), (int)value.size(), result.data(), size);
    return result;
}

std::string toUtf8(const std::wstring &value) {
    if (value.empty()) return std::string();
    int size = WideCharToMultiByte(CP_UTF8, 0, value.data(), (int)value.size(), nullptr, 0, nullptr, nullptr);
    if (size <= 0) return std::string();
    std::string result((size_t)size, '\0');
    WideCharToMultiByte(CP_UTF8, 0, value.data(), (int)value.size(), result.data(), size, nullptr, nullptr);
    return result;
}

std::string jstringToUtf8(JNIEnv *env, jstring value) {
    if (!value) return std::string();
    jsize length = env->GetStringLength(value);
    const jchar *chars = env->GetStringChars(value, nullptr);
    if (!chars) return std::string();
    std::wstring wide(reinterpret_cast<const wchar_t *>(chars), (size_t)length);
    env->ReleaseStringChars(value, chars);
    return toUtf8(wide);
}

jstring newJavaStringUtf8(JNIEnv *env, const std::string &value) {
    std::wstring wide = toWide(value);
    return env->NewString(reinterpret_cast<const jchar *>(wide.data()), (jsize)wide.size());
}

std::vector<std::string> jstringArrayToVector(JNIEnv *env, jobjectArray values) {
    std::vector<std::string> result;
    if (!values) return result;
    jsize count = env->GetArrayLength(values);
    result.reserve((size_t)count);
    for (jsize index = 0; index < count; index++) {
        jstring item = (jstring)env->GetObjectArrayElement(values, index);
        std::string value = jstringToUtf8(env, item);
        if (!value.empty()) {
            result.push_back(value);
        }
        env->DeleteLocalRef(item);
    }
    return result;
}

void throwJavaError(JNIEnv *env, const std::string &message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
    if (exceptionClass) {
        env->ThrowNew(exceptionClass, message.c_str());
    }
}

std::string trim(const std::string &value) {
    const char *spaces = " \t\r\n";
    size_t start = value.find_first_not_of(spaces);
    if (start == std::string::npos) return std::string();
    size_t end = value.find_last_not_of(spaces);
    return value.substr(start, end - start + 1);
}

std::string lowerCopy(std::string value) {
    std::transform(value.begin(), value.end(), value.begin(), [](unsigned char ch) {
        return (char)std::tolower(ch);
    });
    return value;
}

COLORREF rgbIntToColorRef(jint rgb) {
    BYTE red = (BYTE)((rgb >> 16) & 0xFF);
    BYTE green = (BYTE)((rgb >> 8) & 0xFF);
    BYTE blue = (BYTE)(rgb & 0xFF);
    return RGB(red, green, blue);
}

void setDwmWindowAttribute(HWND hwnd, DWORD attribute, const void *value, DWORD valueSize) {
    (void)DwmSetWindowAttribute(hwnd, attribute, value, valueSize);
}

bool getMonitorRect(HWND hwnd, bool workArea, RECT &rect) {
    HMONITOR monitor = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
    if (!monitor) return false;

    MONITORINFO monitorInfo = {};
    monitorInfo.cbSize = sizeof(MONITORINFO);
    if (!GetMonitorInfoW(monitor, &monitorInfo)) return false;

    rect = workArea ? monitorInfo.rcWork : monitorInfo.rcMonitor;
    const LONG width = rect.right - rect.left;
    const LONG height = rect.bottom - rect.top;
    if (width <= 0 || height <= 0) return false;

    return true;
}

RECT resolveBorderlessFullscreenRect(HWND hwnd, int x, int y, int width, int height) {
    RECT rect = {};
    if (getMonitorRect(hwnd, false, rect)) return rect;

    rect.left = x;
    rect.top = y;
    rect.right = x + std::max(1, width);
    rect.bottom = y + std::max(1, height);
    return rect;
}

void applyDwmWindowChrome(HWND hwnd, bool darkMode, COLORREF captionColor, COLORREF borderColor, COLORREF textColor) {
    if (!hwnd || !IsWindow(hwnd)) return;

    BOOL enabled = darkMode ? TRUE : FALSE;
    HRESULT darkModeResult = DwmSetWindowAttribute(
        hwnd,
        kDwmwaUseImmersiveDarkMode,
        &enabled,
        sizeof(enabled)
    );
    if (FAILED(darkModeResult)) {
        setDwmWindowAttribute(hwnd, kDwmwaUseImmersiveDarkModeLegacy, &enabled, sizeof(enabled));
    }

    setDwmWindowAttribute(hwnd, kDwmwaCaptionColor, &captionColor, sizeof(captionColor));
    setDwmWindowAttribute(hwnd, kDwmwaBorderColor, &borderColor, sizeof(borderColor));
    setDwmWindowAttribute(hwnd, kDwmwaTextColor, &textColor, sizeof(textColor));

    {
        std::lock_guard<std::mutex> lock(gDwmChromeMutex);
        gDwmChromeColors[hwnd] = DwmChromeColors{darkMode, captionColor, borderColor, textColor};
    }
}

// Re-apply the previously stored dark chrome for a window (used after leaving fullscreen).
void reapplyDwmWindowChrome(HWND hwnd) {
    DwmChromeColors colors;
    {
        std::lock_guard<std::mutex> lock(gDwmChromeMutex);
        auto it = gDwmChromeColors.find(hwnd);
        if (it == gDwmChromeColors.end()) return;
        colors = it->second;
    }
    applyDwmWindowChrome(hwnd, colors.darkMode, colors.caption, colors.border, colors.text);
}

// ---------------------------------------------------------------------------------------------
// Custom title bar for the main (AWT) window: the system caption strip is removed and the app's
// own top bar reaches the top edge. Resize borders, Aero Snap, the shadow and the rounded corners
// stay because the window keeps WS_CAPTION | WS_THICKFRAME; only the caption's client inset goes.
//   WM_NCCALCSIZE  : client area starts at the window's top edge (below the resize frame when
//                    maximized, so nothing is cut off).
//   WM_NCHITTEST   : a thin top band resizes; the app's maximize button reports HTMAXBUTTON so
//                    Windows 11 shows its snap-layout flyout there.
// Dragging is started by the app (beginCustomTitleBarDrag) from empty areas of its top bar.
// Borderless fullscreen removes WS_CAPTION, which switches all of this off until it comes back.
// ---------------------------------------------------------------------------------------------
constexpr UINT kMsgCustomFrameDrag = WM_APP + 0x3A1;
constexpr int kCustomFrameHoverMax = 1;
constexpr int kCustomFramePressedMax = 2;
constexpr int kCustomFrameMaximized = 4;
constexpr int kCustomFrameActive = 8;

struct CustomFrameState {
    WNDPROC oldProc = nullptr;
    RECT maxButton = {0, 0, 0, 0};  // client pixels; empty = none
    bool hover = false;
    bool pressed = false;
    jobject listener = nullptr;     // global ref, onWindowChromeState(int)
    jmethodID listenerMethod = nullptr;
    int lastFlags = -1;
};

std::mutex gCustomFrameMutex;
std::unordered_map<HWND, CustomFrameState> gCustomFrames;
JavaVM *gCustomFrameVm = nullptr;

typedef UINT(WINAPI *GetDpiForWindowFn)(HWND);
typedef int(WINAPI *GetSystemMetricsForDpiFn)(int, UINT);

int customFrameResizeBorder(HWND hwnd) {
    static GetDpiForWindowFn getDpiForWindow = reinterpret_cast<GetDpiForWindowFn>(
        GetProcAddress(GetModuleHandleW(L"user32.dll"), "GetDpiForWindow"));
    static GetSystemMetricsForDpiFn getMetricsForDpi = reinterpret_cast<GetSystemMetricsForDpiFn>(
        GetProcAddress(GetModuleHandleW(L"user32.dll"), "GetSystemMetricsForDpi"));
    if (getDpiForWindow && getMetricsForDpi) {
        const UINT dpi = getDpiForWindow(hwnd);
        if (dpi > 0) return getMetricsForDpi(SM_CYFRAME, dpi) + getMetricsForDpi(SM_CXPADDEDBORDER, dpi);
    }
    return GetSystemMetrics(SM_CYFRAME) + GetSystemMetrics(SM_CXPADDEDBORDER);
}

bool customFrameCaptionStyle(HWND hwnd) {
    return (GetWindowLongPtrW(hwnd, GWL_STYLE) & WS_CAPTION) == WS_CAPTION;
}

bool customFrameActive(HWND hwnd) {
    if (!hwnd || !IsWindow(hwnd)) return false;
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        if (gCustomFrames.find(hwnd) == gCustomFrames.end()) return false;
    }
    return customFrameCaptionStyle(hwnd);
}

// Tells the app (on the window's own thread) when hover/press on the max button, the maximized
// state or the custom frame itself changes, so it can redraw its caption buttons.
void customFrameNotify(HWND hwnd) {
    jobject listener = nullptr;
    jmethodID method = nullptr;
    int flags = 0;
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        auto it = gCustomFrames.find(hwnd);
        if (it == gCustomFrames.end()) return;
        CustomFrameState &state = it->second;
        if (state.hover) flags |= kCustomFrameHoverMax;
        if (state.pressed) flags |= kCustomFramePressedMax;
        if (IsZoomed(hwnd)) flags |= kCustomFrameMaximized;
        if (customFrameCaptionStyle(hwnd)) flags |= kCustomFrameActive;
        if (flags == state.lastFlags) return;
        state.lastFlags = flags;
        listener = state.listener;
        method = state.listenerMethod;
    }
    if (!listener || !method || !gCustomFrameVm) return;
    JNIEnv *env = nullptr;
    jint status = gCustomFrameVm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    if (status == JNI_EDETACHED) {
        if (gCustomFrameVm->AttachCurrentThreadAsDaemon(reinterpret_cast<void **>(&env), nullptr) != JNI_OK) return;
    } else if (status != JNI_OK) {
        return;
    }
    env->CallVoidMethod(listener, method, (jint)flags);
    if (env->ExceptionCheck()) env->ExceptionClear();
}

void customFrameSetHover(HWND hwnd, bool hover, bool clearPressed) {
    bool changed = false;
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        auto it = gCustomFrames.find(hwnd);
        if (it == gCustomFrames.end()) return;
        if (it->second.hover != hover) { it->second.hover = hover; changed = true; }
        if (clearPressed && it->second.pressed) { it->second.pressed = false; changed = true; }
    }
    if (changed) customFrameNotify(hwnd);
}

void customFrameSetPressed(HWND hwnd, bool pressed) {
    bool changed = false;
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        auto it = gCustomFrames.find(hwnd);
        if (it == gCustomFrames.end()) return;
        if (it->second.pressed != pressed) { it->second.pressed = pressed; changed = true; }
    }
    if (changed) customFrameNotify(hwnd);
}

LRESULT CALLBACK customFrameWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam) {
    WNDPROC oldProc = nullptr;
    RECT maxButton = {0, 0, 0, 0};
    bool pressed = false;
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        auto it = gCustomFrames.find(hwnd);
        if (it != gCustomFrames.end()) {
            oldProc = it->second.oldProc;
            maxButton = it->second.maxButton;
            pressed = it->second.pressed;
        }
    }
    if (!oldProc) return DefWindowProcW(hwnd, message, wParam, lParam);
    const bool active = customFrameCaptionStyle(hwnd);

    switch (message) {
    case WM_NCCALCSIZE:
        if (wParam && active) {
            auto *params = reinterpret_cast<NCCALCSIZE_PARAMS *>(lParam);
            const LONG originalTop = params->rgrc[0].top;
            LRESULT result = CallWindowProcW(oldProc, hwnd, message, wParam, lParam);
            // Keep the standard left/right/bottom frame; drop the caption. A maximized window
            // hangs over the monitor edge by the frame size, so start the client below that.
            params->rgrc[0].top = originalTop + (IsZoomed(hwnd) ? customFrameResizeBorder(hwnd) : 0);
            return result;
        }
        break;
    case WM_NCHITTEST:
        if (active) {
            LRESULT result = CallWindowProcW(oldProc, hwnd, message, wParam, lParam);
            POINT point = {(LONG)(short)LOWORD(lParam), (LONG)(short)HIWORD(lParam)};
            ScreenToClient(hwnd, &point);
            RECT client = {};
            GetClientRect(hwnd, &client);
            if (PtInRect(&client, point)) {
                const int border = customFrameResizeBorder(hwnd);
                if (!IsZoomed(hwnd) && point.y < border) {
                    if (point.x < border * 2) return HTTOPLEFT;
                    if (point.x >= client.right - border * 2) return HTTOPRIGHT;
                    return HTTOP;
                }
                if (!IsRectEmpty(&maxButton) && PtInRect(&maxButton, point)) return HTMAXBUTTON;
                return HTCLIENT;
            }
            // The caption no longer exists, so a "caption" answer from the default handler
            // (it still assumes the standard layout) means client.
            if (result == HTCAPTION || result == HTSYSMENU || result == HTMINBUTTON ||
                result == HTMAXBUTTON || result == HTCLOSE || result == HTHELP) {
                return HTCLIENT;
            }
            return result;
        }
        break;
    case WM_NCMOUSEMOVE:
        if (active) {
            const bool overMax = wParam == HTMAXBUTTON;
            customFrameSetHover(hwnd, overMax, !overMax);
            if (overMax) {
                TRACKMOUSEEVENT track = {sizeof(TRACKMOUSEEVENT), TME_LEAVE | TME_NONCLIENT, hwnd, 0};
                TrackMouseEvent(&track);
            }
        }
        break;
    case WM_NCMOUSELEAVE:
        customFrameSetHover(hwnd, false, true);
        break;
    case WM_MOUSEMOVE:
        customFrameSetHover(hwnd, false, true);
        break;
    case WM_NCLBUTTONDOWN:
    case WM_NCLBUTTONDBLCLK:
        if (active && wParam == HTMAXBUTTON) {
            // Ours: the default handler would draw a classic caption button here.
            customFrameSetPressed(hwnd, true);
            return 0;
        }
        break;
    case WM_NCLBUTTONUP:
        if (active && wParam == HTMAXBUTTON) {
            customFrameSetPressed(hwnd, false);
            if (pressed) {
                PostMessageW(hwnd, WM_SYSCOMMAND, IsZoomed(hwnd) ? SC_RESTORE : SC_MAXIMIZE, 0);
            }
            return 0;
        }
        customFrameSetPressed(hwnd, false);
        break;
    case kMsgCustomFrameDrag:
        if (active && !IsZoomed(hwnd)) {
            ReleaseCapture();
            SendMessageW(hwnd, WM_SYSCOMMAND, SC_MOVE | HTCAPTION, 0);
        } else if (active) {
            // Dragging a maximized window restores it under the pointer (standard behaviour).
            ReleaseCapture();
            POINT cursor = {};
            GetCursorPos(&cursor);
            SendMessageW(hwnd, WM_NCLBUTTONDOWN, HTCAPTION, MAKELPARAM(cursor.x, cursor.y));
        }
        return 0;
    case WM_SIZE:
    case WM_STYLECHANGED: {
        LRESULT result = CallWindowProcW(oldProc, hwnd, message, wParam, lParam);
        customFrameNotify(hwnd);
        return result;
    }
    case WM_NCDESTROY: {
        jobject listener = nullptr;
        {
            std::lock_guard<std::mutex> lock(gCustomFrameMutex);
            auto it = gCustomFrames.find(hwnd);
            if (it != gCustomFrames.end()) {
                listener = it->second.listener;
                gCustomFrames.erase(it);
            }
        }
        SetWindowLongPtrW(hwnd, GWLP_WNDPROC, (LONG_PTR)oldProc);
        if (listener && gCustomFrameVm) {
            JNIEnv *env = nullptr;
            if (gCustomFrameVm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_OK && env) {
                env->DeleteGlobalRef(listener);
            }
        }
        return CallWindowProcW(oldProc, hwnd, message, wParam, lParam);
    }
    default:
        break;
    }
    return CallWindowProcW(oldProc, hwnd, message, wParam, lParam);
}

// Makes AWT recompute its insets (it only does so on a real size change) so Compose fills the
// new client area right away.
void customFrameRefreshLayout(HWND hwnd) {
    RECT rect = {};
    GetWindowRect(hwnd, &rect);
    const int width = rect.right - rect.left;
    const int height = rect.bottom - rect.top;
    const UINT flags = SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_NOOWNERZORDER | SWP_FRAMECHANGED;
    SetWindowPos(hwnd, nullptr, 0, 0, width, height - 1, flags);
    SetWindowPos(hwnd, nullptr, 0, 0, width, height, flags);
    RedrawWindow(hwnd, nullptr, nullptr, RDW_FRAME | RDW_INVALIDATE | RDW_ALLCHILDREN);
}

bool installCustomFrame(JNIEnv *env, HWND hwnd, jobject listener) {
    // Installed even while borderless fullscreen has the caption style off: the hooks stay
    // inert until WS_CAPTION comes back.
    if (!hwnd || !IsWindow(hwnd)) return false;
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        if (gCustomFrames.find(hwnd) != gCustomFrames.end()) return true;
    }
    if (!gCustomFrameVm) env->GetJavaVM(&gCustomFrameVm);
    CustomFrameState state;
    if (listener) {
        jclass listenerClass = env->GetObjectClass(listener);
        jmethodID method = listenerClass ? env->GetMethodID(listenerClass, "onWindowChromeState", "(I)V") : nullptr;
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (method) {
            state.listener = env->NewGlobalRef(listener);
            state.listenerMethod = method;
        }
    }
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        gCustomFrames[hwnd] = state;
    }
    SetLastError(0);
    LONG_PTR previous = SetWindowLongPtrW(hwnd, GWLP_WNDPROC, (LONG_PTR)customFrameWindowProc);
    if (!previous || previous == (LONG_PTR)customFrameWindowProc) {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        auto it = gCustomFrames.find(hwnd);
        if (it != gCustomFrames.end()) {
            if (it->second.listener) env->DeleteGlobalRef(it->second.listener);
            gCustomFrames.erase(it);
        }
        if (previous == (LONG_PTR)customFrameWindowProc) SetWindowLongPtrW(hwnd, GWLP_WNDPROC, previous);
        return false;
    }
    {
        std::lock_guard<std::mutex> lock(gCustomFrameMutex);
        gCustomFrames[hwnd].oldProc = (WNDPROC)previous;
    }
    // Keep the DWM shadow and (Windows 11) rounded corners with the caption gone.
    MARGINS margins = {0, 0, 1, 0};
    DwmExtendFrameIntoClientArea(hwnd, &margins);
    customFrameRefreshLayout(hwnd);
    customFrameNotify(hwnd);
    return true;
}

// 0 = minimize, 1 = maximize/restore, 2 = close (posted: never blocks the caller).
void customFrameSystemCommand(HWND hwnd, int command) {
    if (!hwnd || !IsWindow(hwnd)) return;
    switch (command) {
    case 0: PostMessageW(hwnd, WM_SYSCOMMAND, SC_MINIMIZE, 0); break;
    case 1: PostMessageW(hwnd, WM_SYSCOMMAND, IsZoomed(hwnd) ? SC_RESTORE : SC_MAXIMIZE, 0); break;
    case 2: PostMessageW(hwnd, WM_SYSCOMMAND, SC_CLOSE, 0); break;
    default: break;
    }
}

void setBorderlessFullscreen(HWND hwnd, bool fullscreen, int x, int y, int width, int height) {
    if (!hwnd || !IsWindow(hwnd)) return;

    if (fullscreen) {
        {
            std::lock_guard<std::mutex> lock(gBorderlessFullscreenMutex);
            if (gBorderlessFullscreenStates.find(hwnd) == gBorderlessFullscreenStates.end()) {
                BorderlessFullscreenState state;
                state.style = GetWindowLongPtrW(hwnd, GWL_STYLE);
                state.exStyle = GetWindowLongPtrW(hwnd, GWL_EXSTYLE);
                state.placement.length = sizeof(WINDOWPLACEMENT);
                GetWindowPlacement(hwnd, &state.placement);
                gBorderlessFullscreenStates.emplace(hwnd, state);
            }
        }

        RECT fullscreenRect = resolveBorderlessFullscreenRect(hwnd, x, y, width, height);
        if (IsIconic(hwnd) || IsZoomed(hwnd)) {
            ShowWindow(hwnd, SW_RESTORE);
        }

        // Every step below (frame change, then the inset nudge) would otherwise repaint the window
        // while Compose is still laid out at the old framed size, and those intermediate frames are
        // what shows as a flash on the way into fullscreen. Suppress painting for the whole
        // transition and draw exactly once at the end.
        SendMessageW(hwnd, WM_SETREDRAW, FALSE, 0);

        LONG_PTR style = GetWindowLongPtrW(hwnd, GWL_STYLE);
        LONG_PTR exStyle = GetWindowLongPtrW(hwnd, GWL_EXSTYLE);
        style &= ~(LONG_PTR)(WS_CAPTION | WS_THICKFRAME);
        exStyle &= ~(LONG_PTR)(WS_EX_DLGMODALFRAME | WS_EX_WINDOWEDGE | WS_EX_CLIENTEDGE | WS_EX_STATICEDGE);
        SetWindowLongPtrW(hwnd, GWL_STYLE, style);
        SetWindowLongPtrW(hwnd, GWL_EXSTYLE, exStyle);

        SetWindowPos(
            hwnd,
            HWND_TOP,
            fullscreenRect.left,
            fullscreenRect.top,
            fullscreenRect.right - fullscreenRect.left,
            fullscreenRect.bottom - fullscreenRect.top,
            SWP_FRAMECHANGED | SWP_NOOWNERZORDER | SWP_NOACTIVATE | SWP_NOREDRAW
        );

        // Removing the caption/frame changes the client insets but NOT the outer window rect when
        // the window was previously maximized (both are the full monitor). AWT only recomputes a
        // top-level window's insets on an actual size change, so without one it keeps laying Compose
        // out at the old, inset (framed) client size, leaving an unpainted strip on the right and
        // bottom (the "white border"). Nudge the size by 1px to force AWT to recompute insets to
        // zero and re-lay-out its children to fill the borderless client.
        const int fsWidth = fullscreenRect.right - fullscreenRect.left;
        const int fsHeight = fullscreenRect.bottom - fullscreenRect.top;
        SetWindowPos(hwnd, nullptr, 0, 0, fsWidth, fsHeight - 1,
            SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_NOOWNERZORDER | SWP_FRAMECHANGED | SWP_NOREDRAW);
        SetWindowPos(hwnd, nullptr, 0, 0, fsWidth, fsHeight,
            SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_NOOWNERZORDER | SWP_FRAMECHANGED | SWP_NOREDRAW);

        SendMessageW(hwnd, WM_SETREDRAW, TRUE, 0);
        reapplyDwmWindowChrome(hwnd);
        RedrawWindow(hwnd, nullptr, nullptr, RDW_FRAME | RDW_INVALIDATE | RDW_ERASE | RDW_ALLCHILDREN);
        return;
    }

    BorderlessFullscreenState state;
    bool hasState = false;
    {
        std::lock_guard<std::mutex> lock(gBorderlessFullscreenMutex);
        auto iterator = gBorderlessFullscreenStates.find(hwnd);
        if (iterator != gBorderlessFullscreenStates.end()) {
            state = iterator->second;
            gBorderlessFullscreenStates.erase(iterator);
            hasState = true;
        }
    }
    if (!hasState) return;

    SetWindowLongPtrW(hwnd, GWL_STYLE, state.style);
    SetWindowLongPtrW(hwnd, GWL_EXSTYLE, state.exStyle);
    SetWindowPos(
        hwnd,
        nullptr,
        0,
        0,
        0,
        0,
        SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOOWNERZORDER | SWP_NOACTIVATE
    );

    // Re-adding the caption re-exposes a default (white) title bar; restore the dark chrome and
    // force a non-client redraw before the placement change so it never flashes through.
    reapplyDwmWindowChrome(hwnd);
    RedrawWindow(hwnd, nullptr, nullptr, RDW_FRAME | RDW_INVALIDATE | RDW_UPDATENOW);

    state.placement.length = sizeof(WINDOWPLACEMENT);
    const bool restoreMaximized = state.placement.showCmd == SW_SHOWMAXIMIZED;
    if (restoreMaximized) {
        WINDOWPLACEMENT normalPlacement = state.placement;
        normalPlacement.showCmd = SW_SHOWNORMAL;
        SetWindowPlacement(hwnd, &normalPlacement);
        ShowWindow(hwnd, SW_MAXIMIZE);
        return;
    }

    SetWindowPlacement(hwnd, &state.placement);
}

bool containsCaseInsensitive(const std::string &haystack, const std::string &needle) {
    return lowerCopy(haystack).find(lowerCopy(needle)) != std::string::npos;
}

std::string jsonEscape(const std::string &value) {
    std::string result;
    result.reserve(value.size() + 8);
    for (unsigned char ch : value) {
        switch (ch) {
            case '\\': result += "\\\\"; break;
            case '"': result += "\\\""; break;
            case '\b': result += "\\b"; break;
            case '\f': result += "\\f"; break;
            case '\n': result += "\\n"; break;
            case '\r': result += "\\r"; break;
            case '\t': result += "\\t"; break;
            default:
                if (ch < 0x20) {
                    char buffer[8];
                    std::snprintf(buffer, sizeof(buffer), "\\u%04x", ch);
                    result += buffer;
                } else {
                    result.push_back((char)ch);
                }
        }
    }
    return result;
}

std::wstring javaScriptStringLiteral(const std::string &value) {
    std::string escaped;
    escaped.reserve(value.size() + 8);
    escaped.push_back('"');
    escaped += jsonEscape(value);
    escaped.push_back('"');
    return toWide(escaped);
}

std::wstring moduleDirectory() {
    wchar_t buffer[MAX_PATH] = {};
    DWORD length = GetModuleFileNameW(gModule, buffer, MAX_PATH);
    if (length == 0 || length >= MAX_PATH) return std::wstring();
    std::wstring path(buffer, buffer + length);
    size_t separator = path.find_last_of(L"\\/");
    if (separator == std::wstring::npos) return std::wstring();
    return path.substr(0, separator);
}

std::string hresultMessage(const char *operation, HRESULT hr) {
    std::ostringstream builder;
    builder << operation << " failed: 0x" << std::hex << (unsigned long)hr;
    return builder.str();
}

std::wstring webViewUserDataDirectory() {
    PWSTR localAppData = nullptr;
    HRESULT result = SHGetKnownFolderPath(FOLDERID_LocalAppData, KF_FLAG_CREATE, nullptr, &localAppData);
    if (FAILED(result) || !localAppData) {
        if (localAppData) CoTaskMemFree(localAppData);
        throw std::runtime_error(hresultMessage("SHGetKnownFolderPath", result));
    }
    std::wstring directory(localAppData);
    CoTaskMemFree(localAppData);
    directory += L"\\Nuvio\\WebView2";
    int createResult = SHCreateDirectoryExW(nullptr, directory.c_str(), nullptr);
    if (createResult != ERROR_SUCCESS && createResult != ERROR_ALREADY_EXISTS && createResult != ERROR_FILE_EXISTS) {
        throw std::runtime_error("Failed to create WebView2 user data directory");
    }
    return directory;
}

struct MpvApi {
    using mpv_create_fn = mpv_handle *(*)();
    using mpv_initialize_fn = int (*)(mpv_handle *);
    using mpv_terminate_destroy_fn = void (*)(mpv_handle *);
    using mpv_set_option_fn = int (*)(mpv_handle *, const char *, mpv_format, void *);
    using mpv_set_option_string_fn = int (*)(mpv_handle *, const char *, const char *);
    using mpv_set_property_fn = int (*)(mpv_handle *, const char *, mpv_format, void *);
    using mpv_set_property_string_fn = int (*)(mpv_handle *, const char *, const char *);
    using mpv_get_property_fn = int (*)(mpv_handle *, const char *, mpv_format, void *);
    using mpv_command_fn = int (*)(mpv_handle *, const char **);
    using mpv_command_async_fn = int (*)(mpv_handle *, uint64_t, const char **);
    using mpv_error_string_fn = const char *(*)(int);
    using mpv_free_fn = void (*)(void *);
    using mpv_wait_event_fn = mpv_event *(*)(mpv_handle *, double);
    using mpv_wakeup_fn = void (*)(mpv_handle *);
    using mpv_render_context_create_fn = int (*)(mpv_render_context **, mpv_handle *, mpv_render_param *);
    using mpv_render_context_render_fn = int (*)(mpv_render_context *, mpv_render_param *);
    using mpv_render_context_update_fn = uint64_t (*)(mpv_render_context *);
    using mpv_render_context_free_fn = void (*)(mpv_render_context *);

    HMODULE library = nullptr;
    std::once_flag loadOnce;
    std::string loadFailure;

    mpv_create_fn create = nullptr;
    mpv_initialize_fn initialize = nullptr;
    mpv_terminate_destroy_fn terminateDestroy = nullptr;
    mpv_set_option_fn setOption = nullptr;
    mpv_set_option_string_fn setOptionString = nullptr;
    mpv_set_property_fn setProperty = nullptr;
    mpv_set_property_string_fn setPropertyString = nullptr;
    mpv_get_property_fn getProperty = nullptr;
    mpv_command_fn command = nullptr;
    mpv_command_async_fn commandAsync = nullptr;
    mpv_error_string_fn errorString = nullptr;
    mpv_free_fn freeValue = nullptr;
    mpv_wait_event_fn waitEvent = nullptr;
    mpv_wakeup_fn wakeup = nullptr;
    // Optional (timeline preview only); null when the DLL lacks the render API.
    mpv_render_context_create_fn renderContextCreate = nullptr;
    mpv_render_context_render_fn renderContextRender = nullptr;
    mpv_render_context_update_fn renderContextUpdate = nullptr;
    mpv_render_context_free_fn renderContextFree = nullptr;

    void ensureLoaded() {
        std::call_once(loadOnce, [this]() { load(); });
        if (!library) {
            throw std::runtime_error(loadFailure.empty() ? "Unable to load libmpv-2.dll." : loadFailure);
        }
    }

    std::string errorText(int error) {
        if (!errorString) return "unknown";
        const char *text = errorString(error);
        return text ? text : "unknown";
    }

    void load() {
        std::vector<std::wstring> candidates;

        wchar_t envPath[32768] = {};
        DWORD envCapacity = (DWORD)(sizeof(envPath) / sizeof(envPath[0]));
        DWORD envLength = GetEnvironmentVariableW(L"NUVIO_LIBMPV_PATH", envPath, envCapacity);
        if (envLength > 0 && envLength < envCapacity) {
            candidates.emplace_back(envPath, envPath + envLength);
        }

        std::wstring moduleDir = moduleDirectory();
        if (!moduleDir.empty()) {
            candidates.push_back(moduleDir + L"\\libmpv-2.dll");
        }
        candidates.push_back(L"libmpv-2.dll");
        candidates.push_back(L"C:\\Program Files (x86)\\Nuvio\\app\\native\\libmpv-2.dll");
        candidates.push_back(L"C:\\msys64\\ucrt64\\bin\\libmpv-2.dll");

        for (const std::wstring &candidate : candidates) {
            if (candidate.find(L'\\') != std::wstring::npos || candidate.find(L'/') != std::wstring::npos) {
                library = LoadLibraryExW(candidate.c_str(), nullptr, LOAD_WITH_ALTERED_SEARCH_PATH);
            } else {
                library = LoadLibraryW(candidate.c_str());
            }
            if (library) break;
        }

        if (!library) {
            loadFailure = "Unable to load libmpv-2.dll. Bundle it under native/windows or set NUVIO_LIBMPV_PATH.";
            return;
        }

        create = loadSymbol<mpv_create_fn>("mpv_create");
        initialize = loadSymbol<mpv_initialize_fn>("mpv_initialize");
        terminateDestroy = loadSymbol<mpv_terminate_destroy_fn>("mpv_terminate_destroy");
        setOption = loadSymbol<mpv_set_option_fn>("mpv_set_option");
        setOptionString = loadSymbol<mpv_set_option_string_fn>("mpv_set_option_string");
        setProperty = loadSymbol<mpv_set_property_fn>("mpv_set_property");
        setPropertyString = loadSymbol<mpv_set_property_string_fn>("mpv_set_property_string");
        getProperty = loadSymbol<mpv_get_property_fn>("mpv_get_property");
        command = loadSymbol<mpv_command_fn>("mpv_command");
        commandAsync = reinterpret_cast<mpv_command_async_fn>(GetProcAddress(library, "mpv_command_async"));
        errorString = loadSymbol<mpv_error_string_fn>("mpv_error_string");
        freeValue = loadSymbol<mpv_free_fn>("mpv_free");
        waitEvent = loadSymbol<mpv_wait_event_fn>("mpv_wait_event");
        wakeup = loadSymbol<mpv_wakeup_fn>("mpv_wakeup");
        renderContextCreate = reinterpret_cast<mpv_render_context_create_fn>(GetProcAddress(library, "mpv_render_context_create"));
        renderContextRender = reinterpret_cast<mpv_render_context_render_fn>(GetProcAddress(library, "mpv_render_context_render"));
        renderContextUpdate = reinterpret_cast<mpv_render_context_update_fn>(GetProcAddress(library, "mpv_render_context_update"));
        renderContextFree = reinterpret_cast<mpv_render_context_free_fn>(GetProcAddress(library, "mpv_render_context_free"));
    }

    bool hasRenderApi() const {
        return renderContextCreate && renderContextRender && renderContextUpdate && renderContextFree;
    }

    template <typename T>
    T loadSymbol(const char *name) {
        FARPROC symbol = GetProcAddress(library, name);
        if (!symbol) {
            loadFailure = std::string("libmpv-2.dll is missing export ") + name + ".";
            FreeLibrary(library);
            library = nullptr;
            throw std::runtime_error(loadFailure);
        }
        return reinterpret_cast<T>(symbol);
    }
};

MpvApi &mpvApi() {
    static MpvApi api;
    api.ensureLoaded();
    return api;
}

// ---------------------------------------------------------------------------------------------
// Timeline hover preview ("sneak peek").
//
// A second, muted, hidden mpv handle opens the same URL on its own low-priority thread and
// renders single frames with the software render API. It never touches the main player's
// handle, mutex or threads: every failure (missing render API, network error, timeout, any
// exception) just switches previews off for this player, and the controls fall back to the
// plain time pill. Set MORROW_DISABLE_TIMELINE_PREVIEW=1 to turn it off entirely.
// ---------------------------------------------------------------------------------------------

std::string base64Encode(const unsigned char *data, size_t length) {
    static const char table[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    std::string out;
    out.reserve(((length + 2) / 3) * 4);
    size_t index = 0;
    while (index + 2 < length) {
        uint32_t chunk = ((uint32_t)data[index] << 16) | ((uint32_t)data[index + 1] << 8) | data[index + 2];
        out.push_back(table[(chunk >> 18) & 63]);
        out.push_back(table[(chunk >> 12) & 63]);
        out.push_back(table[(chunk >> 6) & 63]);
        out.push_back(table[chunk & 63]);
        index += 3;
    }
    if (index < length) {
        uint32_t chunk = (uint32_t)data[index] << 16;
        if (index + 1 < length) chunk |= (uint32_t)data[index + 1] << 8;
        out.push_back(table[(chunk >> 18) & 63]);
        out.push_back(table[(chunk >> 12) & 63]);
        out.push_back(index + 1 < length ? table[(chunk >> 6) & 63] : '=');
        out.push_back('=');
    }
    return out;
}

// 24-bit bottom-up BMP from a top-down bgr0 buffer.
std::vector<unsigned char> bgr0ToBmp(const unsigned char *pixels, int width, int height, size_t stride) {
    const uint32_t rowSize = (uint32_t)((width * 3 + 3) & ~3);
    const uint32_t imageSize = rowSize * (uint32_t)height;
    const uint32_t fileSize = 54 + imageSize;
    std::vector<unsigned char> bmp(fileSize, 0);
    auto put16 = [&bmp](size_t at, uint16_t v) { bmp[at] = (unsigned char)(v & 0xFF); bmp[at + 1] = (unsigned char)(v >> 8); };
    auto put32 = [&bmp](size_t at, uint32_t v) {
        for (int i = 0; i < 4; i++) bmp[at + i] = (unsigned char)((v >> (8 * i)) & 0xFF);
    };
    bmp[0] = 'B';
    bmp[1] = 'M';
    put32(2, fileSize);
    put32(10, 54);
    put32(14, 40);
    put32(18, (uint32_t)width);
    put32(22, (uint32_t)height);
    put16(26, 1);
    put16(28, 24);
    put32(34, imageSize);
    for (int y = 0; y < height; y++) {
        const unsigned char *src = pixels + stride * (size_t)y;
        unsigned char *dst = bmp.data() + 54 + (size_t)rowSize * (size_t)(height - 1 - y);
        for (int x = 0; x < width; x++) {
            dst[x * 3 + 0] = src[x * 4 + 0];
            dst[x * 3 + 1] = src[x * 4 + 1];
            dst[x * 3 + 2] = src[x * 4 + 2];
        }
    }
    return bmp;
}

// ---- Seek cache on disk ----
// Everything watched stays in a temp file (mpv cache-on-disk) so jumping back anywhere in the
// episode is instant, without holding it in RAM. Put on the fixed drive with the most free space
// (keeps a nearly full C: out of it); mpv deletes the file when playback ends. Empty = no room.
inline std::string playerDiskCacheDir() {
    static std::string chosen = [] {
        std::string best;
        ULONGLONG bestFree = 0;
        DWORD drives = GetLogicalDrives();
        for (int i = 0; i < 26; ++i) {
            if (!(drives & (1u << i))) continue;
            char root[4] = {char('A' + i), ':', '\\', 0};
            if (GetDriveTypeA(root) != DRIVE_FIXED) continue;
            ULARGE_INTEGER freeBytes{};
            if (!GetDiskFreeSpaceExA(root, &freeBytes, nullptr, nullptr)) continue;
            if (freeBytes.QuadPart <= bestFree) continue;
            std::string dir = std::string(root) + "MorrowCache";
            CreateDirectoryA(dir.c_str(), nullptr);
            dir += "\\player";
            CreateDirectoryA(dir.c_str(), nullptr);
            DWORD attrs = GetFileAttributesA(dir.c_str());
            if (attrs == INVALID_FILE_ATTRIBUTES || !(attrs & FILE_ATTRIBUTE_DIRECTORY)) continue;
            best = dir;
            bestFree = freeBytes.QuadPart;
        }
        // Needs room for a whole 4K episode plus headroom for the rest of the system.
        if (bestFree < 12ull * 1024 * 1024 * 1024) return std::string();
        return best;
    }();
    return chosen;
}

// ---- Timeline preview diagnostics: %LOCALAPPDATA%\Morrow\logs\preview.log (kept small) ----
inline std::string previewLogPath() {
    const char *localAppData = std::getenv("LOCALAPPDATA");
    if (!localAppData || !localAppData[0]) return std::string();
    std::string root = std::string(localAppData) + "/Morrow";
    CreateDirectoryA(root.c_str(), nullptr);
    CreateDirectoryA((root + "/logs").c_str(), nullptr);
    return root + "/logs/preview.log";
}

inline void previewLog(const std::string &message, bool fresh = false) {
    static std::mutex logMutex;
    try {
        std::lock_guard<std::mutex> lock(logMutex);
        const std::string path = previewLogPath();
        if (path.empty()) return;
        const char *mode = "ab";
        if (fresh) {
            WIN32_FILE_ATTRIBUTE_DATA info{};
            if (GetFileAttributesExA(path.c_str(), GetFileExInfoStandard, &info) &&
                (info.nFileSizeHigh != 0 || info.nFileSizeLow > 256 * 1024)) {
                mode = "wb";
            }
        }
        FILE *file = std::fopen(path.c_str(), mode);
        if (!file) return;
        SYSTEMTIME now{};
        GetLocalTime(&now);
        std::fprintf(file, "%04d-%02d-%02d %02d:%02d:%02d.%03d %s\r\n",
            now.wYear, now.wMonth, now.wDay, now.wHour, now.wMinute, now.wSecond, now.wMilliseconds,
            message.c_str());
        std::fclose(file);
    } catch (...) {}
}

inline std::string previewUrlDecode(const std::string &text) {
    std::string out;
    out.reserve(text.size());
    for (size_t i = 0; i < text.size(); i++) {
        const char c = text[i];
        if (c == '+') {
            out.push_back(' ');
        } else if (c == '%' && i + 2 < text.size() &&
            std::isxdigit((unsigned char)text[i + 1]) && std::isxdigit((unsigned char)text[i + 2])) {
            out.push_back((char)std::stoi(text.substr(i + 1, 2), nullptr, 16));
            i += 2;
        } else {
            out.push_back(c);
        }
    }
    return out;
}

// Same scheme as LocalStreamProxy.encodeHeaders/decodeHeaders: base64 with -/_ and no padding.
inline std::string previewHeaderDecode(const std::string &encoded) {
    static const std::string table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    std::string out;
    int bits = 0;
    int bitCount = 0;
    for (char c : encoded) {
        if (c == '-') c = '+';
        else if (c == '_') c = '/';
        const size_t index = table.find(c);
        if (index == std::string::npos) continue;
        bits = ((bits << 6) | (int)index) & 0xFFFFFF;
        bitCount += 6;
        if (bitCount >= 8) {
            bitCount -= 8;
            out.push_back((char)((bits >> bitCount) & 0xFF));
        }
    }
    return out;
}

inline std::string previewHeaderEncode(const std::string &raw) {
    static const char table[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    std::string out;
    int bits = 0;
    int bitCount = 0;
    for (unsigned char b : raw) {
        bits = ((bits << 8) | b) & 0xFFFFFF;
        bitCount += 8;
        while (bitCount >= 6) {
            bitCount -= 6;
            out.push_back(table[(bits >> bitCount) & 0x3F]);
        }
    }
    if (bitCount > 0) out.push_back(table[(bits << (6 - bitCount)) & 0x3F]);
    return out;
}

struct PreviewSourceCandidate {
    std::string url;
    std::string label;  // for the log only (no URLs or tokens are written)
};

// The player's own source is often the local stream proxy with "X-Morrow-Video-Quality::max",
// so the preview would decode the highest HLS rendition. Ask the proxy for the 360p one first
// (still through the proxy, which also unwraps/decodes playlists), then fall back to the
// exact URL the player uses.
inline std::vector<PreviewSourceCandidate> previewCandidates(const std::string &sourceUrl) {
    std::vector<PreviewSourceCandidate> candidates;
    const bool proxied =
        (sourceUrl.rfind("http://127.0.0.1:", 0) == 0 || sourceUrl.rfind("http://localhost:", 0) == 0) &&
        sourceUrl.find("/stream?") != std::string::npos;
    if (proxied) {
        const size_t hStart = sourceUrl.find("&h=");
        if (hStart != std::string::npos) {
            const size_t valueStart = hStart + 3;
            size_t valueEnd = sourceUrl.find('&', valueStart);
            if (valueEnd == std::string::npos) valueEnd = sourceUrl.size();
            const std::string raw = previewHeaderDecode(previewUrlDecode(sourceUrl.substr(valueStart, valueEnd - valueStart)));
            std::string rebuilt;
            bool hadQuality = false;
            size_t position = 0;
            while (position <= raw.size()) {
                size_t next = raw.find(";;", position);
                if (next == std::string::npos) next = raw.size();
                std::string entry = raw.substr(position, next - position);
                const size_t split = entry.find("::");
                if (split != std::string::npos) {
                    std::string key = entry.substr(0, split);
                    std::string lower = key;
                    std::transform(lower.begin(), lower.end(), lower.begin(), [](unsigned char c) { return (char)std::tolower(c); });
                    if (lower == "x-morrow-video-quality") {
                        entry = key + "::low";
                        hadQuality = true;
                    }
                }
                if (!entry.empty()) {
                    if (!rebuilt.empty()) rebuilt += ";;";
                    rebuilt += entry;
                }
                position = next + 2;
            }
            if (hadQuality) {
                std::string lowUrl = sourceUrl.substr(0, valueStart) + previewHeaderEncode(rebuilt) + sourceUrl.substr(valueEnd);
                if (lowUrl != sourceUrl) candidates.push_back({lowUrl, "proxy, 360p rendition"});
            }
        }
        candidates.push_back({sourceUrl, "proxy, player's own URL"});
    } else {
        std::string host = sourceUrl;
        const size_t scheme = host.find("://");
        if (scheme != std::string::npos) host = host.substr(scheme + 3);
        host = host.substr(0, host.find_first_of("/?#"));
        candidates.push_back({sourceUrl, "direct, host " + host});
    }
    return candidates;
}

struct PreviewFrameShared {
    std::string sourceUrl;
    std::vector<PreviewSourceCandidate> candidates;
    std::string headerFields;  // already escaped for http-header-fields
    std::function<void(double, const std::string &)> deliver;

    std::mutex mutex;
    std::condition_variable cv;
    bool stop = false;
    bool hasRequest = false;
    double requestSeconds = 0.0;
    mpv_handle *handle = nullptr;  // published only so stop() can wake it
    std::atomic_bool failed = false;
    // After a failed load, hover requests are ignored until this time (steady clock, ms).
    std::atomic<int64_t> retryAtMs = 0;
};

inline int64_t previewNowMs() {
    return std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now().time_since_epoch()).count();
}

class PreviewFrameWorker {
public:
    PreviewFrameWorker(std::string sourceUrl, std::string headerFields, std::function<void(double, const std::string &)> deliver)
        : shared(std::make_shared<PreviewFrameShared>()) {
        shared->sourceUrl = std::move(sourceUrl);
        shared->headerFields = std::move(headerFields);
        shared->deliver = std::move(deliver);
        const char *disabled = std::getenv("MORROW_DISABLE_TIMELINE_PREVIEW");
        if (disabled && disabled[0] && disabled[0] != '0') {
            shared->failed.store(true);
            previewLog("preview disabled by MORROW_DISABLE_TIMELINE_PREVIEW", true);
        } else if (shared->sourceUrl.empty()) {
            shared->failed.store(true);
            previewLog("preview off: empty source URL", true);
        } else {
            shared->candidates = previewCandidates(shared->sourceUrl);
            std::string message = "preview worker created; sources:";
            for (const auto &candidate : shared->candidates) message += " [" + candidate.label + "]";
            previewLog(message, true);
        }
    }

    ~PreviewFrameWorker() { stop(); }

    void request(double seconds) {
        if (shared->failed.load() || !std::isfinite(seconds) || seconds < 0.0) return;
        if (previewNowMs() < shared->retryAtMs.load()) return;  // cooling down after a failed load
        {
            std::lock_guard<std::mutex> lock(shared->mutex);
            if (shared->stop) return;
            shared->requestSeconds = seconds;
            shared->hasRequest = true;
        }
        if (!thread.joinable()) {
            try {
                auto state = shared;
                thread = std::thread([state]() { threadMain(state); });
            } catch (...) {
                shared->failed.store(true);
                return;
            }
        }
        shared->cv.notify_one();
    }

    // Bounded: never blocks the caller for more than ~1.5 s; a stuck worker is detached and
    // cleans up after itself (it owns everything it touches through the shared state).
    void stop() {
        {
            std::lock_guard<std::mutex> lock(shared->mutex);
            shared->stop = true;
            try {
                if (shared->handle) mpvApi().wakeup(shared->handle);
            } catch (...) {}
        }
        shared->cv.notify_all();
        if (!thread.joinable()) return;
        auto finished = std::make_shared<std::atomic_bool>(false);
        std::thread worker = std::move(thread);
        std::thread waiter([finished, w = std::move(worker)]() mutable {
            w.join();
            finished->store(true);
        });
        const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(1500);
        while (!finished->load() && std::chrono::steady_clock::now() < deadline) {
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
        }
        if (finished->load()) waiter.join(); else waiter.detach();
    }

private:
    enum class Capture { Ok, Superseded, Failed, Stopped };

    std::shared_ptr<PreviewFrameShared> shared;
    std::thread thread;

    static bool stopRequested(PreviewFrameShared &state) {
        std::lock_guard<std::mutex> lock(state.mutex);
        return state.stop;
    }

    static bool newerRequest(PreviewFrameShared &state) {
        std::lock_guard<std::mutex> lock(state.mutex);
        return state.hasRequest;
    }

    // Retry the same position at once (next source) unless the pointer already asked for another.
    static void requeue(PreviewFrameShared &state, double seconds) {
        std::lock_guard<std::mutex> lock(state.mutex);
        if (!state.hasRequest) {
            state.requestSeconds = seconds;
            state.hasRequest = true;
        }
    }

    static void threadMain(std::shared_ptr<PreviewFrameShared> state) {
        SetThreadPriority(GetCurrentThread(), THREAD_PRIORITY_BELOW_NORMAL);
        mpv_handle *handle = nullptr;
        mpv_render_context *context = nullptr;
        unsigned char *buffer = nullptr;
        try {
            MpvApi &api = mpvApi();
            if (!api.hasRenderApi()) {
                state->failed.store(true);
                previewLog("preview off: this libmpv has no render API");
            } else {
                bool loaded = false;
                int failures = 0;
                size_t candidate = 0;
                int failedRounds = 0;
                int reloads = 0;
                while (true) {
                    double seconds = 0.0;
                    {
                        std::unique_lock<std::mutex> lock(state->mutex);
                        state->cv.wait(lock, [&]() { return state->stop || state->hasRequest; });
                        if (state->stop) break;
                        seconds = state->requestSeconds;
                        state->hasRequest = false;
                    }
                    if (!handle) {
                        handle = createHandle(api, *state);
                        if (!handle) { state->failed.store(true); previewLog("preview off: mpv_create/initialize failed"); break; }
                        {
                            std::lock_guard<std::mutex> lock(state->mutex);
                            state->handle = handle;
                            if (state->stop) break;
                        }
                        char apiType[] = "sw";
                        int blockForTarget = 0;
                        mpv_render_param params[] = {
                            {kMpvRenderParamApiType, apiType},
                            {kMpvRenderParamBlockForTargetTime, &blockForTarget},
                            {0, nullptr},
                        };
                        if (api.renderContextCreate(&context, handle, params) < 0 || !context) {
                            context = nullptr;
                            state->failed.store(true);
                            previewLog("preview off: mpv_render_context_create (sw) failed");
                            break;
                        }
                        buffer = static_cast<unsigned char *>(_aligned_malloc(kBufferBytes, 64));
                        if (!buffer) { state->failed.store(true); break; }
                    }
                    if (state->candidates.empty()) { state->failed.store(true); break; }
                    if (candidate >= state->candidates.size()) candidate = 0;
                    const PreviewSourceCandidate &source = state->candidates[candidate];
                    std::string reason;
                    const auto attemptStarted = std::chrono::steady_clock::now();
                    Capture result = capture(api, *state, handle, context, buffer, seconds, loaded, source.url, reason);
                    if (result == Capture::Stopped) break;
                    if (result == Capture::Ok) {
                        if (!loaded) {
                            const auto took = std::chrono::duration_cast<std::chrono::milliseconds>(
                                std::chrono::steady_clock::now() - attemptStarted).count();
                            previewLog("first frame from [" + source.label + "] in " + std::to_string((long long)took) + " ms");
                        }
                        loaded = true;
                        failures = 0;
                        failedRounds = 0;
                    }
                    if (result == Capture::Failed) {
                        if (!loaded) {
                            // Load failed: try the next source straight away; once every source
                            // failed, wait 20 s (hovering again then retries). Three rounds: off.
                            previewLog("load failed [" + source.label + "]: " + reason);
                            candidate++;
                            if (candidate < state->candidates.size()) {
                                requeue(*state, seconds);
                                continue;
                            }
                            candidate = 0;
                            if (++failedRounds >= 3) {
                                previewLog("giving up on previews for this video (3 failed rounds)");
                                state->failed.store(true);
                                break;
                            }
                            state->retryAtMs.store(previewNowMs() + 20000);
                            previewLog("will retry in 20 s");
                        } else if (++failures >= 3) {
                            // Three seeks in a row without a frame: reload the source after a pause.
                            previewLog("3 seeks without a frame (" + reason + "); reloading");
                            loaded = false;
                            failures = 0;
                            if (++reloads >= 3) {
                                previewLog("giving up on previews for this video (3 reloads)");
                                state->failed.store(true);
                                break;
                            }
                            state->retryAtMs.store(previewNowMs() + 10000);
                        }
                    }
                }
            }
        } catch (...) {
            state->failed.store(true);
            previewLog("preview worker stopped by an exception");
        }
        try {
            {
                std::lock_guard<std::mutex> lock(state->mutex);
                state->handle = nullptr;
            }
            MpvApi &api = mpvApi();
            if (context) api.renderContextFree(context);
            if (handle) api.terminateDestroy(handle);
        } catch (...) {}
        if (buffer) _aligned_free(buffer);
    }

    static constexpr int kWidth = 240;
    static constexpr int kMaxHeight = 240;
    static constexpr size_t kStride = (size_t)kWidth * 4;  // 960, a multiple of 64
    static constexpr size_t kBufferBytes = kStride * (size_t)kMaxHeight;

    static mpv_handle *createHandle(MpvApi &api, PreviewFrameShared &state) {
        mpv_handle *handle = api.create();
        if (!handle) return nullptr;
        auto opt = [&](const char *name, const char *value) { api.setOptionString(handle, name, value); };
        opt("config", "no");
        opt("terminal", "no");
        // mpv's own warnings for the preview handle (why a load failed), next to preview.log.
        const std::string logPath = previewLogPath();
        if (!logPath.empty()) {
            const std::string mpvLog = logPath.substr(0, logPath.size() - 4) + "-mpv.log";
            opt("log-file", mpvLog.c_str());
            opt("msg-level", "all=warn");
        } else {
            opt("msg-level", "all=no");
        }
        opt("vo", "libmpv");
        opt("ao", "null");
        opt("aid", "no");
        opt("sid", "no");
        opt("audio", "no");
        opt("pause", "yes");
        opt("keep-open", "yes");
        opt("idle", "yes");
        opt("hwdec", "no");
        opt("vd-lavc-threads", "2");
        opt("vd-lavc-skiploopfilter", "all");
        opt("vd-lavc-fast", "yes");
        opt("sws-fast", "yes");
        opt("cache", "no");
        opt("demuxer-readahead-secs", "0");
        opt("demuxer-max-bytes", "8MiB");
        opt("demuxer-max-back-bytes", "0");
        opt("hls-bitrate", "min");
        opt("ytdl", "no");
        opt("load-scripts", "no");
        opt("osc", "no");
        opt("input-default-bindings", "no");
        opt("network-timeout", "10");
        opt("demuxer-lavf-o", "allowed_extensions=ALL,extension_picky=0");
        if (!state.headerFields.empty()) opt("http-header-fields", state.headerFields.c_str());
        if (api.initialize(handle) < 0) {
            api.terminateDestroy(handle);
            return nullptr;
        }
        return handle;
    }

    static Capture capture(
        MpvApi &api,
        PreviewFrameShared &state,
        mpv_handle *handle,
        mpv_render_context *context,
        unsigned char *buffer,
        double seconds,
        bool loaded,
        const std::string &url,
        std::string &reason
    ) {
        char timeText[64];
        std::snprintf(timeText, sizeof(timeText), "%.3f", seconds);
        api.renderContextUpdate(context);  // clear any stale frame flag
        if (!loaded) {
            api.setPropertyString(handle, "start", timeText);
            const char *command[] = {"loadfile", url.c_str(), nullptr};
            const int error = api.command(handle, command);
            if (error < 0) { reason = "loadfile: " + api.errorText(error); return Capture::Failed; }
        } else {
            const char *command[] = {"seek", timeText, "absolute+keyframes", nullptr};
            const int error = api.command(handle, command);
            if (error < 0) { reason = "seek: " + api.errorText(error); return Capture::Failed; }
        }

        const auto started = std::chrono::steady_clock::now();
        // First load: up to 20 s (slow hosts, proxy playlist rewrite); later seeks: 4 s.
        const int timeoutMs = loaded ? 4000 : 20000;
        const auto deadline = started + std::chrono::milliseconds(timeoutMs);
        bool restarted = false;
        bool frameReady = false;
        auto restartedAt = started;
        while (std::chrono::steady_clock::now() < deadline) {
            if (stopRequested(state)) return Capture::Stopped;
            mpv_event *event = api.waitEvent(handle, 0.02);
            while (event && event->event_id != MPV_EVENT_NONE) {
                const int id = (int)event->event_id;
                if (id == MPV_EVENT_SHUTDOWN) return Capture::Stopped;
                if (id == kMpvEventEndFile) {
                    // mpv_event_end_file starts with { int reason; int error; }.
                    int endReason = -1;
                    int endError = 0;
                    if (event->data) {
                        const int *fields = static_cast<const int *>(event->data);
                        endReason = fields[0];
                        endError = fields[1];
                    }
                    // 2 = STOP / 5 = REDIRECT: the previous file being replaced by this
                    // loadfile (or a playlist redirect), not a failure of this request.
                    if (endReason == 2 || endReason == 5) {
                        event = api.waitEvent(handle, 0);
                        continue;
                    }
                    reason = "end-file reason " + std::to_string(endReason) +
                        (endError < 0 ? " (" + api.errorText(endError) + ")" : std::string());
                    return Capture::Failed;
                }
                if (id == kMpvEventPlaybackRestart) {
                    restarted = true;
                    restartedAt = std::chrono::steady_clock::now();
                }
                event = api.waitEvent(handle, 0);
            }
            if (api.renderContextUpdate(context) & kMpvRenderUpdateFrame) frameReady = true;
            if (restarted && (frameReady || std::chrono::steady_clock::now() - restartedAt > std::chrono::milliseconds(400))) {
                break;
            }
            // A seek still in flight is simply replaced by the newer one (only once loaded).
            if (loaded && newerRequest(state)) return Capture::Superseded;
        }
        if (!restarted) {
            reason = "no frame within " + std::to_string(timeoutMs) + " ms";
            return Capture::Failed;
        }

        int64_t displayWidth = 0;
        int64_t displayHeight = 0;
        api.getProperty(handle, "dwidth", MPV_FORMAT_INT64, &displayWidth);
        api.getProperty(handle, "dheight", MPV_FORMAT_INT64, &displayHeight);
        int height = 135;
        if (displayWidth > 0 && displayHeight > 0) {
            height = (int)std::lround((double)kWidth * (double)displayHeight / (double)displayWidth);
        }
        height = (std::max)(60, (std::min)(kMaxHeight, height));
        height &= ~1;

        int size[2] = {kWidth, height};
        char format[] = "bgr0";
        size_t stride = kStride;
        mpv_render_param params[] = {
            {kMpvRenderParamSwSize, size},
            {kMpvRenderParamSwFormat, format},
            {kMpvRenderParamSwStride, &stride},
            {kMpvRenderParamSwPointer, buffer},
            {0, nullptr},
        };
        if (api.renderContextRender(context, params) < 0) { reason = "render failed"; return Capture::Failed; }

        std::vector<unsigned char> bmp = bgr0ToBmp(buffer, kWidth, height, kStride);
        std::string dataUrl = "data:image/bmp;base64," + base64Encode(bmp.data(), bmp.size());
        if (stopRequested(state)) return Capture::Stopped;
        if (state.deliver) state.deliver(seconds, dataUrl);
        return Capture::Ok;
    }
};

class WindowsMpvWebPlayer;
LRESULT CALLBACK messageWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam);
LRESULT CALLBACK containerWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam);

void registerWindowClasses() {
    static std::once_flag once;
    std::call_once(once, []() {
        WNDCLASSEXW messageClass = {};
        messageClass.cbSize = sizeof(messageClass);
        messageClass.lpfnWndProc = messageWindowProc;
        messageClass.hInstance = gModule;
        messageClass.lpszClassName = kMessageWindowClass;
        RegisterClassExW(&messageClass);

        WNDCLASSEXW containerClass = {};
        containerClass.cbSize = sizeof(containerClass);
        containerClass.style = CS_DBLCLKS;
        containerClass.lpfnWndProc = containerWindowProc;
        containerClass.hInstance = gModule;
        containerClass.hbrBackground = (HBRUSH)GetStockObject(BLACK_BRUSH);
        containerClass.lpszClassName = kContainerWindowClass;
        RegisterClassExW(&containerClass);
    });
}

std::mutex gWebView2WarmupMutex;
std::condition_variable gWebView2WarmupCv;
std::thread gWebView2WarmupThread;
DWORD gWebView2WarmupThreadId = 0;
bool gWebView2WarmupStarted = false;
bool gWebView2WarmupReady = false;
bool gWebView2WarmupSucceeded = false;

void notifyWebView2WarmupReady(bool succeeded) {
    {
        std::lock_guard<std::mutex> lock(gWebView2WarmupMutex);
        if (!gWebView2WarmupReady) {
            gWebView2WarmupReady = true;
            gWebView2WarmupSucceeded = succeeded;
        }
    }
    gWebView2WarmupCv.notify_all();
}

void runWebView2WarmupThread(std::string controlsUrl) {
    {
        std::lock_guard<std::mutex> lock(gWebView2WarmupMutex);
        gWebView2WarmupThreadId = GetCurrentThreadId();
    }
    gWebView2WarmupCv.notify_all();

    MSG queueProbe = {};
    PeekMessageW(&queueProbe, nullptr, WM_USER, WM_USER, PM_NOREMOVE);

    bool didOleInitialize = false;
    ComPtr<ICoreWebView2Environment> environment;
    ComPtr<ICoreWebView2Controller> controller;
    ComPtr<ICoreWebView2> webView;
    EventRegistrationToken messageToken = {};
    EventRegistrationToken navigationToken = {};

    HRESULT oleResult = OleInitialize(nullptr);
    didOleInitialize = SUCCEEDED(oleResult);
    if (FAILED(oleResult)) {
        notifyWebView2WarmupReady(false);
        return;
    }

    std::wstring userDataDir = webViewUserDataDirectory();
    HRESULT envCallResult = CreateCoreWebView2EnvironmentWithOptions(
        nullptr,
        userDataDir.c_str(),
        nullptr,
        Callback<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler>(
            [&](HRESULT envResult, ICoreWebView2Environment *createdEnvironment) -> HRESULT {
                if (FAILED(envResult) || !createdEnvironment) {
                    notifyWebView2WarmupReady(false);
                    PostQuitMessage(0);
                    return S_OK;
                }

                environment = createdEnvironment;
                HRESULT controllerCallResult = createdEnvironment->CreateCoreWebView2Controller(
                    HWND_MESSAGE,
                    Callback<ICoreWebView2CreateCoreWebView2ControllerCompletedHandler>(
                        [&](HRESULT controllerResult, ICoreWebView2Controller *createdController) -> HRESULT {
                            if (FAILED(controllerResult) || !createdController) {
                                notifyWebView2WarmupReady(false);
                                PostQuitMessage(0);
                                return S_OK;
                            }

                            controller = createdController;
                            controller->put_IsVisible(FALSE);
                            createdController->get_CoreWebView2(&webView);
                            if (!webView) {
                                notifyWebView2WarmupReady(false);
                                PostQuitMessage(0);
                                return S_OK;
                            }

                            webView->add_WebMessageReceived(
                                Callback<ICoreWebView2WebMessageReceivedEventHandler>(
                                    [&](ICoreWebView2 *, ICoreWebView2WebMessageReceivedEventArgs *args) -> HRESULT {
                                        if (!args) return S_OK;
                                        PWSTR messageJson = nullptr;
                                        if (SUCCEEDED(args->get_WebMessageAsJson(&messageJson)) && messageJson) {
                                            std::wstring message(messageJson);
                                            CoTaskMemFree(messageJson);
                                            if (message.find(L"controlsReady") != std::wstring::npos) {
                                                notifyWebView2WarmupReady(true);
                                            }
                                        }
                                        return S_OK;
                                    }
                                ).Get(),
                                &messageToken
                            );

                            webView->add_NavigationCompleted(
                                Callback<ICoreWebView2NavigationCompletedEventHandler>(
                                    [&](ICoreWebView2 *, ICoreWebView2NavigationCompletedEventArgs *args) -> HRESULT {
                                        BOOL navigationSucceeded = FALSE;
                                        if (args) {
                                            args->get_IsSuccess(&navigationSucceeded);
                                        }
                                        notifyWebView2WarmupReady(navigationSucceeded == TRUE);
                                        return S_OK;
                                    }
                                ).Get(),
                                &navigationToken
                            );

                            std::wstring url = toWide(controlsUrl);
                            HRESULT navigateResult = webView->Navigate(url.c_str());
                            if (FAILED(navigateResult)) {
                                notifyWebView2WarmupReady(false);
                                PostQuitMessage(0);
                            }
                            return S_OK;
                        }
                    ).Get()
                );
                if (FAILED(controllerCallResult)) {
                    notifyWebView2WarmupReady(false);
                    PostQuitMessage(0);
                }
                return S_OK;
            }
        ).Get()
    );
    if (FAILED(envCallResult)) {
        notifyWebView2WarmupReady(false);
    } else {
        MSG msg = {};
        while (GetMessageW(&msg, nullptr, 0, 0) > 0) {
            TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
    }

    if (webView && messageToken.value != 0) {
        webView->remove_WebMessageReceived(messageToken);
    }
    if (webView && navigationToken.value != 0) {
        webView->remove_NavigationCompleted(navigationToken);
    }
    if (controller) {
        controller->Close();
        controller.Reset();
    }
    webView.Reset();
    environment.Reset();
    if (didOleInitialize) {
        OleUninitialize();
    }
}

bool startWebView2Warmup(const std::string &controlsUrl) {
    {
        std::lock_guard<std::mutex> lock(gWebView2WarmupMutex);
        if (!gWebView2WarmupStarted) {
            gWebView2WarmupStarted = true;
            gWebView2WarmupReady = false;
            gWebView2WarmupSucceeded = false;
            gWebView2WarmupThread = std::thread(runWebView2WarmupThread, controlsUrl);
        }
    }

    std::unique_lock<std::mutex> waitLock(gWebView2WarmupMutex);
    bool completed = gWebView2WarmupCv.wait_for(
        waitLock,
        std::chrono::seconds(5),
        []() { return gWebView2WarmupReady; }
    );
    if (!completed) return false;
    return gWebView2WarmupSucceeded;
}

void stopWebView2Warmup() {
    std::thread threadToJoin;
    DWORD threadId = 0;
    {
        std::unique_lock<std::mutex> lock(gWebView2WarmupMutex);
        if (!gWebView2WarmupStarted) return;
        gWebView2WarmupCv.wait_for(
            lock,
            std::chrono::seconds(1),
            []() { return gWebView2WarmupThreadId != 0; }
        );
        threadId = gWebView2WarmupThreadId;
    }

    if (threadId != 0) {
        PostThreadMessageW(threadId, WM_QUIT, 0, 0);
    }

    {
        std::lock_guard<std::mutex> lock(gWebView2WarmupMutex);
        if (gWebView2WarmupThread.joinable()) {
            threadToJoin = std::move(gWebView2WarmupThread);
        }
    }
    if (threadToJoin.joinable()) {
        threadToJoin.join();
    }

    {
        std::lock_guard<std::mutex> lock(gWebView2WarmupMutex);
        gWebView2WarmupStarted = false;
        gWebView2WarmupReady = false;
        gWebView2WarmupSucceeded = false;
        gWebView2WarmupThreadId = 0;
    }
}

class WindowsMpvWebPlayer : public std::enable_shared_from_this<WindowsMpvWebPlayer> {
    struct InitializationState {
        std::mutex mutex;
        std::condition_variable cv;
        bool complete = false;
        std::string failure;
    };

public:
    void initialize(
        HWND host,
        const std::string &sourceUrl,
        const std::vector<std::string> &headerLines,
        bool playWhenReady,
        long long initialPositionMs,
        const std::string &controlsUrl,
        JavaVM *vm,
        int decoderPriority,
        bool nvidiaRtxSuperResolutionEnabled,
        jobject sink,
        jmethodID method
    ) {
        if (!host || !IsWindow(host)) {
            throw std::runtime_error("Unable to resolve the AWT host HWND for native playback.");
        }

        javaVm = vm;
        eventSink = sink;
        eventMethod = method;
        hostHwnd = host;

        auto initState = std::make_shared<InitializationState>();
        auto self = shared_from_this();
        uiThread = std::thread(
            [self, sourceUrl, headerLines, playWhenReady, initialPositionMs, controlsUrl, decoderPriority, nvidiaRtxSuperResolutionEnabled, initState]() {
                self->runNativeUiThread(sourceUrl, headerLines, playWhenReady, initialPositionMs, controlsUrl, decoderPriority, nvidiaRtxSuperResolutionEnabled, initState);
            }
        );

        std::unique_lock<std::mutex> lock(initState->mutex);
        initState->cv.wait(lock, [&]() { return initState->complete; });
        if (!initState->failure.empty()) {
            lock.unlock();
            if (uiThread.joinable()) {
                uiThread.join();
            }
            throw std::runtime_error(initState->failure);
        }
    }

    // Waits a bounded time for a thread to finish, then gives up and detaches it. Shutdown must
    // always complete: a thread that never returns must not strand the player's windows alive.
    static void joinOrDetach(std::thread &thread) {
        if (!thread.joinable()) return;
        auto finished = std::make_shared<std::atomic_bool>(false);
        std::thread waiter([&thread, finished]() {
            thread.join();
            finished->store(true);
        });
        const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(kShutdownJoinTimeoutMs);
        while (!finished->load() && std::chrono::steady_clock::now() < deadline) {
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
        }
        if (finished->load()) {
            waiter.join();
        } else {
            waiter.detach();
        }
    }

    void shutdown() {
        if (shuttingDown.exchange(true)) {
            return;
        }

        // Hide the player's window immediately, asynchronously, before anything below can block.
        // If the UI thread has stopped pumping, the steps after this can stall and the window is
        // then never destroyed, leaving a zombie child sitting over the AWT host that swallows
        // every mouse and key event while video keeps playing. SWP_ASYNCWINDOWPOS posts rather
        // than sends, so it cannot block on the stalled thread.
        if (containerHwnd && IsWindow(containerHwnd)) {
            SetWindowPos(
                containerHwnd, nullptr, 0, 0, 0, 0,
                SWP_HIDEWINDOW | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_ASYNCWINDOWPOS
            );
        }

        sendUiTask([self = shared_from_this()]() {
            self->cleanupUiResources();
            PostQuitMessage(0);
        });

        stopping.store(true);
        stopPreviewWorker();
        {
            std::lock_guard<std::mutex> lock(mpvMutex);
            if (mpv && mpvApi().wakeup) {
                mpvApi().wakeup(mpv);
            }
        }
        // Bounded: if a thread will not finish we detach rather than block dispose forever.
        joinOrDetach(eventThread);
        {
            std::lock_guard<std::mutex> lock(mpvMutex);
            if (mpv) {
                mpvApi().terminateDestroy(mpv);
                mpv = nullptr;
            }
        }
        if (GetCurrentThreadId() != uiThreadId) {
            joinOrDetach(uiThread);
        }

        if (eventSink) {
            bool didAttach = false;
            JNIEnv *env = jniEnvDidAttach(&didAttach);
            if (env) {
                env->DeleteGlobalRef(eventSink);
            }
            if (didAttach) {
                javaVm->DetachCurrentThread();
            }
            eventSink = nullptr;
        }
        eventMethod = nullptr;
        javaVm = nullptr;
    }

    void processUiTasks() {
        std::deque<std::function<void()>> tasks;
        {
            std::lock_guard<std::mutex> lock(uiTaskMutex);
            tasks.swap(uiTasks);
        }
        for (auto &task : tasks) {
            task();
        }
    }

    void onTimer() {
        if (shuttingDown.load()) return;
        layoutNativeSubviews();
        syncControls();
    }

    void updateControlsJson(const std::string &controlsJson) {
        if (controlsJson.empty()) return;
        {
            std::lock_guard<std::mutex> lock(controlsMutex);
            pendingControlsJson = controlsJson;
        }
        postUiTask([self = shared_from_this()]() {
            self->flushPendingControlsJsonIfReady();
        });
    }

    void requestFocus() {
        postUiTask([self = shared_from_this()]() {
            self->focusNativeControls();
        });
    }

    // For the player's own window buttons: 8 = custom title bar active (no system caption,
    // not fullscreen), 4 = maximized. 0 when the window still has its system caption.
    int windowChromeFlags() {
        HWND rootWindow = containerHwnd ? GetAncestor(containerHwnd, GA_ROOT) : nullptr;
        if (!customFrameActive(rootWindow)) return 0;
        return kCustomFrameActive | (IsZoomed(rootWindow) ? kCustomFrameMaximized : 0);
    }

    void beginWindowDrag() {
        if (!containerHwnd) return;
        HWND rootWindow = GetAncestor(containerHwnd, GA_ROOT);
        if (!rootWindow || !IsWindow(rootWindow)) return;
        ReleaseCapture();
        POINT pt;
        GetCursorPos(&pt);
        PostMessageW(rootWindow, WM_NCLBUTTONDOWN, HTCAPTION, MAKELPARAM(pt.x, pt.y));
    }

    void reparentSurface(HWND newHost) {
        if (!newHost || !IsWindow(newHost)) return;
        sendUiTask([self = shared_from_this(), newHost]() {
            if (self->shuttingDown.load() || !IsWindow(newHost) || !self->containerHwnd) return;
            self->hostHwnd = newHost;
            SetParent(self->containerHwnd, newHost);
            LONG_PTR style = GetWindowLongPtrW(self->containerHwnd, GWL_STYLE);
            style |= WS_CHILD;
            style &= ~WS_POPUP;
            SetWindowLongPtrW(self->containerHwnd, GWL_STYLE, style);
            self->lastLayoutWidth = -1;
            self->layoutNativeSubviews();
            ShowWindow(self->containerHwnd, SW_SHOW);
            self->focusNativeControls();
        });
    }

    void setPaused(bool paused) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        int flag = paused ? 1 : 0;
        mpvApi().setProperty(mpv, "pause", MPV_FORMAT_FLAG, &flag);
    }

    bool isPaused() {
        return flagProperty("pause", true);
    }

    void seekToMilliseconds(long long positionMs) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        std::string seconds = std::to_string((double)positionMs / 1000.0);
        const char *command[] = {"seek", seconds.c_str(), "absolute+exact", nullptr};
        // Async: the caller (UI thread) must not wait for mpv to finish the seek.
        if (mpvApi().commandAsync) mpvApi().commandAsync(mpv, 0, command);
        else mpvApi().command(mpv, command);
    }

    void seekByMilliseconds(long long offsetMs) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        std::string seconds = std::to_string((double)offsetMs / 1000.0);
        // Forward: exact (keyframe-only seeks snapped +10 s back to the same spot).
        // Backward: nearest keyframe before the target; exact back-seeks on long-GOP 4K
        // files had to decode many seconds before showing anything and looked stuck.
        const char *command[] = {"seek", seconds.c_str(), offsetMs < 0 ? "relative+keyframes" : "relative+exact", nullptr};
        // Async: the caller (UI thread) must not wait for mpv to finish the seek.
        if (mpvApi().commandAsync) mpvApi().commandAsync(mpv, 0, command);
        else mpvApi().command(mpv, command);
    }

    void setSpeed(double speed) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        double clamped = std::max(0.25, std::min(4.0, speed));
        mpvApi().setProperty(mpv, "speed", MPV_FORMAT_DOUBLE, &clamped);
    }

    double speed() {
        return doubleProperty("speed", 1.0);
    }

    void adjustVolume(double delta) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        double current = 100.0;
        mpvApi().getProperty(mpv, "volume", MPV_FORMAT_DOUBLE, &current);
        double next = std::max(0.0, std::min(kMaxVolumePercent, current + delta));
        mpvApi().setProperty(mpv, "volume", MPV_FORMAT_DOUBLE, &next);
    }

    void setVolume(double level) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        double next = std::max(0.0, std::min(kMaxVolumePercent, level * 100.0));
        mpvApi().setProperty(mpv, "volume", MPV_FORMAT_DOUBLE, &next);
    }

    double volume() {
        return std::max(0.0, std::min(kMaxVolumePercent, doubleProperty("volume", 100.0))) / 100.0;
    }

    void setResizeMode(int mode) {
        switch (mode) {
            case 1:
            case 2:
                setStringProperty("keepaspect", "yes");
                setStringProperty("panscan", "1.0");
                setStringProperty("video-unscaled", "no");
                break;
            case 3:
                setStringProperty("keepaspect", "no");
                setStringProperty("panscan", "0.0");
                setStringProperty("video-unscaled", "no");
                break;
            default:
                setStringProperty("keepaspect", "yes");
                setStringProperty("panscan", "0.0");
                setStringProperty("video-unscaled", "no");
                break;
        }
    }

    long long durationMs() {
        return (long long)std::llround(doubleProperty("duration", 0.0) * 1000.0);
    }

    long long positionMs() {
        return (long long)std::llround(doubleProperty("time-pos", 0.0) * 1000.0);
    }

    long long bufferedPositionMs() {
        // A local file (finished download, file:// or a plain path) or a stream mpv has
        // cached to the end is fully available: report the whole timeline as loaded.
        double duration = doubleProperty("duration", 0.0);
        if (std::isfinite(duration) && duration > 0.0) {
            if (sourceIsLocalFile()) return (long long)std::llround(duration * 1000.0);
            double cacheTime = doubleProperty("demuxer-cache-time", 0.0);
            if (std::isfinite(cacheTime) && cacheTime >= duration - 1.0) {
                return (long long)std::llround(duration * 1000.0);
            }
        }
        double buffered = rawPositionSeconds() + cacheAheadSeconds();
        return (long long)std::llround(std::max(buffered, 0.0) * 1000.0);
    }

    bool sourceIsLocalFile() {
        std::string path = stringProperty("path", "");
        if (path.empty() || path == "-") return false;
        std::string head = path.substr(0, 8);
        std::transform(head.begin(), head.end(), head.begin(), [](unsigned char c) { return (char)std::tolower(c); });
        if (head.rfind("file://", 0) == 0) return true;
        // "C:\...", "\\server\share" or a relative path; anything with a scheme is a stream.
        return path.find("://") == std::string::npos;
    }

    bool isLoading() {
        bool paused = isPaused();
        bool eofReached = isEnded();
        bool idle = flagProperty("core-idle", true);
        bool bufferingCache = flagProperty("paused-for-cache", false);
        bool fileReady = doubleProperty("duration", 0.0) > 0.0 || int64Property("track-list/count", 0) > 0;
        return !fileReady || (idle && !paused && !eofReached) || bufferingCache;
    }

    bool isEnded() {
        return flagProperty("eof-reached", false);
    }

    std::string audioTracksJson() {
        return tracksJsonForType("audio");
    }

    std::string subtitleTracksJson() {
        return tracksJsonForType("sub");
    }

    void selectAudioTrackId(int trackId) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        int64_t id = trackId;
        mpvApi().setProperty(mpv, "aid", MPV_FORMAT_INT64, &id);
    }

    void selectSubtitleTrackId(int trackId) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        if (trackId < 0) {
            mpvApi().setPropertyString(mpv, "sid", "no");
            return;
        }
        int64_t id = trackId;
        mpvApi().setProperty(mpv, "sid", MPV_FORMAT_INT64, &id);
    }

    void addSubtitleUrl(const std::string &url) {
        if (url.empty()) return;
        command({"sub-add", url, "select"});
    }

    void removeExternalSubtitles() {
        removeExternalSubtitleTracks();
        setStringProperty("sid", "no");
    }

    void removeExternalSubtitlesAndSelect(int trackId) {
        removeExternalSubtitleTracks();
        if (trackId >= 0) {
            selectSubtitleTrackId(trackId);
        } else {
            setStringProperty("sid", "no");
        }
    }

    void setSubtitleDelayMs(int delayMs) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        int clamped = std::max(-60000, std::min(60000, delayMs));
        double delaySeconds = (double)clamped / 1000.0;
        mpvApi().setProperty(mpv, "sub-delay", MPV_FORMAT_DOUBLE, &delaySeconds);
    }

    void applySubtitleStyle(
        const std::string &textColor,
        const std::string &backgroundColor,
        const std::string &outlineColor,
        double outlineSize,
        bool bold,
        double fontSize,
        int subPos,
        bool useLibass,
        bool stripSdh
    ) {
        double size = std::max(18.0, std::min(96.0, fontSize));
        int64_t position = std::max(0, std::min(150, subPos));
        double scale = useLibass ? size / 54.0 : 1.0;
        double outline = std::max(0.0, std::min(8.0, outlineSize));
        std::string resolvedTextColor = textColor.empty() ? "#FFFFFFFF" : textColor;
        std::string resolvedBackgroundColor = backgroundColor.empty() ? "#00000000" : backgroundColor;
        std::string resolvedOutlineColor = outlineColor.empty() ? "#FF000000" : outlineColor;

        bool modeChanged = !hasAppliedSubtitleStyle || appliedSubtitleUseLibass != useLibass;
        bool sizeChanged = !hasAppliedSubtitleStyle || appliedSubtitleFontSize != size;
        bool positionChanged = !hasAppliedSubtitleStyle || appliedSubtitlePosition != position;
        bool boldChanged = !hasAppliedSubtitleStyle || appliedSubtitleBold != bold;
        bool textColorChanged = !hasAppliedSubtitleStyle || appliedSubtitleTextColor != resolvedTextColor;
        bool backgroundColorChanged =
            !hasAppliedSubtitleStyle || appliedSubtitleBackgroundColor != resolvedBackgroundColor;
        bool outlineColorChanged =
            !hasAppliedSubtitleStyle || appliedSubtitleOutlineColor != resolvedOutlineColor;
        bool outlineSizeChanged = !hasAppliedSubtitleStyle || appliedSubtitleOutlineSize != outline;
        bool stripSdhChanged = !hasAppliedSubtitleStyle || appliedSubtitleStripSdh != stripSdh;

        if (modeChanged) {
            setStringProperty("sub-ass-override", useLibass ? "scale" : "force");
        }
        if (modeChanged || (!useLibass && boldChanged)) {
            std::lock_guard<std::mutex> lock(mpvMutex);
            if (!mpv) return;
            const char *styleOverridesCommand[] = {
                "change-list",
                "sub-ass-style-overrides",
                useLibass ? "clr" : "set",
                useLibass ? "" : (bold ? "Bold=1" : "Bold=0"),
                nullptr,
            };
            mpvApi().command(mpv, styleOverridesCommand);
        }
        if (modeChanged || sizeChanged || positionChanged) {
            std::lock_guard<std::mutex> lock(mpvMutex);
            if (!mpv) return;
            if (modeChanged || sizeChanged) {
                mpvApi().setProperty(mpv, "sub-scale", MPV_FORMAT_DOUBLE, &scale);
                mpvApi().setProperty(mpv, "sub-font-size", MPV_FORMAT_DOUBLE, &size);
            }
            if (modeChanged || positionChanged) {
                mpvApi().setProperty(mpv, "sub-pos", MPV_FORMAT_INT64, &position);
            }
        }

        if (!useLibass) {
            if (modeChanged || textColorChanged) {
                setStringProperty("sub-color", resolvedTextColor);
            }
            if (modeChanged || backgroundColorChanged) {
                setStringProperty("sub-back-color", resolvedBackgroundColor);
                setStringProperty(
                    "sub-border-style",
                    resolvedBackgroundColor.rfind("#00", 0) == 0 ? "outline-and-shadow" : "opaque-box"
                );
            }
            if (modeChanged || outlineColorChanged) {
                setStringProperty("sub-outline-color", resolvedOutlineColor);
            }
            if (modeChanged || boldChanged) {
                setStringProperty("sub-bold", bold ? "yes" : "no");
            }
            if (modeChanged || outlineSizeChanged) {
                std::lock_guard<std::mutex> lock(mpvMutex);
                if (!mpv) return;
                mpvApi().setProperty(mpv, "sub-outline-size", MPV_FORMAT_DOUBLE, &outline);
            }
        }
        if (stripSdhChanged) {
            setStringProperty("sub-filter-sdh", stripSdh ? "yes" : "no");
            setStringProperty("sub-filter-sdh-harder", stripSdh ? "yes" : "no");
        }

        hasAppliedSubtitleStyle = true;
        appliedSubtitleUseLibass = useLibass;
        appliedSubtitleTextColor = resolvedTextColor;
        appliedSubtitleBackgroundColor = resolvedBackgroundColor;
        appliedSubtitleOutlineColor = resolvedOutlineColor;
        appliedSubtitleOutlineSize = outline;
        appliedSubtitleBold = bold;
        appliedSubtitleFontSize = size;
        appliedSubtitlePosition = position;
        appliedSubtitleStripSdh = stripSdh;
    }

private:
    HWND hostHwnd = nullptr;
    HWND containerHwnd = nullptr;
    HWND messageHwnd = nullptr;
    DWORD uiThreadId = 0;
    bool didOleInitialize = false;
    std::thread uiThread;

    ComPtr<ICoreWebView2Environment> environment;
    ComPtr<ICoreWebView2Controller> controller;
    ComPtr<ICoreWebView2> webView;
    EventRegistrationToken messageToken = {};
    EventRegistrationToken acceleratorToken = {};

    std::mutex uiTaskMutex;
    std::deque<std::function<void()>> uiTasks;

    std::mutex mpvMutex;
    mpv_handle *mpv = nullptr;
    std::thread eventThread;
    std::atomic_bool stopping = false;
    std::atomic_bool shuttingDown = false;
    std::atomic_bool hwdecLogged = false;  // one-shot log for hwdec-current

    // Timeline hover preview: separate hidden mpv handle; see PreviewFrameWorker.
    std::mutex previewMutex;
    std::unique_ptr<PreviewFrameWorker> previewWorker;

    bool hasAppliedSubtitleStyle = false;
    bool appliedSubtitleUseLibass = false;
    std::string appliedSubtitleTextColor;
    std::string appliedSubtitleBackgroundColor;
    std::string appliedSubtitleOutlineColor;
    double appliedSubtitleOutlineSize = 0.0;
    bool appliedSubtitleBold = false;
    double appliedSubtitleFontSize = 0.0;
    int64_t appliedSubtitlePosition = 0;
    bool appliedSubtitleStripSdh = false;

    JavaVM *javaVm = nullptr;
    jobject eventSink = nullptr;
    jmethodID eventMethod = nullptr;

    std::atomic_bool controlsWebReady = false;
    std::mutex controlsMutex;
    std::string pendingControlsJson;
    long long cachedTrackListCount = -1;
    LONG lastLayoutWidth = -1;
    LONG lastLayoutHeight = -1;
    std::string cachedTrackSelection;
    std::string cachedAudioTracksJson = "[]";
    std::string cachedSubtitleTracksJson = "[]";
    double initialStartSeconds = 0.0;
    std::string previewHeaderFields;

    friend LRESULT CALLBACK messageWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam);
    friend LRESULT CALLBACK containerWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam);

    void runNativeUiThread(
        std::string sourceUrl,
        std::vector<std::string> headerLines,
        bool playWhenReady,
        long long initialPositionMs,
        std::string controlsUrl,
        int decoderPriority,
        bool nvidiaRtxSuperResolutionEnabled,
        std::shared_ptr<InitializationState> initState
    ) {
        std::string failure;
        try {
            initializeOnNativeUiThread(sourceUrl, headerLines, playWhenReady, initialPositionMs, controlsUrl, decoderPriority, nvidiaRtxSuperResolutionEnabled);
        } catch (const std::exception &error) {
            failure = error.what();
            cleanupUiResources();
        }

        {
            std::lock_guard<std::mutex> lock(initState->mutex);
            initState->failure = failure;
            initState->complete = true;
        }
        initState->cv.notify_one();

        if (!failure.empty()) {
            return;
        }

        MSG msg = {};
        while (GetMessageW(&msg, nullptr, 0, 0) > 0) {
            TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
    }

    void initializeOnNativeUiThread(
        const std::string &sourceUrl,
        const std::vector<std::string> &headerLines,
        bool playWhenReady,
        long long initialPositionMs,
        const std::string &controlsUrl,
        int decoderPriority,
        bool nvidiaRtxSuperResolutionEnabled
    ) {
        registerWindowClasses();
        uiThreadId = GetCurrentThreadId();
        HRESULT oleResult = OleInitialize(nullptr);
        didOleInitialize = SUCCEEDED(oleResult);
        if (FAILED(oleResult)) {
            throw std::runtime_error(hresultMessage("OleInitialize", oleResult));
        }

        messageHwnd = CreateWindowExW(
            0,
            kMessageWindowClass,
            L"",
            0,
            0,
            0,
            0,
            0,
            HWND_MESSAGE,
            nullptr,
            gModule,
            this
        );
        if (!messageHwnd) {
            throw std::runtime_error("Unable to create Windows player message window.");
        }

        RECT bounds = {};
        GetClientRect(hostHwnd, &bounds);
        LONG width = std::max<LONG>(1, bounds.right - bounds.left);
        LONG height = std::max<LONG>(1, bounds.bottom - bounds.top);

        containerHwnd = CreateWindowExW(
            0,
            kContainerWindowClass,
            L"",
            WS_CHILD | WS_VISIBLE | WS_CLIPSIBLINGS,
            0,
            0,
            width,
            height,
            hostHwnd,
            nullptr,
            gModule,
            this
        );
        if (!containerHwnd) {
            throw std::runtime_error("Unable to create native player container window.");
        }

        startWebView(controlsUrl);
        startMpv(sourceUrl, headerLines, playWhenReady, initialPositionMs, decoderPriority, nvidiaRtxSuperResolutionEnabled);
        layoutNativeSubviews();
        if (!SetTimer(messageHwnd, NUVIO_TIMER_ID, 500, nullptr)) {
            throw std::runtime_error("Unable to start native player timer.");
        }
    }

    void cleanupUiResources() {
        if (messageHwnd) {
            KillTimer(messageHwnd, NUVIO_TIMER_ID);
        }
        if (webView && messageToken.value != 0) {
            webView->remove_WebMessageReceived(messageToken);
            messageToken.value = 0;
        }
        if (controller && acceleratorToken.value != 0) {
            controller->remove_AcceleratorKeyPressed(acceleratorToken);
            acceleratorToken.value = 0;
        }
        if (controller) {
            controller->Close();
            controller.Reset();
        }
        webView.Reset();
        environment.Reset();
        if (containerHwnd) {
            DestroyWindow(containerHwnd);
            containerHwnd = nullptr;
        }
        if (messageHwnd) {
            HWND hwnd = messageHwnd;
            messageHwnd = nullptr;
            DestroyWindow(hwnd);
        }
        if (didOleInitialize) {
            OleUninitialize();
            didOleInitialize = false;
        }
    }

    void postUiTask(std::function<void()> task) {
        if (shuttingDown.load()) return;
        {
            std::lock_guard<std::mutex> lock(uiTaskMutex);
            uiTasks.push_back(std::move(task));
        }
        HWND target = messageHwnd;
        if (target) {
            PostMessageW(target, WM_NUVIO_TASK, 0, 0);
        }
    }

    void sendUiTask(std::function<void()> task) {
        if (GetCurrentThreadId() == uiThreadId || !messageHwnd) {
            task();
            return;
        }

        auto done = std::make_shared<bool>(false);
        auto doneMutex = std::make_shared<std::mutex>();
        auto doneCv = std::make_shared<std::condition_variable>();
        {
            std::lock_guard<std::mutex> lock(uiTaskMutex);
            uiTasks.push_back([task = std::move(task), done, doneMutex, doneCv]() mutable {
                task();
                {
                    std::lock_guard<std::mutex> doneLock(*doneMutex);
                    *done = true;
                }
                doneCv->notify_one();
            });
        }
        // Both of these were unbounded, so a UI thread that had stopped pumping (already quit, or
        // stuck inside WebView2 teardown) blocked the caller forever. During shutdown that left the
        // player's windows alive on top of the AWT host, swallowing all input while video kept
        // playing. Bound both: a stalled UI thread now costs a short delay, not a permanent hang.
        DWORD_PTR sendResult = 0;
        SendMessageTimeoutW(
            messageHwnd, WM_NUVIO_TASK, 0, 0,
            SMTO_ABORTIFHUNG | SMTO_NORMAL, kUiTaskTimeoutMs, &sendResult
        );

        std::unique_lock<std::mutex> waitLock(*doneMutex);
        doneCv->wait_for(waitLock, std::chrono::milliseconds(kUiTaskTimeoutMs), [&]() { return *done; });
    }

    void startWebView(const std::string &controlsUrl) {
        std::wstring userDataDir = webViewUserDataDirectory();
        auto weakSelf = weak_from_this();
        HRESULT result = CreateCoreWebView2EnvironmentWithOptions(
            nullptr,
            userDataDir.c_str(),
            nullptr,
            Callback<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler>(
                [weakSelf, controlsUrl](HRESULT envResult, ICoreWebView2Environment *createdEnvironment) -> HRESULT {
                    auto self = weakSelf.lock();
                    if (!self || self->shuttingDown.load()) return S_OK;
                    if (FAILED(envResult) || !createdEnvironment) {
                        return S_OK;
                    }
                    self->environment = createdEnvironment;
                    auto controllerWeakSelf = weakSelf;
                    HRESULT controllerResult = createdEnvironment->CreateCoreWebView2Controller(
                        self->containerHwnd,
                        Callback<ICoreWebView2CreateCoreWebView2ControllerCompletedHandler>(
                            [controllerWeakSelf, controlsUrl](HRESULT controllerResult, ICoreWebView2Controller *createdController) -> HRESULT {
                                auto controllerSelf = controllerWeakSelf.lock();
                                if (!controllerSelf || controllerSelf->shuttingDown.load()) return S_OK;
                                if (FAILED(controllerResult) || !createdController) {
                                    return S_OK;
                                }
                                controllerSelf->controller = createdController;
                                createdController->get_CoreWebView2(&controllerSelf->webView);

                                ComPtr<ICoreWebView2Controller2> controller2;
                                if (SUCCEEDED(createdController->QueryInterface(IID_PPV_ARGS(&controller2))) && controller2) {
                                    COREWEBVIEW2_COLOR transparent = {0, 0, 0, 0};
                                    controller2->put_DefaultBackgroundColor(transparent);
                                }

                                ComPtr<ICoreWebView2Settings> settings;
                                if (controllerSelf->webView && SUCCEEDED(controllerSelf->webView->get_Settings(&settings)) && settings) {
                                    settings->put_AreDefaultContextMenusEnabled(FALSE);
                                    settings->put_IsStatusBarEnabled(FALSE);
                                }

                                if (controllerSelf->webView) {
                                    auto acceleratorWeakSelf = controllerWeakSelf;
                                    controllerSelf->controller->add_AcceleratorKeyPressed(
                                        Callback<ICoreWebView2AcceleratorKeyPressedEventHandler>(
                                            [acceleratorWeakSelf](ICoreWebView2Controller *, ICoreWebView2AcceleratorKeyPressedEventArgs *args) -> HRESULT {
                                                auto acceleratorSelf = acceleratorWeakSelf.lock();
                                                if (!acceleratorSelf || acceleratorSelf->shuttingDown.load() || !args) return S_OK;

                                                COREWEBVIEW2_KEY_EVENT_KIND keyEventKind = COREWEBVIEW2_KEY_EVENT_KIND_KEY_DOWN;
                                                UINT virtualKey = 0;
                                                args->get_KeyEventKind(&keyEventKind);
                                                args->get_VirtualKey(&virtualKey);
                                                if (
                                                    virtualKey == VK_F11 &&
                                                    (
                                                        keyEventKind == COREWEBVIEW2_KEY_EVENT_KIND_KEY_DOWN ||
                                                        keyEventKind == COREWEBVIEW2_KEY_EVENT_KIND_SYSTEM_KEY_DOWN
                                                    )
                                                ) {
                                                    args->put_Handled(TRUE);
                                                    acceleratorSelf->sendPlayerEvent("toggleFullscreen", 0.0);
                                                }
                                                return S_OK;
                                            }
                                        ).Get(),
                                        &controllerSelf->acceleratorToken
                                    );

                                    auto messageWeakSelf = controllerWeakSelf;
                                    controllerSelf->webView->add_WebMessageReceived(
                                        Callback<ICoreWebView2WebMessageReceivedEventHandler>(
                                            [messageWeakSelf](ICoreWebView2 *, ICoreWebView2WebMessageReceivedEventArgs *args) -> HRESULT {
                                                auto messageSelf = messageWeakSelf.lock();
                                                if (!messageSelf || messageSelf->shuttingDown.load() || !args) return S_OK;
                                                PWSTR messageJson = nullptr;
                                                if (SUCCEEDED(args->get_WebMessageAsJson(&messageJson)) && messageJson) {
                                                    messageSelf->handleWebMessage(std::wstring(messageJson));
                                                    CoTaskMemFree(messageJson);
                                                }
                                                return S_OK;
                                            }
                                        ).Get(),
                                        &controllerSelf->messageToken
                                    );
                                    controllerSelf->lastLayoutWidth = -1;
                                    controllerSelf->layoutNativeSubviews();
                                    std::wstring url = toWide(controlsUrl);
                                    controllerSelf->webView->Navigate(url.c_str());
                                    createdController->MoveFocus(COREWEBVIEW2_MOVE_FOCUS_REASON_PROGRAMMATIC);
                                }
                                return S_OK;
                            }
                        ).Get()
                    );
                    (void)controllerResult;
                    return S_OK;
                }
            ).Get()
        );
        if (FAILED(result)) {
            throw std::runtime_error(hresultMessage("CreateCoreWebView2EnvironmentWithOptions", result));
        }
    }

    void startMpv(
        const std::string &sourceUrl,
        const std::vector<std::string> &headerLines,
        bool playWhenReady,
        long long initialPositionMs,
        int decoderPriority,
        bool nvidiaRtxSuperResolutionEnabled
    ) {
        MpvApi &api = mpvApi();
        {
            std::lock_guard<std::mutex> lock(mpvMutex);
            mpv = api.create();
            if (!mpv) {
                throw std::runtime_error("mpv_create failed.");
            }
            initialStartSeconds = initialPositionMs > 0 ? (double)initialPositionMs / 1000.0 : 0.0;

            setMpvOptionStringLocked("config", "no");
            // Not forcing seekability: hosts that honour byte ranges are detected by mpv
            // itself, and forcing it on hosts that ignore ranges (e.g. Google "10Gbps" links)
            // made seeks/resumes download the file from the start. Those links are labelled
            // "No seek" by providers and auto-play avoids them.
            // Small warnings-only log so a failed seek/stream leaves evidence:
            // %LOCALAPPDATA%\Morrow\logs\mpv.log
            if (const char *localAppData = std::getenv("LOCALAPPDATA")) {
                std::string logDir = std::string(localAppData) + "/Morrow/logs";
                CreateDirectoryA((std::string(localAppData) + "/Morrow").c_str(), nullptr);
                CreateDirectoryA(logDir.c_str(), nullptr);
                std::string logFile = logDir + "/mpv.log";
                setMpvOptionStringLocked("log-file", logFile.c_str());
                setMpvOptionStringLocked("msg-level", "all=warn,cplayer=info");
            }
            setMpvOptionStringLocked("osc", "no");
            setMpvOptionStringLocked("input-default-bindings", "yes");
            setMpvOptionStringLocked("input-vo-keyboard", "no");
            setMpvOptionStringLocked("keep-open", "yes");
            setMpvOptionStringLocked("volume-max", "200");
            setMpvOptionStringLocked("vo", "gpu-next");
            if (nvidiaRtxSuperResolutionEnabled) {
                setMpvOptionStringLocked("gpu-api", "d3d11");
                setMpvOptionStringLocked("hwdec", "d3d11va");
                setMpvOptionStringLocked("d3d11-adapter", "NVIDIA");
            } else {
                setMpvOptionStringLocked("gpu-api", "auto");
                setMpvOptionStringLocked("hwdec", "auto");
            }
            setMpvOptionStringLocked("hwdec-codecs", "all");

            if (nvidiaRtxSuperResolutionEnabled) {
                setMpvOptionStringLocked("vf", "d3d11vpp=scale=2:scaling-mode=nvidia");
            }
            setMpvOptionStringLocked("target-colorspace-hint", "yes");
            if (decoderPriority == 0) {
                setMpvOptionStringLocked("vd-lavc-software-fallback", "no");
            } else if (decoderPriority == 2) {
                setMpvOptionStringLocked("hwdec", "no");
                setMpvOptionStringLocked("vd-lavc-software-fallback", "yes");
            } else {
                setMpvOptionStringLocked("vd-lavc-software-fallback", "yes");
            }
            // 0 = use every core: software 4K/HEVC decode stuttered when capped at 4 threads.
            setMpvOptionStringLocked("vd-lavc-threads", "0");
            setMpvOptionStringLocked("tone-mapping", "auto");
            setMpvOptionStringLocked("dither-depth", "auto");
            // Debanding every frame is expensive at 4K on weaker GPUs (dropped frames).
            setMpvOptionStringLocked("deband", "no");
            setMpvOptionStringLocked("scale", "spline36");
            setMpvOptionStringLocked("cscale", "spline36");
            // Bigger network reads + read-ahead keep high-bitrate 4K remux streams fed.
            setMpvOptionStringLocked("stream-buffer-size", "4MiB");
            setMpvOptionStringLocked("demuxer-readahead-secs", "30");
            // 256 MB ahead + 256 MB behind (was 512 + 256 before 1.1.57, then 192 + 64). 64 MB behind
            // was only ~10 s of a 4K file, so every jump back re-downloaded; 256 MB keeps the last
            // few minutes of a 1080p file (~40 s of a 4K remux) for instant back/forward seeks.
            const std::string diskCacheDir = playerDiskCacheDir();
            if (!diskCacheDir.empty()) {
                // On disk, not RAM: keep up to 8 GB already watched (a whole 4K episode) + 1 GB ahead.
                setMpvOptionStringLocked("cache-on-disk", "yes");
                setMpvOptionStringLocked("cache-dir", diskCacheDir.c_str());
                setMpvOptionStringLocked("demuxer-max-bytes", "1GiB");
                setMpvOptionStringLocked("demuxer-max-back-bytes", "8GiB");
            } else {
                setMpvOptionStringLocked("demuxer-max-bytes", "256MiB");
                setMpvOptionStringLocked("demuxer-max-back-bytes", "256MiB");
            }
            setMpvOptionStringLocked("demuxer-seekable-cache", "yes");
            setMpvOptionStringLocked("cache-secs", "36000");
            // Per-seek flags (exact / keyframes) decide precision; "no" conflicted with +exact.
            setMpvOptionStringLocked("hr-seek", "default");
            setMpvOptionStringLocked("hls-bitrate", "max");
            setMpvOptionStringLocked("ytdl-format", "bestvideo+bestaudio/best");
            // Hosts whose master playlists list raw .vtt subtitle files: ffmpeg fails on those and
            // leaves the kept-alive connection broken, so the next playlist reads garbage. Fresh
            // connections fix it (only for these hosts: keep-alive is faster everywhere else).
            // The host survives URL-encoding, so this also matches proxy-wrapped URLs.
            const bool noPersistentHttp = sourceUrl.find("finepulfe.xyz") != std::string::npos;
            setMpvOptionStringLocked("demuxer-lavf-o", noPersistentHttp
                ? "allowed_extensions=ALL,extension_picky=0,http_persistent=0"
                : "allowed_extensions=ALL,extension_picky=0");

            int64_t wid = (int64_t)(intptr_t)containerHwnd;
            int widResult = api.setOption(mpv, "wid", MPV_FORMAT_INT64, &wid);
            if (widResult < 0) {
                throw std::runtime_error(std::string("mpv wid option failed: ") + api.errorText(widResult));
            }

            if (!headerLines.empty()) {
                std::string headers;
                for (size_t index = 0; index < headerLines.size(); index++) {
                    if (index > 0) headers.push_back(',');
                    // Escape backslashes and commas in header values
                    for (char c : headerLines[index]) {
                        if (c == '\\' || c == ',') headers.push_back('\\');
                        headers.push_back(c);
                    }
                }
                setMpvOptionStringLocked("http-header-fields", headers.c_str());
                previewHeaderFields = headers;
            }

            int initResult = api.initialize(mpv);
            if (initResult < 0) {
                throw std::runtime_error(std::string("mpv_initialize failed: ") + api.errorText(initResult));
            }

            std::vector<const char *> loadCommand = {"loadfile", sourceUrl.c_str()};
            std::string loadOptions;
            if (initialPositionMs > 0) {
                char startBuffer[64];
                std::snprintf(startBuffer, sizeof(startBuffer), "start=%.3f", (double)initialPositionMs / 1000.0);
                loadOptions = startBuffer;
                loadCommand.push_back("replace");
                loadCommand.push_back("-1");
                loadCommand.push_back(loadOptions.c_str());
            }
            loadCommand.push_back(nullptr);

            int commandResult = api.command(mpv, loadCommand.data());
            if (commandResult < 0) {
                throw std::runtime_error(std::string("mpv loadfile failed: ") + api.errorText(commandResult));
            }
        }

        setPaused(!playWhenReady);
        auto self = shared_from_this();
        eventThread = std::thread([self]() { self->drainMpvEvents(); });
        createPreviewWorker(sourceUrl);
    }

    // Never throws: if anything goes wrong the controls just keep the time-only tooltip.
    void createPreviewWorker(const std::string &sourceUrl) {
        try {
            std::weak_ptr<WindowsMpvWebPlayer> weakSelf = weak_from_this();
            auto deliver = [weakSelf](double seconds, const std::string &dataUrl) {
                if (auto player = weakSelf.lock()) player->deliverPreviewFrame(seconds, dataUrl);
            };
            std::lock_guard<std::mutex> lock(previewMutex);
            previewWorker = std::make_unique<PreviewFrameWorker>(sourceUrl, previewHeaderFields, deliver);
        } catch (...) {}
    }

    void requestPreviewFrame(double seconds) {
        try {
            std::lock_guard<std::mutex> lock(previewMutex);
            if (previewWorker && !shuttingDown.load()) previewWorker->request(seconds);
        } catch (...) {}
    }

    void stopPreviewWorker() {
        std::unique_ptr<PreviewFrameWorker> worker;
        {
            std::lock_guard<std::mutex> lock(previewMutex);
            worker = std::move(previewWorker);
        }
        try {
            if (worker) worker->stop();
        } catch (...) {}
    }

    // Called on the preview thread; hops to the UI thread (postUiTask never blocks).
    void deliverPreviewFrame(double seconds, const std::string &dataUrl) {
        if (shuttingDown.load()) return;
        char secondsText[64];
        std::snprintf(secondsText, sizeof(secondsText), "%.3f", seconds);
        std::string script = std::string("window.playerPreviewFrame&&window.playerPreviewFrame(") + secondsText + ",\"" + dataUrl + "\")";
        auto self = shared_from_this();
        postUiTask([self, script]() {
            if (self->shuttingDown.load() || !self->webView) return;
            std::wstring wideScript = toWide(script);
            self->webView->ExecuteScript(wideScript.c_str(), nullptr);
        });
    }

    void layoutNativeSubviews() {
        if (!hostHwnd || !IsWindow(hostHwnd)) {
            return;
        }
        RECT bounds = {};
        GetClientRect(hostHwnd, &bounds);
        LONG width = std::max<LONG>(1, bounds.right - bounds.left);
        LONG height = std::max<LONG>(1, bounds.bottom - bounds.top);
        // The embedded host can lag behind when the window shrinks (e.g. after
        // un-maximizing), which pushed the right-hand controls off screen.
        // Never lay out larger than the visible top-level client area.
        HWND root = GetAncestor(hostHwnd, GA_ROOT);
        if (root && root != hostHwnd) {
            RECT rootClient = {};
            GetClientRect(root, &rootClient);
            POINT origin = {0, 0};
            MapWindowPoints(hostHwnd, root, &origin, 1);
            LONG visibleWidth = rootClient.right - origin.x;
            LONG visibleHeight = rootClient.bottom - origin.y;
            if (visibleWidth > 1) width = std::min(width, visibleWidth);
            if (visibleHeight > 1) height = std::min(height, visibleHeight);
        }
        if (width == lastLayoutWidth && height == lastLayoutHeight) {
            return;
        }
        lastLayoutWidth = width;
        lastLayoutHeight = height;
        if (containerHwnd) {
            SetWindowPos(containerHwnd, HWND_TOP, 0, 0, width, height, SWP_SHOWWINDOW | SWP_NOACTIVATE);
        }
        if (controller) {
            RECT webBounds = {0, 0, width, height};
            controller->put_Bounds(webBounds);
            controller->put_IsVisible(TRUE);
        }
    }

    void focusNativeControls() {
        if (containerHwnd && IsWindow(containerHwnd)) {
            SetFocus(containerHwnd);
        }
        if (controller) {
            controller->MoveFocus(COREWEBVIEW2_MOVE_FOCUS_REASON_PROGRAMMATIC);
        }
        if (webView && controlsWebReady.load()) {
            webView->ExecuteScript(
                L"(function(){var root=document.getElementById('playerRoot');"
                L"if(root){root.focus({preventScroll:true});}})()",
                nullptr
            );
        }
    }

    void flushPendingControlsJsonIfReady() {
        if (!webView || !controlsWebReady.load()) {
            return;
        }
        std::string controlsJson;
        {
            std::lock_guard<std::mutex> lock(controlsMutex);
            controlsJson = pendingControlsJson;
            pendingControlsJson.clear();
        }
        if (controlsJson.empty()) return;
        std::wstring script =
            L"(function(){if(!window.playerControls)return 'missing';window.playerControls(JSON.parse(" +
            javaScriptStringLiteral(controlsJson) +
            L"));return 'applied';})()";
        webView->ExecuteScript(script.c_str(), nullptr);
    }

    void syncControls(bool refreshTracks = false) {
        if (!webView) return;
        double duration = doubleProperty("duration", 0.0);
        double position = doubleProperty("time-pos", 0.0);
        double volumeLevel = volume();
        bool paused = isPaused();
        bool loading = isLoading();
        const long long trackCount = int64Property("track-list/count", 0);
        // Also refresh when the active audio/subtitle track changes, otherwise the
        // menu keeps showing the old selection (e.g. "Hindi") after a switch.
        const std::string trackSelection =
            stringProperty("aid", "") + "|" + stringProperty("sid", "");
        if (refreshTracks || trackCount != cachedTrackListCount || trackSelection != cachedTrackSelection) {
            cachedAudioTracksJson = audioTracksJson();
            cachedSubtitleTracksJson = subtitleTracksJson();
            cachedTrackListCount = trackCount;
            cachedTrackSelection = trackSelection;
        }

        std::ostringstream script;
        script << "window.playerUpdate({duration:" << duration
               << ",position:" << position
               << ",volumeLevel:" << volumeLevel
               << ",paused:" << (paused ? "true" : "false")
               << ",loading:" << (loading ? "true" : "false")
               << ",bufferedPositionMs:" << bufferedPositionMs()
               << ",windowChrome:" << windowChromeFlags()
               << ",audioTracks:" << cachedAudioTracksJson
               << ",subtitleTracks:" << cachedSubtitleTracksJson
               << "})";
        std::wstring wideScript = toWide(script.str());
        webView->ExecuteScript(wideScript.c_str(), nullptr);
    }

    void handleWebMessage(const std::wstring &messageJson) {
        std::string type = extractJsonString(messageJson, L"type");
        if (type.empty()) return;
        double value = extractJsonNumber(messageJson, L"value", 0.0);

        if (type == "controlsReady") {
            controlsWebReady.store(true);
            flushPendingControlsJsonIfReady();
            syncControls(true);
            return;
        }
        if (type == "selectAudioTrack") {
            selectAudioTrackId((int)std::llround(value));
            syncControls(true);
            return;
        }
        if (type == "selectSubtitleTrack") {
            selectSubtitleTrackId((int)std::llround(value));
            syncControls(true);
            return;
        }
        if (type == "setPlaybackState" || type == "setPlaybackStateQuiet") {
            bool shouldPlay = value >= 0.5;
            if (shouldPlay && isEnded()) {
                seekToMilliseconds(0);
            }
            setPaused(!shouldPlay);
            sendPlayerEvent(type, value);
            return;
        }
        if (type == "dragWindow") {
            beginWindowDrag();
            return;
        }
        // Window buttons drawn by the player's top bar (the app has no system caption).
        if (type == "windowMinimize" || type == "windowToggleMaximize" || type == "windowClose") {
            HWND rootWindow = containerHwnd ? GetAncestor(containerHwnd, GA_ROOT) : nullptr;
            customFrameSystemCommand(rootWindow, type == "windowMinimize" ? 0 : type == "windowToggleMaximize" ? 1 : 2);
            return;
        }
        if (type == "previewFrame") {
            // Handled natively; Kotlin never sees it (other platforms forward it and ignore it).
            requestPreviewFrame(value);
            return;
        }
        sendPlayerEvent(type, value);
    }

    static std::string extractJsonString(const std::wstring &json, const std::wstring &field) {
        std::wstring key = L"\"" + field + L"\"";
        size_t keyIndex = json.find(key);
        if (keyIndex == std::wstring::npos) return std::string();
        size_t colon = json.find(L':', keyIndex + key.size());
        if (colon == std::wstring::npos) return std::string();
        size_t quote = json.find(L'"', colon + 1);
        if (quote == std::wstring::npos) return std::string();

        std::wstring result;
        bool escaping = false;
        for (size_t index = quote + 1; index < json.size(); index++) {
            wchar_t ch = json[index];
            if (escaping) {
                switch (ch) {
                    case L'"': result.push_back(L'"'); break;
                    case L'\\': result.push_back(L'\\'); break;
                    case L'/': result.push_back(L'/'); break;
                    case L'b': result.push_back(L'\b'); break;
                    case L'f': result.push_back(L'\f'); break;
                    case L'n': result.push_back(L'\n'); break;
                    case L'r': result.push_back(L'\r'); break;
                    case L't': result.push_back(L'\t'); break;
                    default: result.push_back(ch); break;
                }
                escaping = false;
                continue;
            }
            if (ch == L'\\') {
                escaping = true;
                continue;
            }
            if (ch == L'"') break;
            result.push_back(ch);
        }
        return toUtf8(result);
    }

    static double extractJsonNumber(const std::wstring &json, const std::wstring &field, double fallback) {
        std::wstring key = L"\"" + field + L"\"";
        size_t keyIndex = json.find(key);
        if (keyIndex == std::wstring::npos) return fallback;
        size_t colon = json.find(L':', keyIndex + key.size());
        if (colon == std::wstring::npos) return fallback;
        size_t start = json.find_first_not_of(L" \t\r\n", colon + 1);
        if (start == std::wstring::npos) return fallback;
        size_t end = start;
        while (end < json.size()) {
            wchar_t ch = json[end];
            if (!(std::iswdigit(ch) || ch == L'-' || ch == L'+' || ch == L'.' || ch == L'e' || ch == L'E')) {
                break;
            }
            end++;
        }
        if (end <= start) return fallback;
        try {
            return std::stod(json.substr(start, end - start));
        } catch (...) {
            return fallback;
        }
    }

    void drainMpvEvents() {
        while (!stopping.load()) {
            mpv_handle *current = nullptr;
            {
                std::lock_guard<std::mutex> lock(mpvMutex);
                current = mpv;
            }
            if (!current) {
                return;
            }

            mpv_event *event = mpvApi().waitEvent(current, 0.5);
            if (!event) continue;
            if (event->event_id == MPV_EVENT_SHUTDOWN) {
                return;
            }
        }
    }

    JNIEnv *jniEnvDidAttach(bool *didAttach) {
        if (didAttach) *didAttach = false;
        if (!javaVm) return nullptr;
        JNIEnv *env = nullptr;
        jint status = javaVm->GetEnv((void **)&env, JNI_VERSION_1_6);
        if (status == JNI_OK) return env;
        if (status != JNI_EDETACHED) return nullptr;
        if (javaVm->AttachCurrentThread((void **)&env, nullptr) != JNI_OK) {
            return nullptr;
        }
        if (didAttach) *didAttach = true;
        return env;
    }

    void sendPlayerEvent(const std::string &type, double value) {
        if (!eventSink || !eventMethod) return;
        bool didAttach = false;
        JNIEnv *env = jniEnvDidAttach(&didAttach);
        if (!env) return;

        jstring eventType = newJavaStringUtf8(env, type);
        env->CallVoidMethod(eventSink, eventMethod, eventType, (jdouble)value);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
        if (eventType) {
            env->DeleteLocalRef(eventType);
        }
        if (didAttach) {
            javaVm->DetachCurrentThread();
        }
    }

    void setMpvOptionStringLocked(const char *name, const char *value) {
        (void)mpvApi().setOptionString(mpv, name, value);
    }

    double doubleProperty(const char *name, double fallback) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return fallback;
        double value = fallback;
        int result = mpvApi().getProperty(mpv, name, MPV_FORMAT_DOUBLE, &value);
        if (result < 0) {
            return fallback;
        }
        return value;
    }

    long long int64Property(const char *name, long long fallback) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return fallback;
        int64_t value = fallback;
        int result = mpvApi().getProperty(mpv, name, MPV_FORMAT_INT64, &value);
        if (result < 0) {
            return fallback;
        }
        return value;
    }

    bool flagProperty(const char *name, bool fallback) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return fallback;
        int flag = fallback ? 1 : 0;
        int result = mpvApi().getProperty(mpv, name, MPV_FORMAT_FLAG, &flag);
        if (result < 0) {
            return fallback;
        }
        return flag != 0;
    }

    std::string stringProperty(const char *name, const std::string &fallback) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return fallback;
        char *value = nullptr;
        int propertyResult = mpvApi().getProperty(mpv, name, MPV_FORMAT_STRING, &value);
        if (propertyResult < 0 || !value) {
            return fallback;
        }
        std::string result(value);
        mpvApi().freeValue(value);
        return result;
    }

    void setStringProperty(const char *name, const std::string &value) {
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        mpvApi().setPropertyString(mpv, name, value.c_str());
    }

    void command(const std::vector<std::string> &args) {
        if (args.empty()) return;
        std::lock_guard<std::mutex> lock(mpvMutex);
        if (!mpv) return;
        std::vector<const char *> cargs;
        cargs.reserve(args.size() + 1);
        for (const std::string &arg : args) {
            cargs.push_back(arg.c_str());
        }
        cargs.push_back(nullptr);
        mpvApi().command(mpv, cargs.data());
    }

    double rawPositionSeconds() {
        double position = doubleProperty("time-pos", 0.0);
        return std::isfinite(position) ? std::max(position, 0.0) : 0.0;
    }

    double effectiveCachePositionSeconds() {
        double position = rawPositionSeconds();
        if (initialStartSeconds > 0.0 && position + 5.0 < initialStartSeconds) {
            return initialStartSeconds;
        }
        return position;
    }

    double cacheAheadSeconds() {
        double effectivePosition = effectiveCachePositionSeconds();
        double cacheTime = doubleProperty("demuxer-cache-time", 0.0);
        if (std::isfinite(cacheTime) && cacheTime > 0.0) {
            if (cacheTime >= effectivePosition - 5.0) {
                return std::max(cacheTime - effectivePosition, 0.0);
            }
            return cacheTime;
        }

        double cacheDuration = doubleProperty("demuxer-cache-duration", 0.0);
        if (std::isfinite(cacheDuration) && cacheDuration > 0.0) {
            return cacheDuration;
        }
        return 0.0;
    }

    void removeExternalSubtitleTracks() {
        long long count = int64Property("track-list/count", 0);
        if (count <= 0) return;
        for (long long index = count - 1; index >= 0; index--) {
            std::string prefix = "track-list/" + std::to_string(index);
            std::string type = stringProperty((prefix + "/type").c_str(), "");
            bool external = flagProperty((prefix + "/external").c_str(), false);
            if (type == "sub" && external) {
                long long trackId = int64Property((prefix + "/id").c_str(), -1);
                if (trackId >= 0) {
                    command({"sub-remove", std::to_string(trackId)});
                }
            }
        }
    }

    std::string tracksJsonForType(const std::string &wantedType) {
        long long count = int64Property("track-list/count", 0);
        std::ostringstream json;
        json << "[";
        int logicalIndex = 0;
        bool first = true;
        for (long long index = 0; index < count; index++) {
            std::string prefix = "track-list/" + std::to_string(index);
            std::string type = stringProperty((prefix + "/type").c_str(), "");
            if (type != wantedType) continue;

            long long trackId = int64Property((prefix + "/id").c_str(), logicalIndex + 1);
            std::string title = trackStringAtIndex(index, "title");
            std::string language = trackStringAtIndex(index, "lang");
            std::string codec = trackStringAtIndex(index, "codec");
            std::string decoderDescription = trackStringAtIndex(index, "decoder-desc");
            std::string channels = trackStringAtIndex(index, "demux-channels");
            long long channelCount = int64Property((prefix + "/demux-channel-count").c_str(), 0);
            bool selected = flagProperty((prefix + "/selected").c_str(), false);
            bool forced = flagProperty((prefix + "/forced").c_str(), false);
            std::string label = formatTrackTitle(type, logicalIndex, title, language, codec, decoderDescription, channels, (int)channelCount);

            if (!first) json << ",";
            first = false;
            json << "{"
                 << "\"index\":" << logicalIndex << ","
                 << "\"id\":\"" << jsonEscape(std::to_string(trackId)) << "\","
                 << "\"label\":\"" << jsonEscape(label) << "\","
                 << "\"language\":\"" << jsonEscape(language) << "\","
                 << "\"selected\":" << (selected ? "true" : "false") << ","
                 << "\"forced\":" << (forced ? "true" : "false")
                 << "}";
            logicalIndex++;
        }
        json << "]";
        return json.str();
    }

    std::string trackStringAtIndex(long long index, const std::string &field) {
        return trim(stringProperty(("track-list/" + std::to_string(index) + "/" + field).c_str(), ""));
    }

    std::string formatTrackTitle(
        const std::string &type,
        int index,
        const std::string &title,
        const std::string &language,
        const std::string &codec,
        const std::string &decoderDescription,
        const std::string &channels,
        int channelCount
    ) {
        std::string base = !trim(title).empty()
            ? trim(title)
            : (!trim(language).empty()
                ? trim(language)
                : (type == "sub" ? "Subtitle " + std::to_string(index + 1) : "Track " + std::to_string(index + 1)));
        std::string codecName = codecDisplayName(codec);
        if (codecName.empty()) codecName = codecDisplayName(decoderDescription);
        std::string channelName = type == "audio" ? channelLayoutName(channels, channelCount) : "";

        std::vector<std::string> details;
        for (const std::string &detail : {channelName, codecName}) {
            if (!detail.empty() && !containsCaseInsensitive(base, detail)) {
                details.push_back(detail);
            }
        }
        if (details.empty()) return base;
        std::string suffix;
        for (size_t detailIndex = 0; detailIndex < details.size(); detailIndex++) {
            if (detailIndex > 0) suffix += ", ";
            suffix += details[detailIndex];
        }
        return base + " (" + suffix + ")";
    }

    std::string channelLayoutName(const std::string &channels, int channelCount) {
        std::string normalized = trim(channels);
        if (!normalized.empty() && lowerCopy(normalized) != "unknown") {
            std::string lower = lowerCopy(normalized);
            if (lower == "mono") return "Mono";
            if (lower == "stereo") return "Stereo";
            return normalized;
        }
        switch (channelCount) {
            case 1: return "Mono";
            case 2: return "Stereo";
            case 6: return "5.1";
            case 8: return "7.1";
            default: return channelCount > 0 ? std::to_string(channelCount) + "ch" : "";
        }
    }

    std::string codecDisplayName(const std::string &value) {
        std::string raw = trim(value);
        if (raw.empty()) return "";
        std::string codec = lowerCopy(raw);
        if (codec.find("eac3") != std::string::npos || codec.find("e-ac-3") != std::string::npos || codec.find("e ac-3") != std::string::npos) {
            return codec.find("joc") != std::string::npos || codec.find("atmos") != std::string::npos ? "E-AC-3-JOC" : "E-AC-3";
        }
        if (codec.find("truehd") != std::string::npos || codec.find("true hd") != std::string::npos) return "TrueHD";
        if (codec.find("ac3") != std::string::npos || codec.find("ac-3") != std::string::npos) return "AC-3";
        if (codec.find("dts-hd") != std::string::npos || codec.find("dtshd") != std::string::npos || codec.find("dts hd") != std::string::npos) return "DTS-HD";
        if (codec.find("dts") != std::string::npos || codec == "dca") return "DTS";
        if (codec.find("aac") != std::string::npos) return "AAC";
        if (codec.find("mp3") != std::string::npos || codec.find("mpeg audio") != std::string::npos) return "MP3";
        if (codec.find("mp2") != std::string::npos) return "MP2";
        if (codec.find("opus") != std::string::npos) return "Opus";
        if (codec.find("vorbis") != std::string::npos) return "Vorbis";
        if (codec.find("flac") != std::string::npos) return "FLAC";
        if (codec.find("alac") != std::string::npos) return "ALAC";
        if (codec.find("pcm") != std::string::npos || codec.find("wav") != std::string::npos) return "WAV";
        if (codec.find("pgs") != std::string::npos || codec.find("hdmv") != std::string::npos) return "PGS";
        if (codec.find("subrip") != std::string::npos || codec == "srt") return "SRT";
        if (codec.find("ass") != std::string::npos || codec.find("ssa") != std::string::npos) return "SSA";
        if (codec.find("webvtt") != std::string::npos || codec == "vtt") return "VTT";
        if (codec.find("ttml") != std::string::npos) return "TTML";
        if (codec.find("mov_text") != std::string::npos || codec.find("tx3g") != std::string::npos) return "TX3G";
        if (codec.find("dvb") != std::string::npos) return "DVB";
        return raw;
    }
};

LRESULT CALLBACK messageWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam) {
    if (message == WM_NCCREATE) {
        auto *create = reinterpret_cast<CREATESTRUCTW *>(lParam);
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(create->lpCreateParams));
        return TRUE;
    }
    auto *player = reinterpret_cast<WindowsMpvWebPlayer *>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));
    switch (message) {
        case WM_NUVIO_TASK:
            if (player) player->processUiTasks();
            return 0;
        case WM_TIMER:
            if (player && wParam == NUVIO_TIMER_ID) player->onTimer();
            return 0;
        case WM_NCDESTROY:
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
            return 0;
        default:
            return DefWindowProcW(hwnd, message, wParam, lParam);
    }
}

LRESULT CALLBACK containerWindowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam) {
    if (message == WM_NCCREATE) {
        auto *create = reinterpret_cast<CREATESTRUCTW *>(lParam);
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(create->lpCreateParams));
        return TRUE;
    }
    auto *player = reinterpret_cast<WindowsMpvWebPlayer *>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));
    switch (message) {
        case WM_KEYDOWN:
        case WM_SYSKEYDOWN:
            if (wParam == VK_F11) {
                if (player) player->sendPlayerEvent("toggleFullscreen", 0.0);
                return 0;
            }
            return DefWindowProcW(hwnd, message, wParam, lParam);
        case WM_LBUTTONDBLCLK:
            if (player) player->sendPlayerEvent("toggleFullscreen", 0.0);
            return 0;
        case WM_SIZE:
            return 0;
        case WM_ERASEBKGND: {
            RECT rect = {};
            GetClientRect(hwnd, &rect);
            FillRect((HDC)wParam, &rect, (HBRUSH)GetStockObject(BLACK_BRUSH));
            return 1;
        }
        case WM_NCDESTROY:
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
            return 0;
        default:
            return DefWindowProcW(hwnd, message, wParam, lParam);
    }
}

// Live handle registry: a JNI call racing with dispose() must see "no player"
// instead of dereferencing a freed holder (was an EXCEPTION_ACCESS_VIOLATION
// in updateControls when closing/switching streams).
std::mutex gHandleRegistryMutex;
std::unordered_map<jlong, std::shared_ptr<WindowsMpvWebPlayer>> gHandleRegistry;
jlong gNextHandleId = 0x4d4f5252; // arbitrary non-zero start

jlong registerPlayerHandle(const std::shared_ptr<WindowsMpvWebPlayer> &player) {
    std::lock_guard<std::mutex> lock(gHandleRegistryMutex);
    jlong id = ++gNextHandleId;
    gHandleRegistry[id] = player;
    return id;
}

std::shared_ptr<WindowsMpvWebPlayer> takePlayerHandle(jlong handle) {
    std::lock_guard<std::mutex> lock(gHandleRegistryMutex);
    auto it = gHandleRegistry.find(handle);
    if (it == gHandleRegistry.end()) return nullptr;
    auto player = it->second;
    gHandleRegistry.erase(it);
    return player;
}

std::shared_ptr<WindowsMpvWebPlayer> playerFromHandle(jlong handle) {
    if (handle == 0) return nullptr;
    std::lock_guard<std::mutex> lock(gHandleRegistryMutex);
    auto it = gHandleRegistry.find(handle);
    return it == gHandleRegistry.end() ? nullptr : it->second;
}

} // namespace

BOOL APIENTRY DllMain(HMODULE module, DWORD reason, LPVOID) {
    if (reason == DLL_PROCESS_ATTACH) {
        gModule = module;
        DisableThreadLibraryCalls(module);
    }
    return TRUE;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_create(
    JNIEnv *env,
    jobject,
    jlong hostViewPtr,
    jstring sourceUrl,
    jobjectArray headerLines,
    jboolean playWhenReady,
    jlong initialPositionMs,
    jstring controlsPageUrl,
    jint decoderPriority,
    jboolean nvidiaRtxSuperResolutionEnabled,
    jobject eventSink
) {
    HWND hostHwnd = (HWND)(intptr_t)hostViewPtr;
    std::string sourceUrlText = jstringToUtf8(env, sourceUrl);
    std::vector<std::string> headerLineValues = jstringArrayToVector(env, headerLines);
    std::string controlsPageUrlText = jstringToUtf8(env, controlsPageUrl);
    JavaVM *javaVm = nullptr;
    env->GetJavaVM(&javaVm);

    jobject eventSinkRef = nullptr;
    jmethodID eventMethod = nullptr;
    if (eventSink) {
        eventSinkRef = env->NewGlobalRef(eventSink);
        jclass eventSinkClass = env->GetObjectClass(eventSink);
        eventMethod = env->GetMethodID(eventSinkClass, "onPlayerEvent", "(Ljava/lang/String;D)V");
        env->DeleteLocalRef(eventSinkClass);
        if (!eventMethod) {
            if (eventSinkRef) env->DeleteGlobalRef(eventSinkRef);
            throwJavaError(env, "Native player event sink is missing onPlayerEvent(String, Double).");
            return 0;
        }
    }

    auto player = std::make_shared<WindowsMpvWebPlayer>();
    try {
        player->initialize(
            hostHwnd,
            sourceUrlText,
            headerLineValues,
            playWhenReady == JNI_TRUE,
            initialPositionMs,
            controlsPageUrlText,
            javaVm,
            decoderPriority,
            nvidiaRtxSuperResolutionEnabled == JNI_TRUE,
            eventSinkRef,
            eventMethod
        );
    } catch (const std::exception &error) {
        player->shutdown();
        throwJavaError(env, error.what());
        return 0;
    }

    return registerPlayerHandle(player);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_warmupWebView2(JNIEnv *env, jobject, jstring controlsPageUrl) {
    std::string controlsPageUrlText = jstringToUtf8(env, controlsPageUrl);
    return startWebView2Warmup(controlsPageUrlText) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_shutdownWebView2Warmup(JNIEnv *, jobject) {
    stopWebView2Warmup();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setWindowsDisplaySleepInhibited(JNIEnv *, jobject, jboolean inhibited) {
    return setDisplaySleepInhibited(inhibited == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_dispose(JNIEnv *, jobject, jlong handle) {
    if (handle == 0) return;
    std::shared_ptr<WindowsMpvWebPlayer> player = takePlayerHandle(handle);
    if (player) player->shutdown();
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_updateControls(JNIEnv *env, jobject, jlong handle, jstring controlsJson) {
    auto player = playerFromHandle(handle);
    std::string controlsJsonText = jstringToUtf8(env, controlsJson);
    if (player) player->updateControlsJson(controlsJsonText);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_requestFocus(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    if (player) player->requestFocus();
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_beginWindowDrag(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    if (player) player->beginWindowDrag();
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setWindowResizable(
    JNIEnv *, jobject, jlong windowHwnd, jboolean enabled
) {
    HWND window = (HWND)(intptr_t)windowHwnd;
    if (!window || !IsWindow(window)) return;
    LONG_PTR style = GetWindowLongPtrW(window, GWL_STYLE);
    if (enabled == JNI_TRUE) {
        style |= WS_THICKFRAME;
        style &= ~(WS_CAPTION | WS_SYSMENU | WS_MAXIMIZEBOX | WS_MINIMIZEBOX);
    } else {
        style &= ~(WS_THICKFRAME | WS_MAXIMIZEBOX | WS_MINIMIZEBOX);
    }
    SetWindowLongPtrW(window, GWL_STYLE, style);
    COLORREF black = RGB(0, 0, 0);
    DwmSetWindowAttribute(window, DWMWA_BORDER_COLOR, &black, sizeof(black));
    DwmSetWindowAttribute(window, DWMWA_CAPTION_COLOR, &black, sizeof(black));
    SetWindowPos(window, nullptr, 0, 0, 0, 0,
        SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_reparentSurfaceNative(JNIEnv *, jobject, jlong handle, jlong hostViewPtr) {
    auto player = playerFromHandle(handle);
    if (player) player->reparentSurface((HWND)(intptr_t)hostViewPtr);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setPaused(JNIEnv *, jobject, jlong handle, jboolean paused) {
    auto player = playerFromHandle(handle);
    if (player) player->setPaused(paused == JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_seekTo(JNIEnv *, jobject, jlong handle, jlong positionMs) {
    auto player = playerFromHandle(handle);
    if (player) player->seekToMilliseconds(positionMs);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_seekBy(JNIEnv *, jobject, jlong handle, jlong offsetMs) {
    auto player = playerFromHandle(handle);
    if (player) player->seekByMilliseconds(offsetMs);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setSpeed(JNIEnv *, jobject, jlong handle, jfloat speed) {
    auto player = playerFromHandle(handle);
    if (player) player->setSpeed(speed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_adjustVolume(JNIEnv *, jobject, jlong handle, jfloat delta) {
    auto player = playerFromHandle(handle);
    if (player) player->adjustVolume(delta);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setVolume(JNIEnv *, jobject, jlong handle, jfloat level) {
    auto player = playerFromHandle(handle);
    if (player) player->setVolume(level);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_durationMs(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player ? player->durationMs() : 0;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_positionMs(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player ? player->positionMs() : 0;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_bufferedPositionMs(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player ? player->bufferedPositionMs() : 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_isLoading(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player && player->isLoading() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_isEnded(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player && player->isEnded() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_isPaused(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return !player || player->isPaused() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_speed(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player ? (jfloat)player->speed() : 1.0f;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_volume(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return player ? (jfloat)player->volume() : 1.0f;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setResizeMode(JNIEnv *, jobject, jlong handle, jint mode) {
    auto player = playerFromHandle(handle);
    if (player) player->setResizeMode(mode);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_audioTracksJson(JNIEnv *env, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return newJavaStringUtf8(env, player ? player->audioTracksJson() : "[]");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_subtitleTracksJson(JNIEnv *env, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    return newJavaStringUtf8(env, player ? player->subtitleTracksJson() : "[]");
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_selectAudioTrack(JNIEnv *, jobject, jlong handle, jint trackId) {
    auto player = playerFromHandle(handle);
    if (player) player->selectAudioTrackId(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_selectSubtitleTrack(JNIEnv *, jobject, jlong handle, jint trackId) {
    auto player = playerFromHandle(handle);
    if (player) player->selectSubtitleTrackId(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_addSubtitleUrl(JNIEnv *env, jobject, jlong handle, jstring url) {
    auto player = playerFromHandle(handle);
    if (player) player->addSubtitleUrl(jstringToUtf8(env, url));
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_clearExternalSubtitles(JNIEnv *, jobject, jlong handle) {
    auto player = playerFromHandle(handle);
    if (player) player->removeExternalSubtitles();
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_clearExternalSubtitlesAndSelect(JNIEnv *, jobject, jlong handle, jint trackId) {
    auto player = playerFromHandle(handle);
    if (player) player->removeExternalSubtitlesAndSelect(trackId);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_applyWindowChrome(
    JNIEnv *,
    jobject,
    jlong windowHwnd,
    jboolean darkMode,
    jint captionColorRgb,
    jint borderColorRgb,
    jint textColorRgb
) {
    HWND hwnd = (HWND)(intptr_t)windowHwnd;
    applyDwmWindowChrome(
        hwnd,
        darkMode == JNI_TRUE,
        rgbIntToColorRef(captionColorRgb),
        rgbIntToColorRef(borderColorRgb),
        rgbIntToColorRef(textColorRgb)
    );

    // The window's default class brush is white, so any region Windows erases before Skia
    // repaints it flashes white. Erase to black instead; against the near-black UI it is
    // invisible even if a repaint lags.
    if (hwnd && IsWindow(hwnd)) {
        SetClassLongPtrW(hwnd, GCLP_HBRBACKGROUND, (LONG_PTR)GetStockObject(BLACK_BRUSH));
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_installCustomTitleBar(
    JNIEnv *env,
    jobject,
    jlong windowHwnd,
    jobject listener
) {
    try {
        return installCustomFrame(env, (HWND)(intptr_t)windowHwnd, listener) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setCustomTitleBarMaxButton(
    JNIEnv *,
    jobject,
    jlong windowHwnd,
    jint left,
    jint top,
    jint right,
    jint bottom
) {
    HWND hwnd = (HWND)(intptr_t)windowHwnd;
    std::lock_guard<std::mutex> lock(gCustomFrameMutex);
    auto it = gCustomFrames.find(hwnd);
    if (it == gCustomFrames.end()) return;
    it->second.maxButton = RECT{left, top, right, bottom};
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_beginCustomTitleBarDrag(JNIEnv *, jobject, jlong windowHwnd) {
    HWND hwnd = (HWND)(intptr_t)windowHwnd;
    if (customFrameActive(hwnd)) PostMessageW(hwnd, kMsgCustomFrameDrag, 0, 0);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_windowSystemCommand(JNIEnv *, jobject, jlong windowHwnd, jint command) {
    customFrameSystemCommand((HWND)(intptr_t)windowHwnd, command);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setWindowBorderlessFullscreen(
    JNIEnv *,
    jobject,
    jlong windowHwnd,
    jboolean fullscreen,
    jint x,
    jint y,
    jint width,
    jint height
) {
    setBorderlessFullscreen(
        (HWND)(intptr_t)windowHwnd,
        fullscreen == JNI_TRUE,
        x,
        y,
        width,
        height
    );
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_setSubtitleDelayMs(JNIEnv *, jobject, jlong handle, jint delayMs) {
    auto player = playerFromHandle(handle);
    if (player) player->setSubtitleDelayMs(delayMs);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nuvio_app_features_player_desktop_NativePlayerBridge_applySubtitleStyle(
    JNIEnv *env,
    jobject,
    jlong handle,
    jstring textColor,
    jstring backgroundColor,
    jstring outlineColor,
    jfloat outlineSize,
    jboolean bold,
    jfloat fontSize,
    jint subPos,
    jboolean useLibass,
    jboolean stripSdh
) {
    auto player = playerFromHandle(handle);
    if (!player) return;
    player->applySubtitleStyle(
        jstringToUtf8(env, textColor),
        jstringToUtf8(env, backgroundColor),
        jstringToUtf8(env, outlineColor),
        outlineSize,
        bold == JNI_TRUE,
        fontSize,
        subPos,
        useLibass == JNI_TRUE,
        stripSdh == JNI_TRUE
    );
}
