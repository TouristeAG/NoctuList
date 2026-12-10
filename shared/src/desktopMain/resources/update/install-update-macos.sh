#!/bin/bash
# Replaces the running NoctuList.app with the one inside a downloaded DMG, then reopens it.
# Usage: install-update-macos.sh <app pid> <dmg path> <installed .app path>
# Started by NoctuList just before it quits. If anything fails, the old app stays in place
# and the DMG is opened so the update can still be done by hand.

APP_PID="$1"
DMG="$2"
TARGET="$3"

echo "[$(date)] update: pid=$APP_PID dmg=$DMG target=$TARGET"

fail() {
    echo "[$(date)] update failed: $1"
    [ -n "$MNT" ] && { hdiutil detach "$MNT" -quiet -force 2>/dev/null; rmdir "$MNT" 2>/dev/null; }
    [ -n "$STAGE" ] && rm -rf "$STAGE"
    [ -d "$TARGET" ] && open "$TARGET"
    open "$DMG"
    exit 1
}

# Wait for NoctuList to quit (at most 60 s).
for _ in $(seq 1 120); do
    kill -0 "$APP_PID" 2>/dev/null || break
    sleep 0.5
done
kill -0 "$APP_PID" 2>/dev/null && fail "NoctuList did not quit"

MNT=$(mktemp -d /tmp/noctulist-update.XXXXXX) || fail "no temporary folder"
hdiutil attach -quiet -nobrowse -noautoopen -readonly -mountpoint "$MNT" "$DMG" || fail "could not open the DMG"

SRC=$(find "$MNT" -maxdepth 1 -name "*.app" -print -quit)
[ -n "$SRC" ] || fail "no app in the DMG"

# Copy next to the installed app first, so the swap below is two quick renames.
STAGE="$TARGET.update-$$"
rm -rf "$STAGE"
ditto "$SRC" "$STAGE" || fail "could not copy the new version"
hdiutil detach "$MNT" -quiet -force; rmdir "$MNT" 2>/dev/null
MNT=""

OLD="$TARGET.old-$$"
mv "$TARGET" "$OLD" || fail "could not move the installed app"
if ! mv "$STAGE" "$TARGET"; then
    mv "$OLD" "$TARGET"
    fail "could not put the new version in place"
fi
STAGE=""
rm -rf "$OLD"
xattr -dr com.apple.quarantine "$TARGET" 2>/dev/null
rm -f "$DMG"

echo "[$(date)] update installed, reopening"
open "$TARGET"
