#pragma once

// MinGW's WRL implements ComPtr, but does not ship WRL's Callback helper.
// WebView2 handlers have one Invoke method and standard IUnknown ownership.
#include <atomic>
#include <utility>
#include <wrl/client.h>

// The Microsoft MIDL header lacks MinGW's UUID template specializations.
// Values below are the interface IDs declared by WebView2.h.
__CRT_UUID_DECL(ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler, 0x4e8a3389, 0xc9d8, 0x4bd2, 0xb6, 0xb5, 0x12, 0x4f, 0xee, 0x6c, 0xc1, 0x4d)
__CRT_UUID_DECL(ICoreWebView2CreateCoreWebView2ControllerCompletedHandler, 0x6c4819f3, 0xc9b7, 0x4260, 0x81, 0x27, 0xc9, 0xf5, 0xbd, 0xe7, 0xf6, 0x8c)
__CRT_UUID_DECL(ICoreWebView2Controller2, 0xc979903e, 0xd4ca, 0x4228, 0x92, 0xeb, 0x47, 0xee, 0x3f, 0xa9, 0x6e, 0xab)
__CRT_UUID_DECL(ICoreWebView2AcceleratorKeyPressedEventHandler, 0xb29c7e28, 0xfa79, 0x41a8, 0x8e, 0x44, 0x65, 0x81, 0x1c, 0x76, 0xdc, 0xb2)
__CRT_UUID_DECL(ICoreWebView2WebMessageReceivedEventHandler, 0x57213f19, 0x00e6, 0x49fa, 0x8e, 0x07, 0x89, 0x8e, 0xa0, 0x1e, 0xcb, 0xd2)
__CRT_UUID_DECL(ICoreWebView2NavigationCompletedEventHandler, 0xd33a35bf, 0x1c49, 0x4f98, 0x93, 0xab, 0x00, 0x6e, 0x05, 0x33, 0xfe, 0x1c)

namespace morrow {
template<class Interface, class Function, class Signature>
class WebViewCallback;

template<class Interface, class Function, class... Args>
class WebViewCallback<Interface, Function, HRESULT (STDMETHODCALLTYPE Interface::*)(Args...)> final
    : public Interface {
public:
    explicit WebViewCallback(Function function) : function_(std::move(function)) {}

    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID iid, void** result) override {
        if (!result) return E_POINTER;
        *result = nullptr;
        if (IsEqualIID(iid, __uuidof(IUnknown)) || IsEqualIID(iid, __uuidof(Interface))) {
            *result = static_cast<Interface*>(this);
            AddRef();
            return S_OK;
        }
        return E_NOINTERFACE;
    }

    ULONG STDMETHODCALLTYPE AddRef() override { return ++references_; }
    ULONG STDMETHODCALLTYPE Release() override {
        const ULONG remaining = --references_;
        if (!remaining) delete this;
        return remaining;
    }
    HRESULT STDMETHODCALLTYPE Invoke(Args... args) override {
        // Never let a C++ exception cross the COM ABI.
        try { return function_(args...); }
        catch (...) { return E_FAIL; }
    }

private:
    std::atomic<ULONG> references_{1};
    Function function_;
};

template<class Interface, class Function>
Microsoft::WRL::ComPtr<Interface> Callback(Function function) {
    Microsoft::WRL::ComPtr<Interface> result;
    result.Attach(new WebViewCallback<Interface, Function, decltype(&Interface::Invoke)>(std::move(function)));
    return result;
}
} // namespace morrow
