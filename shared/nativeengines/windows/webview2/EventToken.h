// The one Windows SDK type WebView2.h needs that mingw-w64 headers lack.
#pragma once
#ifndef __eventtoken_h__
#define __eventtoken_h__
typedef struct EventRegistrationToken {
    __int64 value;
} EventRegistrationToken;
#endif
