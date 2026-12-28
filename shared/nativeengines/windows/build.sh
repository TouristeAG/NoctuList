#!/usr/bin/env bash
# Builds WebEditorWindow.dll (x64) into shared/src/desktopMain/resources, with WebView2Loader.dll
# from the Microsoft.Web.WebView2 NuGet package (copy its build/native/x64/WebView2Loader.dll there).
# Any mingw-w64 C++ compiler works; Zig cross-compiles it from a Mac:
#   ZIG=~/.local/opt/zig-x86_64-macos-0.17.1/zig shared/nativeengines/windows/build.sh
# Until the DLL is in the resources, Windows keeps the Compose editor.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$here/../../src/desktopMain/resources/WebEditorWindow.dll"
cxx=${CXX:-}
if [[ -z "$cxx" && -n "${ZIG:-}" ]]; then cxx="$ZIG c++ -target x86_64-windows-gnu"; fi
cxx=${cxx:-x86_64-w64-mingw32-g++}
$cxx -shared -O2 -std=c++17 -I"$here/webview2" -o "$out" "$here/WebEditorWindow.cpp" -lole32 -ldwmapi -luser32 -lgdi32
echo "Built $out"
