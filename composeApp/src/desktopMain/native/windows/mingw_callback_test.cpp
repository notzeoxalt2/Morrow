// Standalone MinGW COM ownership test; no WebView runtime or network needed.
#include <windows.h>
#include <WebView2.h>
#include "mingw_callback.h"
#include <cassert>
#include <memory>

int main() {
    int invoked = 0;
    auto lifetime = std::make_shared<int>(42);
    std::weak_ptr<int> weak = lifetime;
    auto callback = morrow::Callback<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler>(
        [&, lifetime](HRESULT result, ICoreWebView2Environment*) -> HRESULT {
            ++invoked;
            return result;
        });
    lifetime.reset();
    assert(!weak.expired());
    assert(callback->Invoke(E_ABORT, nullptr) == E_ABORT && invoked == 1);
    assert(callback->QueryInterface(__uuidof(IUnknown), nullptr) == E_POINTER);
    void* unknown = nullptr;
    assert(callback->QueryInterface(__uuidof(IUnknown), &unknown) == S_OK);
    void* handler = nullptr;
    assert(callback->QueryInterface(__uuidof(ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler), &handler) == S_OK);
    void* unsupported = reinterpret_cast<void*>(1);
    assert(callback->QueryInterface(__uuidof(ICoreWebView2Controller2), &unsupported) == E_NOINTERFACE);
    assert(unsupported == nullptr);
    callback.Reset();
    assert(!weak.expired());
    static_cast<IUnknown*>(unknown)->Release();
    static_cast<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler*>(handler)->Release();
    assert(weak.expired());
    auto throwing = morrow::Callback<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler>(
        [](HRESULT, ICoreWebView2Environment*) -> HRESULT { throw 1; });
    assert(throwing->Invoke(S_OK, nullptr) == E_FAIL);
}
