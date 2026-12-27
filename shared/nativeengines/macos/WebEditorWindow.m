// The document editor window on macOS: a plain NSWindow holding a WKWebView (the system's
// WebKit, nothing bundled). The page is the offline editor in composeResources/files/richeditor.
// AWT already runs the AppKit loop on the main thread, so every call hops there with dispatch.
// Messages from the page arrive through window.webkit.messageHandlers.noctu and are handed to the
// JVM callback as UTF-8 JSON strings.

#import <Cocoa/Cocoa.h>
#import <WebKit/WebKit.h>

typedef void (*NLEditorMessageCallback)(const char *json);

@interface NLEditorWebView : WKWebView
@end

@interface NLEditorController : NSObject <NSWindowDelegate, WKScriptMessageHandler>
@property(nonatomic, strong) NSWindow *window;
@property(nonatomic, weak) NSWindow *parent;
@property(nonatomic, strong) NLEditorWebView *webView;
@property(nonatomic, assign) NLEditorMessageCallback callback;
@property(nonatomic, assign) BOOL closing;
@end

static NLEditorController *gEditor;

/** WKWebView answers the standard editing actions without declaring them. */
static void NLSend(NSView *view, SEL action) {
    [NSApp sendAction:action to:view from:nil];
}

@implementation NLEditorWebView
// The app has no Edit menu the web view can use, so the usual shortcuts are wired here.
// Undo and redo stay with the page's own keymap.
- (BOOL)performKeyEquivalent:(NSEvent *)event {
    NSEventModifierFlags flags = event.modifierFlags & NSEventModifierFlagDeviceIndependentFlagsMask;
    if (flags == NSEventModifierFlagCommand) {
        NSString *key = event.charactersIgnoringModifiers.lowercaseString;
        if ([key isEqualToString:@"x"]) { NLSend(self, @selector(cut:)); return YES; }
        if ([key isEqualToString:@"c"]) { NLSend(self, @selector(copy:)); return YES; }
        if ([key isEqualToString:@"v"]) { NLSend(self, @selector(paste:)); return YES; }
        if ([key isEqualToString:@"a"]) { NLSend(self, @selector(selectAll:)); return YES; }
        if ([key isEqualToString:@"w"]) { [self.window performClose:nil]; return YES; }
    }
    return [super performKeyEquivalent:event];
}
@end

@implementation NLEditorController

- (void)userContentController:(WKUserContentController *)controller didReceiveScriptMessage:(WKScriptMessage *)message {
    if (![message.body isKindOfClass:[NSString class]]) return;
    NSString *body = (NSString *)message.body;
    // Clipboard actions from the page's own right-click menu run natively, so a paste keeps the
    // formatting exactly like ⌘V.
    if ([body containsString:@"\"type\":\"command\""]) {
        if ([body containsString:@"\"name\":\"paste\""]) NLSend(self.webView, @selector(paste:));
        else if ([body containsString:@"\"name\":\"copy\""]) NLSend(self.webView, @selector(copy:));
        else if ([body containsString:@"\"name\":\"cut\""]) NLSend(self.webView, @selector(cut:));
        return;
    }
    if (self.callback) self.callback(body.UTF8String);
}

- (BOOL)windowShouldClose:(NSWindow *)sender {
    if (self.closing) return YES;
    // The red button asks the page, which checks for unsaved changes like Cancel does.
    [self.webView evaluateJavaScript:@"window.NoctuEditor && NoctuEditor.requestClose()" completionHandler:nil];
    return NO;
}

- (void)windowWillClose:(NSNotification *)notification {
    [self.parent removeChildWindow:self.window];
    NLEditorMessageCallback callback = self.callback;
    [self.webView.configuration.userContentController removeScriptMessageHandlerForName:@"noctu"];
    self.callback = NULL;
    if (gEditor == self) gEditor = nil;
    if (callback) callback("{\"type\":\"closed\"}");
}

@end

static NSColor *NLColor(int rgb) {
    return [NSColor colorWithSRGBRed:((rgb >> 16) & 0xff) / 255.0
                               green:((rgb >> 8) & 0xff) / 255.0
                                blue:(rgb & 0xff) / 255.0
                               alpha:1.0];
}

/**
 * Opens the editor window, or brings the open one to the front (returns 0 then). [indexPath] is
 * the page on disk; [readDir] the folder it may read (its scripts, styles and fonts).
 */
int nl_editor_open(const char *title, const char *indexPath, const char *readDir, int width, int height,
                   int dark, int background, NLEditorMessageCallback callback) {
    NSString *titleText = [NSString stringWithUTF8String:title];
    NSString *index = [NSString stringWithUTF8String:indexPath];
    NSString *dir = [NSString stringWithUTF8String:readDir];
    __block int opened = 0;
    void (^work)(void) = ^{
        if (gEditor) {
            [gEditor.window makeKeyAndOrderFront:nil];
            [NSApp activateIgnoringOtherApps:YES];
            return;
        }
        // The NoctuList window, taken before the editor window becomes the main one.
        NSWindow *appWindow = NSApp.mainWindow ?: NSApp.keyWindow;
        NLEditorController *controller = [[NLEditorController alloc] init];
        controller.callback = callback;

        WKWebViewConfiguration *config = [[WKWebViewConfiguration alloc] init];
        [config.userContentController addScriptMessageHandler:controller name:@"noctu"];
        NLEditorWebView *web = [[NLEditorWebView alloc] initWithFrame:NSMakeRect(0, 0, width, height) configuration:config];
        [web setValue:@NO forKey:@"drawsBackground"];
        web.autoresizingMask = NSViewWidthSizable | NSViewHeightSizable;
        web.allowsMagnification = NO;

        NSWindowStyleMask style = NSWindowStyleMaskTitled | NSWindowStyleMaskClosable |
                                  NSWindowStyleMaskMiniaturizable | NSWindowStyleMaskResizable |
                                  NSWindowStyleMaskFullSizeContentView;
        NSWindow *window = [[NSWindow alloc] initWithContentRect:NSMakeRect(0, 0, width, height)
                                                       styleMask:style
                                                         backing:NSBackingStoreBuffered
                                                           defer:NO];
        window.title = titleText;
        window.titlebarAppearsTransparent = YES;
        window.backgroundColor = NLColor(background);
        window.appearance = [NSAppearance appearanceNamed:dark ? NSAppearanceNameDarkAqua : NSAppearanceNameAqua];
        window.minSize = NSMakeSize(560, 420);
        window.releasedWhenClosed = NO;
        window.delegate = controller;
        window.contentView = web;
        [window center];
        window.frameAutosaveName = @"NoctuListDocumentEditor";

        controller.window = window;
        controller.webView = web;
        gEditor = controller;

        [web loadFileURL:[NSURL fileURLWithPath:index] allowingReadAccessToURL:[NSURL fileURLWithPath:dir isDirectory:YES]];
        [window makeKeyAndOrderFront:nil];
        // Attached above the NoctuList window: when the app comes back to the front (after copying
        // in another app), AWT raises its own window, and the editor must stay in front of it.
        NSWindow *parent = appWindow;
        if (!parent) {
            for (NSWindow *candidate in NSApp.orderedWindows) {
                if (candidate != window && candidate.isVisible && candidate.canBecomeMainWindow) { parent = candidate; break; }
            }
        }
        if (parent) {
            [parent addChildWindow:window ordered:NSWindowAbove];
            controller.parent = parent;
        }
        [NSApp activateIgnoringOtherApps:YES];
        opened = 1;
    };
    if ([NSThread isMainThread]) work();
    else dispatch_sync(dispatch_get_main_queue(), work);
    return opened;
}

/** Runs [script] in the page (the app's answers: load, focus). */
void nl_editor_eval(const char *script) {
    NSString *js = [NSString stringWithUTF8String:script];
    dispatch_async(dispatch_get_main_queue(), ^{
        [gEditor.webView evaluateJavaScript:js completionHandler:nil];
    });
}

/** Closes the window without asking (after a save, or when the page said "leave"). */
void nl_editor_close(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        if (!gEditor) return;
        gEditor.closing = YES;
        [gEditor.window close];
    });
}

int nl_editor_is_open(void) {
    return gEditor != nil;
}
