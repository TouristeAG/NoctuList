// The document editor window on Windows: a top-level window owned by the NoctuList window (so it
// stays above it) holding a WebView2 (the Edge engine Windows 10 and 11 already have; nothing is
// bundled but Microsoft's small WebView2Loader.dll). The page is the offline editor in
// composeResources/files/richeditor. The window lives on its own thread with its own message loop;
// calls from the JVM post messages to it. Messages from the page (window.chrome.webview.postMessage)
// reach the JVM callback as UTF-8 JSON strings.
//
// Built with mingw-w64 (see shared/nativeengines/windows/build.sh), against WebView2.h from the
// Microsoft.Web.WebView2 package.

#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <dwmapi.h>
#include <string>
#include "WebView2.h"

typedef void(__cdecl *NLEditorMessageCallback)(const char *json);

static const UINT WM_NL_EVAL = WM_APP + 1;
static const UINT WM_NL_CLOSE = WM_APP + 2;
static const wchar_t *kClass = L"NoctuListDocumentEditor";

struct Editor {
    HWND hwnd = nullptr;
    HWND owner = nullptr;
    ICoreWebView2Controller *controller = nullptr;
    ICoreWebView2 *webview = nullptr;
    NLEditorMessageCallback callback = nullptr;
    std::wstring title, url, background;
    int width = 1100, height = 820, dark = 0;
    COLORREF bg = RGB(246, 243, 247);
    bool closing = false;
    bool ready = false;
};

static Editor *gEditor = nullptr;
static CRITICAL_SECTION gLock;
static INIT_ONCE gLockOnce = INIT_ONCE_STATIC_INIT;

static BOOL CALLBACK InitLock(PINIT_ONCE, PVOID, PVOID *) {
    InitializeCriticalSection(&gLock);
    return TRUE;
}

static std::wstring Wide(const char *utf8) {
    if (!utf8) return L"";
    int n = MultiByteToWideChar(CP_UTF8, 0, utf8, -1, nullptr, 0);
    std::wstring out(n > 0 ? n - 1 : 0, L'\0');
    if (n > 1) MultiByteToWideChar(CP_UTF8, 0, utf8, -1, &out[0], n);
    return out;
}

static std::string Utf8(const wchar_t *wide) {
    if (!wide) return "";
    int n = WideCharToMultiByte(CP_UTF8, 0, wide, -1, nullptr, 0, nullptr, nullptr);
    std::string out(n > 0 ? n - 1 : 0, '\0');
    if (n > 1) WideCharToMultiByte(CP_UTF8, 0, wide, -1, &out[0], n, nullptr, nullptr);
    return out;
}

static void Send(Editor *e, const char *json) {
    if (e && e->callback) e->callback(json);
}

static void Fit(Editor *e) {
    if (!e->controller) return;
    RECT r;
    GetClientRect(e->hwnd, &r);
    e->controller->put_Bounds(r);
}

// ---------- COM handlers (no WRL with mingw) ----------

template <typename I>
struct Handler : I {
    ULONG refs = 1;
    ULONG STDMETHODCALLTYPE AddRef() override { return ++refs; }
    ULONG STDMETHODCALLTYPE Release() override {
        ULONG n = --refs;
        if (n == 0) delete this;
        return n;
    }
    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID riid, void **out) override {
        if (riid == IID_IUnknown || riid == __uuidof(I)) {
            *out = static_cast<I *>(this);
            AddRef();
            return S_OK;
        }
        *out = nullptr;
        return E_NOINTERFACE;
    }
    virtual ~Handler() = default;
};

struct MessageHandler : Handler<ICoreWebView2WebMessageReceivedEventHandler> {
    Editor *e;
    explicit MessageHandler(Editor *editor) : e(editor) {}
    HRESULT STDMETHODCALLTYPE Invoke(ICoreWebView2 *, ICoreWebView2WebMessageReceivedEventArgs *args) override {
        LPWSTR text = nullptr;
        if (SUCCEEDED(args->TryGetWebMessageAsString(&text)) && text) {
            std::string json = Utf8(text);
            CoTaskMemFree(text);
            // Paste from the page's own right-click menu comes here too: the app answers it with
            // the clipboard's HTML (WebDocEditor.desktop.kt).
            Send(e, json.c_str());
        }
        return S_OK;
    }
};

// Links in the text are never followed inside the editor; only the page itself loads.
struct NavigationHandler : Handler<ICoreWebView2NavigationStartingEventHandler> {
    Editor *e;
    explicit NavigationHandler(Editor *editor) : e(editor) {}
    HRESULT STDMETHODCALLTYPE Invoke(ICoreWebView2 *, ICoreWebView2NavigationStartingEventArgs *args) override {
        LPWSTR uri = nullptr;
        if (SUCCEEDED(args->get_Uri(&uri)) && uri) {
            if (e->url != uri) args->put_Cancel(TRUE);
            CoTaskMemFree(uri);
        }
        return S_OK;
    }
};

struct NewWindowHandler : Handler<ICoreWebView2NewWindowRequestedEventHandler> {
    HRESULT STDMETHODCALLTYPE Invoke(ICoreWebView2 *, ICoreWebView2NewWindowRequestedEventArgs *args) override {
        args->put_Handled(TRUE);
        return S_OK;
    }
};

struct ControllerHandler : Handler<ICoreWebView2CreateCoreWebView2ControllerCompletedHandler> {
    Editor *e;
    explicit ControllerHandler(Editor *editor) : e(editor) {}
    HRESULT STDMETHODCALLTYPE Invoke(HRESULT result, ICoreWebView2Controller *controller) override {
        if (FAILED(result) || !controller) {
            Send(e, "{\"type\":\"failed\"}");
            return S_OK;
        }
        controller->AddRef();
        e->controller = controller;
        controller->get_CoreWebView2(&e->webview);

        ICoreWebView2Controller2 *c2 = nullptr;
        if (SUCCEEDED(controller->QueryInterface(__uuidof(ICoreWebView2Controller2), (void **)&c2)) && c2) {
            COREWEBVIEW2_COLOR color = {0, 0, 0, 0};
            c2->put_DefaultBackgroundColor(color);
            c2->Release();
        }
        ICoreWebView2Settings *settings = nullptr;
        if (SUCCEEDED(e->webview->get_Settings(&settings)) && settings) {
            settings->put_AreDevToolsEnabled(FALSE);
            settings->put_IsStatusBarEnabled(FALSE);
            settings->put_IsZoomControlEnabled(FALSE);
            settings->put_AreDefaultContextMenusEnabled(TRUE);
            settings->Release();
        }
        EventRegistrationToken token;
        e->webview->add_WebMessageReceived(new MessageHandler(e), &token);
        e->webview->add_NavigationStarting(new NavigationHandler(e), &token);
        e->webview->add_NewWindowRequested(new NewWindowHandler(), &token);
        Fit(e);
        e->webview->Navigate(e->url.c_str());
        e->ready = true;
        return S_OK;
    }
};

struct EnvironmentHandler : Handler<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler> {
    Editor *e;
    explicit EnvironmentHandler(Editor *editor) : e(editor) {}
    HRESULT STDMETHODCALLTYPE Invoke(HRESULT result, ICoreWebView2Environment *env) override {
        if (FAILED(result) || !env) {
            Send(e, "{\"type\":\"failed\"}");
            return S_OK;
        }
        env->CreateCoreWebView2Controller(e->hwnd, new ControllerHandler(e));
        return S_OK;
    }
};

// ---------- window ----------

static LRESULT CALLBACK WindowProc(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
    Editor *e = reinterpret_cast<Editor *>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));
    switch (msg) {
        case WM_SIZE:
            if (e) Fit(e);
            return 0;
        case WM_GETMINMAXINFO: {
            auto *info = reinterpret_cast<MINMAXINFO *>(lp);
            info->ptMinTrackSize.x = 560;
            info->ptMinTrackSize.y = 420;
            return 0;
        }
        case WM_CLOSE:
            // The close button asks the page, which checks for unsaved changes like Cancel does.
            if (e && !e->closing && e->webview) {
                e->webview->ExecuteScript(L"window.NoctuEditor && NoctuEditor.requestClose()", nullptr);
                return 0;
            }
            DestroyWindow(hwnd);
            return 0;
        case WM_NL_EVAL: {
            auto *script = reinterpret_cast<std::wstring *>(lp);
            if (e && e->webview) e->webview->ExecuteScript(script->c_str(), nullptr);
            delete script;
            return 0;
        }
        case WM_NL_CLOSE:
            if (e) e->closing = true;
            DestroyWindow(hwnd);
            return 0;
        case WM_DESTROY:
            if (e) {
                if (e->controller) {
                    e->controller->Close();
                    e->controller->Release();
                    e->controller = nullptr;
                }
                if (e->webview) {
                    e->webview->Release();
                    e->webview = nullptr;
                }
            }
            // Give the focus back to NoctuList before the window goes.
            if (e && e->owner) SetForegroundWindow(e->owner);
            PostQuitMessage(0);
            return 0;
    }
    return DefWindowProcW(hwnd, msg, wp, lp);
}

typedef HRESULT(STDAPICALLTYPE *CreateEnvFn)(PCWSTR, PCWSTR, ICoreWebView2EnvironmentOptions *,
                                             ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler *);

static std::wstring gLoaderPath;

static DWORD WINAPI EditorThread(LPVOID param) {
    Editor *e = static_cast<Editor *>(param);
    CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);

    WNDCLASSEXW wc = {sizeof(wc)};
    wc.lpfnWndProc = WindowProc;
    wc.hInstance = GetModuleHandleW(nullptr);
    wc.hCursor = LoadCursorW(nullptr, MAKEINTRESOURCEW(32512));
    wc.hbrBackground = CreateSolidBrush(e->bg);
    wc.lpszClassName = kClass;
    RegisterClassExW(&wc);

    UINT dpi = 96;
    HMODULE user32 = GetModuleHandleW(L"user32.dll");
    auto getDpi = reinterpret_cast<UINT(WINAPI *)(HWND)>(GetProcAddress(user32, "GetDpiForWindow"));
    if (getDpi && e->owner) dpi = getDpi(e->owner);
    int w = MulDiv(e->width, dpi, 96), h = MulDiv(e->height, dpi, 96);
    RECT work;
    SystemParametersInfoW(SPI_GETWORKAREA, 0, &work, 0);
    if (w > work.right - work.left) w = work.right - work.left;
    if (h > work.bottom - work.top) h = work.bottom - work.top;
    int x = work.left + (work.right - work.left - w) / 2, y = work.top + (work.bottom - work.top - h) / 2;

    // Owned by the NoctuList window: always above it, minimised with it, no second taskbar button.
    e->hwnd = CreateWindowExW(0, kClass, e->title.c_str(), WS_OVERLAPPEDWINDOW, x, y, w, h, e->owner, nullptr,
                              wc.hInstance, nullptr);
    SetWindowLongPtrW(e->hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(e));
    BOOL darkMode = e->dark ? TRUE : FALSE;
    DwmSetWindowAttribute(e->hwnd, 20 /* DWMWA_USE_IMMERSIVE_DARK_MODE */, &darkMode, sizeof(darkMode));
    COLORREF caption = e->bg;
    DwmSetWindowAttribute(e->hwnd, 35 /* DWMWA_CAPTION_COLOR, Windows 11 */, &caption, sizeof(caption));
    ShowWindow(e->hwnd, SW_SHOW);
    SetForegroundWindow(e->hwnd);

    HMODULE loader = LoadLibraryW(gLoaderPath.c_str());
    auto create = loader ? reinterpret_cast<CreateEnvFn>(GetProcAddress(loader, "CreateCoreWebView2EnvironmentWithOptions")) : nullptr;
    // The editor keeps its data (none to speak of) next to the page, never in the app's folder.
    wchar_t temp[MAX_PATH];
    GetTempPathW(MAX_PATH, temp);
    std::wstring data = std::wstring(temp) + L"NoctuListEditor";
    if (!create || FAILED(create(nullptr, data.c_str(), nullptr, new EnvironmentHandler(e)))) {
        Send(e, "{\"type\":\"failed\"}");
        e->closing = true;
        DestroyWindow(e->hwnd);
    }

    MSG msg;
    while (GetMessageW(&msg, nullptr, 0, 0) > 0) {
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    UnregisterClassW(kClass, wc.hInstance);
    DeleteObject(wc.hbrBackground);

    NLEditorMessageCallback callback = e->callback;
    InitOnceExecuteOnce(&gLockOnce, InitLock, nullptr, nullptr);
    EnterCriticalSection(&gLock);
    if (gEditor == e) gEditor = nullptr;
    LeaveCriticalSection(&gLock);
    delete e;
    CoUninitialize();
    if (callback) callback("{\"type\":\"closed\"}");
    return 0;
}

extern "C" {

/** Where WebView2Loader.dll was extracted, before the first open. */
__declspec(dllexport) void nl_editor_set_loader(const char *path) { gLoaderPath = Wide(path); }

typedef HRESULT(STDAPICALLTYPE *VersionFn)(PCWSTR, LPWSTR *);

/** 1 when the Edge WebView2 runtime is installed (always on Windows 11, most Windows 10). */
__declspec(dllexport) int nl_editor_runtime_available() {
    HMODULE loader = LoadLibraryW(gLoaderPath.c_str());
    auto version = loader ? reinterpret_cast<VersionFn>(GetProcAddress(loader, "GetAvailableCoreWebView2BrowserVersionString")) : nullptr;
    LPWSTR value = nullptr;
    int ok = version && SUCCEEDED(version(nullptr, &value)) && value != nullptr;
    if (value) CoTaskMemFree(value);
    return ok;
}

/**
 * Opens the editor window owned by [owner] (the NoctuList window's HWND), or brings the open one
 * to the front (returns 0 then). [url] is the page as a file:/// URL.
 */
__declspec(dllexport) int nl_editor_open(const char *title, const char *url, int width, int height, int dark,
                                         int background, NLEditorMessageCallback callback, void *owner) {
    InitOnceExecuteOnce(&gLockOnce, InitLock, nullptr, nullptr);
    EnterCriticalSection(&gLock);
    if (gEditor) {
        HWND hwnd = gEditor->hwnd;
        LeaveCriticalSection(&gLock);
        if (hwnd) {
            ShowWindow(hwnd, SW_RESTORE);
            SetForegroundWindow(hwnd);
        }
        return 0;
    }
    Editor *e = new Editor();
    e->title = Wide(title);
    e->url = Wide(url);
    e->width = width;
    e->height = height;
    e->dark = dark;
    e->bg = RGB((background >> 16) & 0xff, (background >> 8) & 0xff, background & 0xff);
    e->callback = callback;
    e->owner = static_cast<HWND>(owner);
    gEditor = e;
    LeaveCriticalSection(&gLock);
    HANDLE thread = CreateThread(nullptr, 0, EditorThread, e, 0, nullptr);
    if (!thread) {
        EnterCriticalSection(&gLock);
        gEditor = nullptr;
        LeaveCriticalSection(&gLock);
        delete e;
        return 0;
    }
    CloseHandle(thread);
    return 1;
}

/** Runs [script] in the page (the app's answers: load, paste). */
__declspec(dllexport) void nl_editor_eval(const char *script) {
    InitOnceExecuteOnce(&gLockOnce, InitLock, nullptr, nullptr);
    EnterCriticalSection(&gLock);
    HWND hwnd = gEditor ? gEditor->hwnd : nullptr;
    LeaveCriticalSection(&gLock);
    if (hwnd) PostMessageW(hwnd, WM_NL_EVAL, 0, reinterpret_cast<LPARAM>(new std::wstring(Wide(script))));
}

/** Closes the window without asking (after a save, or when the page said "leave"). */
__declspec(dllexport) void nl_editor_close() {
    InitOnceExecuteOnce(&gLockOnce, InitLock, nullptr, nullptr);
    EnterCriticalSection(&gLock);
    HWND hwnd = gEditor ? gEditor->hwnd : nullptr;
    LeaveCriticalSection(&gLock);
    if (hwnd) PostMessageW(hwnd, WM_NL_CLOSE, 0, 0);
}

__declspec(dllexport) int nl_editor_is_open() {
    InitOnceExecuteOnce(&gLockOnce, InitLock, nullptr, nullptr);
    EnterCriticalSection(&gLock);
    int open = gEditor != nullptr;
    LeaveCriticalSection(&gLock);
    return open;
}

}  // extern "C"
