# PhotoBooth stage 3 (admin and server) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the organisation's admins control of the PhotoBooth: its look (museum of period cameras, manual mode, no filter, logo, caption), its settings, the gallery of stored photos and their links, plus the optional hourly server task; and make the exit lock hold when the app is quit and relaunched.

**Architecture:** One synced organisation value (`photobooth_config`, a JSON string) carries everything the booth reads; a second one (`photobooth_auto_delete`) is read by the server. The booth takes its look from that value and nowhere else. The admin side is plain composables opened from a new "PhotoBooth" page of the full settings: an appearance editor and a gallery, both full-screen dialogs, so the two root files stay untouched. Admin data access goes through Firestore (records and links) and Storage (files and their `openUntil` metadata) with the rules of stage 2, unchanged. The server gets its first scheduled function.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform (Android and desktop), kotlinx.serialization.json, Firebase (Firestore, Storage, Functions v2 scheduler, Node 22, TypeScript bundled by esbuild), node:test with the Firebase emulators.

**Spec:** `docs/superpowers/specs/2026-12-05-photobooth-design.md` (sections 3, 6, 8, 9, 10, 12, 15). Earlier stages: `docs/superpowers/plans/2026-12-05-photobooth-1-booth.md`, `docs/superpowers/plans/2026-12-05-photobooth-2-sharing.md`.

## Global Constraints

- Nothing is merged into `main`, pushed or deployed. Work stays on `feature/photobooth` (and the side branches named under Tracks).
- Git: use `/usr/bin/git`. Commit messages start with `PhotoBooth: ` and carry no attribution line of any kind (no Co-Authored-By, no "Generated with"). Never commit `.DS_Store`, `.claude/`, `guides/`, `.superpowers/`, `node_modules`, `firebase/tests/firebase.json`. Commit with explicit paths (`git add <paths>` then `git commit -m … -- <paths>`), never `git add -A`.
- Gradle: prefix `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, one task per call, never `./gradlew --stop`. After any test run: `/usr/bin/git checkout -- shared/src/desktopMain/resources/CameraAuthorizationEngine.dylib shared/src/desktopMain/resources/LocalAuthenticationEngine.dylib`. The desktop app compile task is `:desktopApp:compileKotlinJvm`. A compile error "Internal error in file lowering … should not be called" that survives one rerun means an `expect` without its `actual`.
- Every user-visible string exists in the 7 locales (`values`, `values-fr`, `values-es`, `values-hi`, `values-la`, `values-zh-rCN`, `values-zh-rTW`). No em dash, no AI-sounding copy, no subtitle that repeats its title. French: no-break space before `?`, `:`, `!`. Spanish addresses people in the "ustedes" form, as stage 1 does.
- Strings: each task inserts its new keys directly after the anchor key its task names, in every locale file, so the tracks merge without conflict.
- Firestore rules stay at version 24 and Storage rules stay as they are. A task that believes it needs a rule change stops and reports instead of editing a rules file.
- The app and the page never build or store an address with a download token. An e-mail address is never stored or logged. Logs carry counts and exception class names, never a link id, a photo id or an address.
- Gallery, links and every admin write need the Google account's `admin` role in the organisation (`FirebaseOrgAdminAccess.currentUserIsOrgAdmin`). Synced settings follow `canEditSyncedInstitutionSettings`.
- Two copies stay byte-identical: `webform/functions/lib/index.js` and `shared/src/commonMain/composeResources/files/webform/functions/lib/index.js`; `setup-helper/noctulist-gcp.cjs` and `shared/src/commonMain/composeResources/files/setup/noctulist-gcp.cjs`.
- Offscreen renders asked by a task are written under the scratchpad path the dispatch gives; the temporary render test is deleted before the commit.

## Tracks

Three tracks run side by side, each in its own worktree so a Gradle build never sees another track's half-written files:

- Track A (worktree `photobooth`, branch `feature/photobooth`): Tasks 1, 2, 3, 5, 6, 7, 11, 12, in that order.
- Track B (worktree `photobooth-admin`, branch `feature/photobooth-admin`): Tasks 8, 9.
- Track S (worktree `photobooth-server`, branch `feature/photobooth-server`): Tasks 4, 10.

Tracks B and S are merged into `feature/photobooth` before Task 11. At most two tracks use Gradle at the same time.

## Review Focus

1. An admin of the app whose Google account lacks the organisation role opens the gallery: a clear "not available on this device" message, no listener started, no crash. (Task 9)
2. The synced value comes from a newer app, an older app, or is garbage: each field falls back to its own default, the modes are never empty, the booth never crashes. (Task 2)
3. A photo sits in two links and one of them is closed: the photo stays readable through the other link, until that link's end. (Task 8)
4. The hourly task meets a missing file, a malformed record or an organisation that fails: it goes on with the rest, stays bounded, and a second run changes nothing more. (Task 4)
5. The tablet is relaunched while locked in the booth, but the space was turned off meanwhile, or the exit lock was switched off: the normal welcome screen opens. (Task 1)
6. A logo with transparency, a very wide logo, a caption of 40 wide characters or with an emoji: all fit their box, nothing is cropped, transparency is kept. (Task 3)

---

### Task 1: The exit lock holds after quitting the app

The owner's report: with the exit lock on, a guest can quit the app, relaunch it and land on the welcome screen. A device that was in the booth with the exit lock on must reopen straight into the booth.

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothLockIn.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/SettingsManager.kt` (next to `isPhotoBoothExitLockEnabled`), `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothSpace.kt`, `shared/src/androidMain/kotlin/com/eventmanager/app/ui/AppRootContent.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/AppRootContent.desktop.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PhotoBoothLockInTest.kt`

**Interfaces:**
- Produces: `SettingsManager.isPhotoBoothLockedIn(): Boolean`, `SettingsManager.setPhotoBoothLockedIn(value: Boolean)` (device-local key `photobooth_locked_in`, default false); `class PhotoBoothLockIn(isExitLockOn: () -> Boolean, read: () -> Boolean, write: (Boolean) -> Unit)` with `fun onBoothShown()`, `fun onAdminExit()`, `fun onFreeExit()`, `fun onSpaceOff()`; `fun shouldReopenInPhotoBooth(lockedIn: Boolean, exitLockOn: Boolean, photoBoothEnabled: Boolean): Boolean`.

Rules:
- `onBoothShown()` (the booth is on screen, also when coming back from its settings): writes `true` when the exit lock is on, `false` when it is off.
- `onAdminExit()` (the admin check for leaving succeeded), `onFreeExit()` (leaving with the lock off) and `onSpaceOff()` (the space was turned off for the organisation): write `false`, before the exit callback runs.
- `shouldReopenInPhotoBooth` is true only when all three are true.
- At launch, at the exact point where each root would show the welcome screen (the space chooser), it shows the booth instead when `shouldReopenInPhotoBooth(...)` is true. It never skips sign-in, organisation choice, onboarding or the required-update screen: the booth opens only where the welcome would have. Leaving the booth afterwards lands on the welcome screen as usual.
- The Android process being killed and the task swiped away are the same case as a relaunch.

- [ ] **Step 1: Write the failing tests** in `PhotoBoothLockInTest`: `reopensOnlyWhenLockedInLockOnAndSpaceEnabled` (the eight combinations of `shouldReopenInPhotoBooth`), `showingTheBoothWithTheLockOnLocksIn`, `showingTheBoothWithTheLockOffClearsIt`, `adminExitClearsIt`, `freeExitClearsIt`, `spaceOffClearsIt`, each against a fake `read`/`write` pair.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.PhotoBoothLockInTest"`; expected: compilation fails (unknown class).
- [ ] **Step 3: Implement** `PhotoBoothLockIn`, `shouldReopenInPhotoBooth` and the two `SettingsManager` functions.
- [ ] **Step 4: Wire `PhotoBoothSpace`**: call `onBoothShown()` whenever the booth itself is composed, `onAdminExit()` in the `Exit` success branch, `onFreeExit()` where the booth leaves without a check, `onSpaceOff()` where it leaves because `enabledSpaces.photobooth` turned false.
- [ ] **Step 5: Wire both roots**: read the three values where the initial destination is decided and open the booth. Find how each root picks its first screen and how the welcome opens a space; reuse that path so the booth is entered exactly as from its welcome card.
- [ ] **Step 6: Run** the test class (pass), then `:shared:compileKotlinDesktop` and `:shared:compileDebugKotlinAndroid` (both succeed).
- [ ] **Step 7: Commit** `PhotoBooth: the exit lock holds when the app is quit and relaunched`. The report says, for each root, where the launch decision sits and which launch paths were followed in the code (cold start, restored state).

---

### Task 2: Booth configuration, synced, read by the booth

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothConfig.kt`
- Modify: `data/sync/InstitutionSettings.kt`, `data/SettingsManager.kt`, `ui/viewmodel/EventManagerViewModel.kt`, `ui/screens/photobooth/PhotoBoothFlow.kt`, `photobooth/PhotoBoothController.kt`, `photobooth/share/PhotoBoothSharer.kt`, `photobooth/share/PhotoBoothShareModel.kt` (all under `shared/src/commonMain/kotlin/com/eventmanager/app/`), and the tests that construct those classes
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PhotoBoothConfigTest.kt`

**Interfaces:**
- Produces:

```kotlin
data class PhotoBoothConfig(
    val appearance: PhotoBoothAppearance = PhotoBoothAppearance.DEFAULT,
    val publicChoice: Boolean = false,
    val publicCameras: List<String> = emptyList(),   // camera ids, in museum order, known ids only
    val logo: Boolean = false,
    val caption: String = "",                         // at most CAPTION_MAX characters, one line
    val modes: Set<PhotoBoothMode> = PhotoBoothMode.entries.toSet(),   // never empty
    val timerSeconds: Int = CaptureSequence.DEFAULT_TIMER,             // one of the booth's timer choices
    val sound: Boolean = true,
    val fillLight: Boolean = true,
    val linkHours: Int = 24,                          // one of LINK_HOUR_CHOICES
) {
    fun encode(): String
    companion object {
        val DEFAULT: PhotoBoothConfig
        const val CAPTION_MAX = 40
        val LINK_HOUR_CHOICES: List<Int>   // 1, 3, 6, 12, 24, 48, 72, 168
        fun decode(raw: String?): PhotoBoothConfig
    }
}

enum class AutoDeleteUnit(val code: Char) { DAYS('D'), MONTHS('M'), YEARS('Y') }
data class PhotoBoothAutoDelete(val amount: Int, val unit: AutoDeleteUnit) {   // amount 1..999
    fun encode(): String                              // "30:D"
    fun cutoffMillis(nowMillis: Long): Long           // calendar months and years, UTC
    companion object { fun decode(raw: String?): PhotoBoothAutoDelete? }   // "", null, malformed: null (off)
}
```

- `InstitutionSettingsKeys.PHOTOBOOTH_CONFIG = "photobooth_config"`, `InstitutionSettingsKeys.PHOTOBOOTH_AUTO_DELETE = "photobooth_auto_delete"`, both in `ALL` and in `FIREBASE_ONLY_KEYS`.
- `SettingsManager.getPhotoBoothConfigRaw(): String`, `setPhotoBoothConfigRaw(raw: String)`, `getPhotoBoothAutoDeleteRaw(): String`, `setPhotoBoothAutoDeleteRaw(raw: String)`, wired in `readInstitutionSettingValue` / `writeInstitutionSettingValue` like `space_photobooth_enabled`.
- `EventManagerViewModel.photoBoothConfig: StateFlow<PhotoBoothConfig>`, `photoBoothAutoDelete: StateFlow<PhotoBoothAutoDelete?>`, `setPhotoBoothConfig(config: PhotoBoothConfig)`, `setPhotoBoothAutoDelete(value: PhotoBoothAutoDelete?)`. They follow `setSpaceEnabled` / `_enabledSpaces` exactly, including the refresh when a remote value arrives.
- `PhotoBoothSharer` takes `linkLifetimeMs: () -> Long` (constructor parameter, replaces the constant `PhotoBoothShare.LINK_LIFETIME_MS`, which is removed). `PhotoBoothController` takes `defaultTimer: () -> Int`.
- `composeSessionPhoto(mode, shots, appearance: PhotoBoothAppearance, overlays: PhotoOverlays, store, zone)`: the look comes from `appearance.resolve()`; the separate `look` parameter is gone. `CURRENT_PHOTOBOOTH_APPEARANCE` and `currentPhotoBoothLook()` are deleted.

Rules:
- `encode()` is one JSON object with short keys; `decode` ignores unknown keys and repairs field by field: a wrong type or an unknown value gives that field's default; empty modes give all modes; a timer that is not one of `CaptureSequence`'s choices gives the default; unknown camera ids are dropped; the caption is trimmed, reduced to one line and cut at 40 characters. Null, blank or unparsable gives `DEFAULT`. `decode(encode(x)) == x` for every valid `x`.
- The booth reads `viewModel.photoBoothConfig` live: the look of the preview and of the next photo, the modes offered (`PhotoComposer.availableModes(look, config.modes)`; if the selected mode is no longer offered, the first offered one), the default timer, no tick and no shutter sound when `sound` is false, no white screen when `fillLight` is false, the link lifetime of the next share. A session already shared keeps its end time.
- `overlays` is `PhotoOverlays()` in this task (Task 3 fills it).

- [ ] **Step 1: Write the failing tests** in `PhotoBoothConfigTest`: `roundTripOfEveryField`, `blankNullAndGarbageGiveTheDefault`, `unknownKeysAreIgnored`, `eachBadFieldFallsBackAlone` (table: modes `[]`, modes with an unknown name, timer 4, linkHours 5, caption of 80 characters and one with a line break, cameras with an unknown id, appearance garbage), `autoDeleteRoundTrip` ("30:D", "6:M", "2:Y"), `autoDeleteRejects` ("", "0:D", "1000:D", "3:W", "x"), `cutoffGoesBackCalendarMonthsAndYears` (2026-03-31T12:00Z minus 1 month is 2026-02-28T12:00Z; 2028-02-29T00:00Z minus 1 year is 2027-02-28T00:00Z; 10 days is exactly 864000000 ms). Add to the sharer's tests `theLinkLastsTheConfiguredTime` (lifetime 3 hours gives `expiresAtMillis == now + 10_800_000`) and to the controller's tests `theTimerStartsAtTheConfiguredDefault`.
- [ ] **Step 2: Run** the three test classes; expected: compilation fails.
- [ ] **Step 3: Implement** the model, the two keys and the `SettingsManager` functions.
- [ ] **Step 4: Implement** the view model flows and setters.
- [ ] **Step 5: Rewire the booth** (`PhotoBoothFlow`, controller, sharer construction in the view model) as the rules say.
- [ ] **Step 6: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"` (pass), `:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`.
- [ ] **Step 7: Commit** `PhotoBooth: the organisation's booth settings, synced and read by the booth`.

---

### Task 3: Logo and caption on the prints

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothOverlayFactory.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoComposer.kt` (only if a test below fails), `ui/screens/photobooth/PhotoBoothFlow.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothOverlayFactoryTest.kt`, additions to the existing `PhotoComposer` tests

**Interfaces:**
- Consumes: `PhotoBoothConfig.logo`, `.caption` (Task 2), `SettingsManager.getInstitutionLogoPng()` (base64 PNG), `PhotoOverlays(logo, caption)`, `PhotoFrameOps.blit` (alpha blending).
- Produces: `object PhotoBoothOverlayFactory { fun logoFrame(base64Png: String, maxEdge: Int = 600): PhotoFrame?; fun captionFrame(text: String, measurer: TextMeasurer, onDark: Boolean, heightPx: Int = 96): PhotoFrame? }` and `fun photoOverlaysFor(config: PhotoBoothConfig, logoBase64: String, mode: PhotoBoothMode, darkStrip: Boolean, measurer: TextMeasurer): PhotoOverlays`.

Rules:
- The logo keeps its transparency: decode through Compose (`decodeBase64Image` and `ImageBitmap.readPixels`), not through `PhotoFrameCodec.decode`, which forces every pixel opaque. Downscale to `maxEdge` on the long side, never upscale.
- The caption is rasterised with the app's own typeface through the given `TextMeasurer` (drawn into an `ImageBitmap` with `CanvasDrawScope`), on a transparent background, dark ink `0xFF1A1A1A` on a light footer and light ink `0xFFF2F2F2` when `onDark`.
- `photoOverlaysFor`: no logo when `config.logo` is false or no logo is registered; no caption when it is blank; no caption in `SINGLE` (the spec puts it on the strip, the grid and the Polaroid only).
- `PhotoComposer` scales each overlay into its box keeping its proportions, centred vertically, never cropped, never larger than its natural size times 1.0 for the logo.
- The booth builds the overlays when the config, the registered logo or the look change, off the main thread for the pixel work, and passes them to `composeSessionPhoto`.

- [ ] **Step 1: Write the failing tests**: `aTransparentLogoStaysTransparent` (a 2x1 PNG with one clear and one opaque red pixel: alphas 0 and 255 in the frame), `aBigLogoIsReducedAndASmallOneIsKept`, `aBlankCaptionGivesNothing`, `theCaptionIsInkOnATransparentGround` (some pixels with alpha 0, some with the ink colour), `noCaptionOnASinglePhoto`, `noLogoWhenTheOptionIsOff`; composer tests `aWideLogoAndATallLogoBothFitTheFooter` and `aHalfTransparentLogoPixelBlendsWithTheFooter` on a strip.
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Implement** the factory, fix the composer only where a test shows a defect, wire the booth.
- [ ] **Step 4: Render check**: with a temporary test, write a strip, a grid, a Polaroid and a single photo of the default camera plus a strip of a dark-strip camera, each with a logo that has transparency and the caption "Nuit des musées 2026", to the scratchpad folder given in the dispatch. Look at them; say in the report what you saw. Delete the temporary test.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"` and the new test class, then `:shared:compileDebugKotlinAndroid`.
- [ ] **Step 6: Commit** `PhotoBooth: the association's logo and a caption on the prints`.

---

### Task 4: The hourly server task (Track S)

**Files:**
- Create: `webform/functions/src/photobooth.ts`, `webform/functions/test/photobooth.test.mjs`, `firebase/tests/functions/photobooth.test.mjs`
- Modify: `webform/functions/src/index.ts`, `webform/functions/src/common.ts` (`touchStatus`), `webform/functions/lib/index.js` (rebuilt) and its copy under `shared/src/commonMain/composeResources/files/webform/functions/lib/index.js`

**Interfaces:**
- Produces: export `photoBoothHourly` (`onSchedule` from `firebase-functions/v2/scheduler`: `schedule: "every 60 minutes"`, `region: REGION`, `timeoutSeconds: 300`, `retryCount: 0`); export `runPhotoBoothMaintenance(db, bucket, nowMillis: number, mailReady: boolean): Promise<{ orgs: number, photosDeleted: number, linksDeleted: number, sealed: number, orphans: number, errors: number }>`; pure exports `parseAutoDelete(raw): { amount: number, unit: "D" | "M" | "Y" } | null`, `autoDeleteCutoff(nowMillis, rule): number`.
- Fields this task writes (the app reads them in Task 5): `orgs/{org}/portalServer/status` gets `photoBoothRunAt: number` and `mail: boolean`, merged. On a photo record: `sealedAtMillis`, `filesCheckedAtMillis`.
- Fields the app writes (Task 8) and this task reads: on a link `status: "CLOSED"`, `closedAtMillis`; on a photo record `openUntil: 0`, `closedAtMillis`.

Data, as stage 2 left it: records `orgs/{org}/photoBoothPhotos/{id}` (21 characters; `takenAtMillis`, `openUntil`, `createdAtMillis`, …), links `orgs/{org}/photoBoothLinks/{id}` (`status`, `expiresAtMillis`, `photos: [{id, width, height}]`), files `orgs/{org}/photoBooth/{id}.jpg` and `{id}_t.jpg` in the default bucket. Readiness probes are link documents whose only field is `probe: true`.

Per organisation (`db.collection("orgs").listDocuments()`), in this order, each step in its own try/catch that counts an error and goes on:
1. **Automatic deletion.** Rule from `institutionSetting(db, orgId, "photobooth_auto_delete")`, format `^([1-9][0-9]{0,2}):([DMY])$`, anything else is off. Cut-off: now minus N days (N x 86400000 ms) or N calendar months or years in UTC, clamped to the month's last day. Delete every record with `takenAtMillis < cutoff`: both files first (`ignoreNotFound`), then the record.
2. **Links.** Delete a link when `expiresAtMillis + 7 days < now`; or `status == "CLOSED"` and `closedAtMillis + 7 days < now`; or it is a probe created more than 1 hour ago (`createTime`); or none of its photos has a record any more.
3. **Sealing.** For each record with `openUntil <= now` and `(sealedAtMillis ?? 0) < max(openUntil, closedAtMillis ?? 0, 1)`: remove the custom metadata `firebaseStorageDownloadTokens` from both files (`setMetadata({ metadata: { firebaseStorageDownloadTokens: null } })`, a missing file is not an error), then set `sealedAtMillis: now` on the record.
4. **Orphans.** A record created more than 1 hour ago without `filesCheckedAtMillis`: if its full-size file exists, set `filesCheckedAtMillis: now`; if not, delete its thumbnail and the record. A file under `orgs/{org}/photoBooth/` created more than 1 hour ago whose 21-character id has no record is deleted. Nothing outside that folder is ever listed or touched.
5. **Status.** Merge `{ photoBoothRunAt: now, mail: mailReady }` into `portalServer/status`.

Bounds: at most 500 deletions per organisation and per run; the rest waits for the next hour. Logs: one line per organisation with the counts, exception class names for errors, never an id.

`mailReady`: read `transport()` in `index.ts` and mirror what "mail is configured" means for both modes (`app_password`: `GMAIL_USER` and a real app password; `workspace`: sender and service account); the function declares the secret it needs for that.

`touchStatus` becomes a merge write, so `mail` and `photoBoothRunAt` survive the other triggers.

- [ ] **Step 1: Install** `npm ci` in `webform/functions` and in `firebase/tests` (this worktree has no `node_modules`).
- [ ] **Step 2: Write the failing unit tests** (`webform/functions/test/photobooth.test.mjs`): `parseAutoDelete` accepts "30:D", "6:M", "2:Y" and rejects "", "0:D", "1000:D", "3:W", "x"; `autoDeleteCutoff` for 2026-03-31T12:00Z minus one month (2026-02-28T12:00Z), 2028-02-29T00:00Z minus one year (2027-02-28T00:00Z), ten days (864000000 ms).
- [ ] **Step 3: Write the failing emulator tests** (`firebase/tests/functions/photobooth.test.mjs`, handler imported from `lib/index.js` and called with the emulator's Firestore and bucket, a unique organisation per test): `autoDeleteRemovesOldPhotosAndTheirFiles` and `autoDeleteOffTouchesNothing`; `aLinkEndedEightDaysAgoIsDeletedAndOneEndedSixDaysAgoIsKept`; `aLinkClosedEightDaysAgoIsDeleted`; `anOldProbeIsDeletedAndAFreshOneIsKept`; `aLinkWithoutAnyPhotoLeftIsDeleted`; `anExpiredPhotoLosesItsTokensOnce` (token metadata gone, `sealedAtMillis` set, second run leaves `sealedAtMillis` unchanged); `anOpenPhotoKeepsItsTokens`; `aClosedPhotoIsSealedAndAReopenedOneIsSealedAgainAfterItsNewEnd`; `aRecordWithoutItsFileIsRemovedAfterAnHour` and `aYoungRecordWithoutFileIsKept`; `aFileWithoutRecordIsRemovedAfterAnHour`; `filesOfOtherFoldersAreNeverTouched` (a file under `orgs/{org}/profilePhotos/`); `theStatusKeepsItsOtherFields` (`version` and `lastRunAt` written first, then the run: all four fields present); `touchStatusKeepsTheMailFlag`; `oneFailingOrganisationDoesNotStopTheOthers` (a record whose `takenAtMillis` is a string in one organisation, a normal deletion in another); `aSecondRunChangesNothing`.
- [ ] **Step 4: Run** `npm run test:functions` in `firebase/tests`; expected: the new tests fail (export missing).
- [ ] **Step 5: Implement** `photobooth.ts`, the export and the merge in `touchStatus`.
- [ ] **Step 6: Build** (`npm run build` in `webform/functions`), copy `lib/index.js` to the composeResources path (plain `cp`), run `npm test` in `webform/functions` and `npm run test:functions` in `firebase/tests`; expected: all pass, the older function tests included.
- [ ] **Step 7: Commit** `PhotoBooth: the hourly server task (automatic deletion, links, tokens, orphans)`.

---

### Task 5: The admin page and the booth settings

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/photobooth/admin/PhotoBoothAdminContent.kt`, `…/admin/PhotoBoothAdminRows.kt` (if the first grows past about 300 lines)
- Modify: `portal/PortalDocuments.kt` (`PortalServerStatus`), `ui/viewmodel/EventManagerViewModel.kt`, `shared/src/androidMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.desktop.kt`, strings in the 7 locales (anchor: after `photobooth_settings_exit_lock`, or the last `photobooth_settings_*` key if that one does not exist)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/PortalServerStatusTest.kt` (or the existing test of `PortalServerStatus`), `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PhotoBoothServerStateTest.kt`

**Interfaces:**
- Consumes: Task 2's flows and setters; Task 4's status fields.
- Produces: `PortalServerStatus` gains `mail: Boolean?` and `photoBoothRunAt: Long?` (absent stays null). `data class PhotoBoothServerState(val mailAvailable: Boolean, val autoDeleteAvailable: Boolean)` with `companion fun from(status: PortalServerStatus?): PhotoBoothServerState` (`mailAvailable = status != null && status.mail != false`; `autoDeleteAvailable = status?.photoBoothRunAt != null`). `EventManagerViewModel.photoBoothServer: StateFlow<PhotoBoothServerState>` and `fun refreshPhotoBoothServer()`. `@Composable fun PhotoBoothAdminContent(viewModel: EventManagerViewModel, canEdit: Boolean, onOpenAppearance: () -> Unit, onOpenGallery: () -> Unit, service: @Composable () -> Unit = {}, modifier: Modifier = Modifier)`.
- The stage 2 e-mail availability (`PhotoBoothLinkMail(serverHasRun = …)`) now uses `photoBoothServer.mailAvailable`.

The page, in the full settings on both platforms, directly after "Espaces", shown only when the PhotoBooth space is enabled for the organisation. Its title is the space's name. Sections, built with the settings kit already used by `SpacesSettingsContent` (`SettingsSwitchRow`, `SettingsDivider`, …):
1. Apparence: one row naming the current look (camera name, "Manuel" or "Aucun filtre") that calls `onOpenAppearance` (Task 6 gives it its screen; until then the callback does nothing).
2. Réglages du booth: the four modes as switches (the last one that is on cannot be switched off), default timer (the booth's own choices), sounds, fill light, link lifetime (1 h, 3 h, 6 h, 12 h, 24 h, 2 jours, 3 jours, 7 jours), automatic deletion: a switch, then an amount (1 to 999) and a unit (jours, mois, années). Without `autoDeleteAvailable` the automatic deletion rows are disabled with one sentence saying it needs the server to be published from the computer. Switching it on for the first time proposes 30 days and asks for a confirmation that names what will be deleted.
3. Galerie et liens: one row calling `onOpenGallery`.
4. `service()` (Task 11 fills it).

Without `canEdit` every control is disabled and the page carries the same read-only notice the other synced pages use.

- [ ] **Step 1: Write the failing tests**: `PortalServerStatus.fromMap` reads `mail` true, false and absent, `photoBoothRunAt` present and absent; `PhotoBoothServerState.from` for null, an old status without the two fields (mail available, auto delete not), `mail: false`, and a full one.
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Implement** the status fields, the state and the view model flow (read from the server with `getDocumentFromServer` when the page or the booth opens; a failure keeps the previous value).
- [ ] **Step 4: Build the page** and place it in both settings screens.
- [ ] **Step 5: Render check**: offscreen renders of the page in light and dark, 1280x800 and 400x860, in French, with and without `canEdit`, with and without the server; look at them and report. Delete the temporary test.
- [ ] **Step 6: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"`, the status test, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`.
- [ ] **Step 7: Commit** `PhotoBooth: the admin page with the booth's settings`.

---

### Task 6: The appearance editor and the museum

**Files:**
- Create: `…/ui/screens/photobooth/admin/PhotoBoothAppearanceScreen.kt`, `…/admin/PhotoBoothMuseum.kt` (the card and the carousel, reused by Task 7), `…/admin/PhotoBoothManualLookEditor.kt`, `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothSampleImage.kt`
- Modify: `photobooth/VintageCamera.kt` (card text and year label), `ui/screens/photobooth/admin/PhotoBoothAdminContent.kt` callers in the two settings screens (open the editor), strings in the 7 locales (anchor: after `photobooth_camera_digicam_2002`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PhotoBoothSampleImageTest.kt`, `…/VintageCameraTest.kt` additions, `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/AppearanceDraftTest.kt`

**Interfaces:**
- Consumes: `PhotoBoothConfig`, `setPhotoBoothConfig`, `photoOverlaysFor`, `PhotoComposer`, `LookRenderer`, the museum texts in `.superpowers/sdd/2026-12-05-photobooth-2-sharing/stage3-museum.json` (23 keys per locale: `photobooth_museum_<id>_text`, `photobooth_film_*`, `photobooth_camera_year_circa`; copy them as they are).
- Produces: `VintageCamera.textRes: StringResource` and `VintageCamera.yearIsApproximate: Boolean` (true for `digicam_2002` only); `@Composable fun cameraYearLabel(camera: VintageCamera): String`; `object PhotoBoothSampleImage { fun frame(width: Int = 960, height: Int = 720): PhotoFrame }`; `@Composable fun PhotoBoothMuseumCard(camera: VintageCamera, sample: ImageBitmap?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier)`; `@Composable fun PhotoBoothAppearanceScreen(viewModel: EventManagerViewModel, platformContext: PlatformContext, canEdit: Boolean, onClose: () -> Unit)`; `class AppearanceDraft(initial: PhotoBoothConfig)` holding the edited config with `fun selectCamera(id)`, `fun selectManual()`, `fun selectNone()`, `fun setManual(look: ManualLook)`, `fun setPublicChoice(on: Boolean)`, `fun togglePublicCamera(id)`, `val config: PhotoBoothConfig`, `val changed: Boolean`.

The screen is a full-screen dialog opened from the admin page (no change in the two root files). Preview on top, settings below; side by side on a wide landscape window.
- **Preview.** The print as the booth would make it: the source frame through `PhotoComposer` with the draft's look and overlays, for the mode chosen in a selector (Unique, Bande, Grille, Polaroid; the same frame repeated for the four shots), computed off the main thread at a reduced size and refreshed when the draft changes. Source frame: the live camera when one opens (`rememberPhotoBoothCamera` and its `preview` flow, the latest frame), otherwise `PhotoBoothSampleImage.frame()`. A small switch lets the admin turn the camera off. The camera is released when the screen closes.
- **Sample image**, drawn in code so there is nothing to license: a soft warm-to-cool background, six skin-tone patches from light to dark with gentle shading, six saturated colour patches, a grey ramp, and a few small bright lights on a dark corner. Deterministic.
- **Tabs** Musée, Manuel, Aucun filtre. Musée: a horizontal carousel of cards in chronological order, each with the sample rendered through that camera (small, computed once per source frame), the name, the year (`cameraYearLabel`, "vers 2002" for the digital compact) and the card text; the selected card is marked; the list scrolls to it on opening. Manuel: film (the nine films under their `photobooth_film_*` names plus "Sans rendu de film"), grain and vignette sliders (0 to 1), frame (four choices), date stamp (three choices). Aucun filtre: one sentence.
- **Below the tabs:** logo switch (disabled, with one sentence, when no logo is registered in the Association page), caption field (40 characters, counter), "Le public choisit l'appareil" switch and, when on, the twelve cameras as checkboxes (switching it on for the first time checks them all; the last checked one cannot be unchecked).
- "Enregistrer" writes the draft with `setPhotoBoothConfig` and closes; closing with unsaved changes asks first. Without `canEdit` the screen is read-only and has no save button.

- [ ] **Step 1: Write the failing tests**: `theSampleImageIsDeterministicAndHasTheAskedSize`, `everyCameraHasACardTextAndOnlyTheDigitalCompactIsApproximate`, draft tests `selectingACameraKeepsTheManualValuesForLater`, `firstSwitchOnChecksEveryCamera`, `theLastPublicCameraCannotBeUnchecked`, `changedIsFalseAfterEditingBackToTheStart`.
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Add the strings** from the JSON file to the 7 locales, the two `VintageCamera` fields and the sample image.
- [ ] **Step 4: Build** the draft, the museum card, the manual editor and the screen; open it from the admin page on both platforms.
- [ ] **Step 5: Render check**: the screen on each tab, light and dark, 1280x800 and 400x860, in French, with the sample image; one render in Latin and one in Hindi of the Musée tab to check that the card texts fit. Look at them and report. Delete the temporary test.
- [ ] **Step 6: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`.
- [ ] **Step 7: Commit** `PhotoBooth: the appearance editor and the museum of cameras`.

---

### Task 7: The public chooses the camera

**Files:**
- Create: `…/ui/screens/photobooth/PhotoBoothCameraSheet.kt`
- Modify: `photobooth/PhotoBoothSession.kt`, `ui/screens/photobooth/PhotoBoothFlow.kt`, `ui/screens/photobooth/PhotoBoothCaptureScreen.kt`, strings in the 7 locales (anchor: after the last key Task 6 added)
- Test: additions to `PhotoBoothSessionTest`, new `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PublicCameraChoiceTest.kt`

**Interfaces:**
- Consumes: `PhotoBoothConfig.publicChoice`, `.publicCameras`, `PhotoBoothMuseumCard` (Task 6).
- Produces: `PhotoBoothSession.chosenCameraId: String?` with `fun chooseCamera(id: String?)`, cleared by `end()`; `fun activeAppearance(config: PhotoBoothConfig, chosenCameraId: String?): PhotoBoothAppearance` (the chosen camera when public choice is on and the id is still allowed, otherwise `config.appearance`); `fun camerasOffered(config: PhotoBoothConfig): List<VintageCamera>` (the allowed cameras in museum order; empty when public choice is off).

Rules:
- When `camerasOffered` is not empty, the capture screen shows a button next to the camera's name label; it opens a sheet with the offered cameras as museum cards (the sample comes from the latest live preview frame, rendered small per camera, once when the sheet opens) and, first in the list, the organisation's own look when it is not one of the offered cameras ("Rendu de la soirée").
- The choice lasts for the session and applies to the photos taken after it. A new session starts with the organisation's look.
- The modes offered follow the active look (the Polaroid mode hides for instant-print cameras; if the selected mode disappears, the first offered one).
- The label on the capture screen always names the active look.

- [ ] **Step 1: Write the failing tests**: `theChoiceIsClearedWhenTheSessionEnds`, `aChosenCameraThatIsNoLongerAllowedFallsBack`, `noChoiceWhenTheOptionIsOff`, `theOfferedCamerasKeepTheMuseumOrder`.
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Implement** the session field, the two functions, the sheet and the button.
- [ ] **Step 4: Render check**: the capture screen with the button and the open sheet, landscape 1280x800 and portrait 400x860, light and dark, French. Report and delete the temporary test.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"`, `:shared:compileDebugKotlinAndroid`.
- [ ] **Step 6: Commit** `PhotoBooth: guests can pick the camera when the organisation allows it`.

---

### Task 8: Admin access to the stored photos and links (Track B)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/admin/PhotoBoothRecords.kt`, `…/admin/PhotoBoothAdmin.kt`, `…/admin/PhotoBoothAdminStorage.kt`
- Modify: `data/remote/FirebaseStorageData.kt` and its two actuals (`shared/src/androidMain/…/FirebaseStorageData.android.kt`, `shared/src/desktopMain/…/FirebaseStorageData.desktop.kt`), `photobooth/share/PhotoBoothShareModel.kt` (`STATUS_CLOSED`), `firebase/tests/rules/photobooth.test.mjs`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/admin/PhotoBoothRecordsTest.kt`, `…/admin/PhotoBoothAdminTest.kt`

**Interfaces:**
- Consumes: `FirestoreGateway` (`listenCollection`, `setPlainDocument(orgId, collection, docId, data, merge)`, `deleteDocument`), `PhotoBoothShare`, `PhotoBoothLinkDoc`, `PhotoBoothLinkPhoto`, the bucket candidates of `ProfilePhotoStorage.kt`.
- Produces:

```kotlin
data class PhotoBoothPhotoRecord(val id: String, val takenAtMillis: Long, val mode: String, val look: String,
    val width: Int, val height: Int, val sizeBytes: Long, val openUntil: Long, val createdAtMillis: Long) {
    companion object { fun fromMap(id: String, map: Map<String, Any?>): PhotoBoothPhotoRecord? }
}
data class PhotoBoothLinkRecord(val id: String, val status: String, val createdAtMillis: Long, val expiresAtMillis: Long,
    val bucket: String, val photos: List<PhotoBoothLinkPhoto>, val closedAtMillis: Long?) {
    fun isOpen(nowMillis: Long): Boolean
    companion object { fun fromMap(id: String, map: Map<String, Any?>): PhotoBoothLinkRecord? }
}
enum class StorageObjectState { EXISTS, MISSING, DENIED, FAILED }
interface PhotoBoothAdminStorage {
    suspend fun thumbBytes(photoId: String): ByteArray?
    suspend fun photoBytes(photoId: String): ByteArray?
    suspend fun delete(photoId: String): Boolean               // both files; a missing file counts as deleted
    suspend fun setOpenUntil(photoId: String, value: String): Boolean   // both files; "0" closes
    suspend fun state(path: String): StorageObjectState
}
data class AdminBatch(val done: Int, val failed: Int)
sealed interface AdminLinkOutcome { data class Ready(val linkId: String, val url: String, val expiresAtMillis: Long, val photoCount: Int) : AdminLinkOutcome; data class Failed(val reason: ShareFailure) : AdminLinkOutcome }
class PhotoBoothAdmin(gateway: FirestoreGateway, storage: PhotoBoothAdminStorage, orgId: String, now: () -> Long,
    newLinkId: () -> String, linkUrl: (String) -> String, orgName: () -> String, bucket: () -> String) {
    fun watch(onPhotos: suspend (List<PhotoBoothPhotoRecord>) -> Unit, onLinks: suspend (List<PhotoBoothLinkRecord>) -> Unit): AutoCloseable
    suspend fun deletePhotos(ids: Collection<String>): AdminBatch
    suspend fun closeLink(link: PhotoBoothLinkRecord, allLinks: List<PhotoBoothLinkRecord>): Boolean
    suspend fun createLink(photos: List<PhotoBoothPhotoRecord>, lifetimeHours: Int): AdminLinkOutcome
    companion object { fun olderThan(photos: List<PhotoBoothPhotoRecord>, cutoffMillis: Long): List<PhotoBoothPhotoRecord> }
}
```

- New `internal expect suspend fun firebaseStorageSetOpenUntil(bucket: String, path: String, openUntil: String, platformContext: PlatformContext?): StorageObjectState` and `internal expect suspend fun firebaseStorageObjectState(bucket: String, path: String, platformContext: PlatformContext?): StorageObjectState` (Android: `updateMetadata` with the custom metadata key `openUntil`, `getMetadata`; desktop: `PATCH` and `GET` of `/v0/b/{bucket}/o/{encoded path}` with the `Authorization: Firebase <idToken>` scheme the stage 2 upload uses; 404 is `MISSING`, 401 and 403 are `DENIED`). The full-size read accepts files up to 12 MiB (the profile-photo limit of 5 MiB must not apply to it).
- `class FirebasePhotoBoothAdminStorage(platformContext, settingsManager, orgId)` implements the interface, trying the bucket candidates and remembering the one that answered.

Rules:
- `fromMap` returns null for a probe document, a missing or mistyped required field, or an id of the wrong shape; numbers may arrive as Long or Double.
- `deletePhotos`: for each photo the two files first, the record last, so a failure leaves the photo visible for another try. A link that contained it keeps working for its other photos.
- `closeLink`: first the link itself (`status: "CLOSED"`, `closedAtMillis: now`, merged), so the page closes even if the rest fails. Then for each of its photos: if no other link that is open now contains it, set the files' `openUntil` to `"0"` and merge `openUntil: 0, closedAtMillis: now` into the record; if other open links contain it, set files and record to the latest end among those links. Returns false when the link write failed.
- `createLink`: 1 to 20 photos, `lifetimeHours` one of `PhotoBoothConfig.LINK_HOUR_CHOICES` (same list; do not depend on Task 2's class, repeat the list here as a constant with a comment naming it). End = now + hours. For each photo whose `openUntil` is earlier than the end: files then record get the new end. The link document is written last with `PhotoBoothLinkDoc` (bucket from `bucket()`, name from `orgName()`). Any failed write gives `Failed(OFFLINE)` or `Failed(DENIED)` and no link.
- Nothing here builds a token address.

- [ ] **Step 1: Write the failing tests** with a fake gateway and a fake storage that record their calls in order: `aRecordParsesFromLongsAndDoubles`, `aProbeAndABrokenRecordGiveNull`, `aLinkIsOpenOnlyWhileOpenAndNotExpired`; `deletingRemovesFilesBeforeTheRecord`, `aFailedFileKeepsTheRecord`; `closingWritesTheLinkFirst`, `closingZeroesAPhotoNoOtherLinkCovers`, `closingKeepsAPhotoAnotherOpenLinkCoversUntilThatLinksEnd`, `anExpiredOtherLinkDoesNotCover`; `creatingExtendsOnlyThePhotosThatEndEarlier`, `creatingWritesTheLinkLast`, `creatingRefusesZeroAndTwentyOnePhotos`, `aFailedExtensionGivesNoLink`; `olderThanIsStrict`.
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Implement** the records, the admin class, the storage interface with its Firebase implementation and the two expect/actual pairs.
- [ ] **Step 4: Rules tests** (`firebase/tests/rules/photobooth.test.mjs`): add what is missing among `anAdminClosesALinkAndTheVisitorIsRefused` (admin merge of `status: "CLOSED"`, then the public get fails), `aMemberCannotCloseALink`, `anAdminZeroesARecord`, `anAdminExtendsAFileWithinSevenDaysForANewLink`. Run `npm run test:rules` in `firebase/tests` (run `npm ci` there first: this worktree has no `node_modules`); all pass.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"`, `:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`.
- [ ] **Step 6: Commit** `PhotoBooth: admin access to the stored photos and their links`.

---

### Task 9: The gallery and the links (Track B)

**Files:**
- Create: `…/ui/screens/photobooth/admin/PhotoBoothManagementScreen.kt`, `…/admin/PhotoBoothGalleryTab.kt`, `…/admin/PhotoBoothLinksTab.kt`, `…/admin/PhotoBoothAdminLinkDialog.kt`, `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/admin/PhotoBoothGalleryModel.kt`
- Modify: `ui/viewmodel/EventManagerViewModel.kt` (one factory: `fun photoBoothAdmin(): PhotoBoothAdmin?` and `fun photoBoothAdminStorage(): PhotoBoothAdminStorage?`, null without Firebase), strings in the 7 locales (anchor: after `photobooth_mode_polaroid`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/admin/PhotoBoothGalleryModelTest.kt`

**Interfaces:**
- Consumes: Task 8; `FirebaseOrgAdminAccess.currentUserIsOrgAdmin`; the QR code composable of the stage 2 retrieval screen; `EventDatePickerField`.
- Produces: `@Composable fun PhotoBoothManagementScreen(viewModel: EventManagerViewModel, platformContext: PlatformContext, defaultLinkHours: Int, mailAvailable: Boolean, onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> Boolean)?, onBack: () -> Unit)`; `class PhotoBoothGalleryModel` (pure: `fun days(photos, zone): List<GalleryDay>` newest first, selection set with `toggle`, `clear`, `selectDay`, `canCreateLink` (1 to 20 selected), `purgeCount(cutoffMillis)`).

The screen is a full-screen composable with a back button (the caller shows it as a full-screen dialog). First it checks the organisation role: while checking, a progress indicator; without the role, a message that the gallery is not available on this device because its Google account is not an administrator of the organisation, and no listener is started.
- **Photos tab.** Thumbnails grouped by day, newest first, loaded lazily through `thumbBytes` with an in-memory cache of at most 200 thumbnails; a failed thumbnail shows a neutral tile. Tap opens the photo in large (`photoBytes`) with "Supprimer" and "Créer un lien". "Sélectionner" switches to multiple selection with a counter: "Supprimer" (confirmation with the count), "Créer un lien" (disabled above 20 with the reason). "Supprimer avant le…" opens the date picker, then a confirmation that states how many photos are concerned; zero photos gives a plain message. Deletions report how many failed, if any.
- **Link dialog.** Lifetime choice (default `defaultLinkHours`), then the QR code, the address with a copy button, the end time, and the e-mail field when `mailAvailable` and `onSendLink` is not null (the address is not kept anywhere). No download token anywhere.
- **Links tab.** Open links with their end time and photo count, each with "Fermer" and a confirmation; below, closed and expired links, greyed, until the server removes them.
- A "save to this device" button is added only if the code base already has a save-file helper that works on both platforms; otherwise it is left out and the report says so.
- Empty states for no photo and no link.

- [ ] **Step 1: Write the failing tests**: `photosAreGroupedByLocalDayNewestFirst`, `twentyOneSelectedPhotosCannotMakeALink`, `purgeCountsOnlyPhotosBeforeTheDate`, `selectingADayTogglesAllItsPhotos`.
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Implement** the model, the factories, the screen and its parts.
- [ ] **Step 4: Render check** with fake data (a fake storage that draws coloured tiles): both tabs, the selection mode, the purge confirmation, the link dialog, the "not available" message, the empty states; light and dark, 1280x800 and 400x860, French. Look at them and report. Delete the temporary test.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`.
- [ ] **Step 6: Commit** `PhotoBooth: the admin gallery and the list of links`.

---

### Task 10: Publishing from the computer knows the new server task (Track S)

**Files:**
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/setup/SetupRunner.kt`, `…/setup/GoogleOps.kt`, `setup-helper/noctulist-gcp.cjs` and its copy `shared/src/commonMain/composeResources/files/setup/noctulist-gcp.cjs`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/setup/SetupRunnerTest.kt`, the `HelperGoogleOps` test, `setup-helper/test/commands.test.cjs`

**Interfaces:**
- Consumes: Task 4's function name `photoBoothHourly`.
- Produces: `SERVER_FUNCTIONS` contains `"photoBoothHourly"`; `BILLED_APIS` contains `"cloudscheduler.googleapis.com"`; helper command `set-bucket-cors <projectId> <bucket> <origin,origin,…>`; `GoogleOps.setBucketCors(projectId: String, bucket: String, origins: List<String>): Boolean`.

Rules:
- A project whose server was published before this version now shows the server step as not done (the scheduled function is missing), which is how the admin learns to republish it.
- CORS: the helper reads the bucket's current `cors`, removes the entry whose origins equal ours, appends `{ origin: [...], method: ["GET", "HEAD"], responseHeader: ["Content-Type", "Content-Disposition", "Content-Length"], maxAgeSeconds: 3600 }` and writes it back with `PATCH https://storage.googleapis.com/storage/v1/b/{bucket}?fields=cors`; other entries are kept. Origins are validated (`^https://[a-z0-9.-]+$`) on both sides; the bucket name too.
- Origins: `https://<projectId>.web.app`, `https://<projectId>.firebaseapp.com`, plus the origin of the organisation's own site address when one is configured (find how the app builds the public site base for the QR code and reuse it).
- The runner sets CORS after a successful Storage rules deploy (photos step) and after a successful site deploy when the photos step is done. A CORS failure never fails the step: the page works without it (plain download links); the step log says it was skipped.

- [ ] **Step 1: Write the failing tests**: `SetupRunnerTest`: the server step is not ticked when `photoBoothHourly` is missing from the function list and ticked when all four are active; the photos step calls `setBucketCors` with the two default origins after the deploy; a CORS failure leaves the step done. Helper: `set-bucket-cors` merges with an existing foreign entry, replaces its own, rejects `http://` and a bucket with a slash.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.*"` and `node --test setup-helper/test/commands.test.cjs`; expected: failures.
- [ ] **Step 3: Implement**, keep the two helper copies identical.
- [ ] **Step 4: Run** both again (pass), then `:desktopApp:compileKotlinJvm`.
- [ ] **Step 5: Commit** `PhotoBooth: publishing installs the hourly task and lets the page download files`.

---

### Task 11: "Mise en service" and the last connections

Runs on `feature/photobooth` after Tracks B and S are merged into it.

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/admin/PhotoBoothServiceCheck.kt`, `…/ui/screens/photobooth/admin/PhotoBoothServicePanel.kt`
- Modify: the two settings screens (open the gallery dialog, pass the panel), `ui/viewmodel/EventManagerViewModel.kt`, strings in the 7 locales (anchor: after the last key Task 7 added)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/admin/PhotoBoothServiceCheckTest.kt`

**Interfaces:**
- Consumes: `PhotoBoothShareReadiness` (site marker and rules probe), `PhotoBoothAdminStorage.state(path)`, `PhotoBoothServerState` and `PortalServerStatus.photoBoothRunAt`, `PhotoBoothManagementScreen`, `PhotoBoothLinkMail`.
- Produces: `enum class ServiceItem { SITE, FIRESTORE_RULES, STORAGE_RULES, SERVER, MAIL }`, `enum class ServiceState { OK, TO_PUBLISH, LATE, NOT_INSTALLED, UNKNOWN }`, `class PhotoBoothServiceCheck(site: suspend () -> Boolean?, rules: suspend () -> Boolean?, storage: suspend () -> StorageObjectState, status: suspend () -> PortalServerStatus?, now: () -> Long)` with `suspend fun run(): Map<ServiceItem, ServiceState>`; `@Composable fun PhotoBoothServicePanel(states: Map<ServiceItem, ServiceState>?, onRefresh: () -> Unit)`.

Rules:
- Site: the page marker is found (OK), not found (TO_PUBLISH), no answer (UNKNOWN). Firestore rules: the stage 2 probe. Storage rules: the state of a file name that cannot exist (`orgs/{org}/photoBooth/` + 21 characters `0` + `.jpg`) read by an admin: `MISSING` means the rules are published (OK), `DENIED` means TO_PUBLISH, `FAILED` UNKNOWN. Server: `photoBoothRunAt` within the last 3 hours is OK, older is LATE, absent is NOT_INSTALLED (optional: the panel says the booth, the QR code and the gallery work without it; e-mail and automatic deletion do not). Mail: follows the `mail` flag (OK, NOT_INSTALLED, or UNKNOWN without a status).
- The panel lists the five items with their state and, for each one that is not OK, what to republish from the computer (the step's name in the publishing assistant). It runs when the page opens and on "Vérifier à nouveau". The storage check only runs for an organisation admin; otherwise that line reads UNKNOWN with the reason.
- The gallery row of the admin page opens `PhotoBoothManagementScreen` in a full-screen dialog on both platforms, with `defaultLinkHours` from the config and the mail sender of stage 2.

- [ ] **Step 1: Write the failing tests**: one per item and state (`aMissingProbeFileMeansTheStorageRulesArePublished`, `aDeniedProbeFileMeansTheyAreNot`, `aRunFourHoursAgoIsLate`, `noStatusMeansTheServerIsNotInstalled`, `aStatusWithMailFalseSaysMailIsNotSetUp`, `aSiteThatDoesNotAnswerIsUnknown`).
- [ ] **Step 2: Run** them; expected: compilation fails.
- [ ] **Step 3: Implement** the check, the panel and the connections.
- [ ] **Step 4: Render check**: the admin page with the panel in three situations (all OK, nothing published, server late), light and dark, French. Report and delete the temporary test.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.*"`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`.
- [ ] **Step 6: Commit** `PhotoBooth: the admin sees what is published and what is not`.

---

### Task 12: Stage check

**Files:** none, except fixes for what the check finds.

- [ ] **Step 1:** `./gradlew :shared:desktopTest` (whole suite): all pass. Restore the two dylibs.
- [ ] **Step 2:** `cd firebase/tests && npm test`: rules, functions and site tests all pass.
- [ ] **Step 3:** `node --test setup-helper/test/commands.test.cjs` and `npm test` in `webform/functions`: pass.
- [ ] **Step 4:** Builds, one per call: `:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`, `:app:assembleDebug`.
- [ ] **Step 5:** Search the stage's diff for `getDownloadURL`, `downloadUrl`, `token=` in app and page code (none may be used to read a photo), for log calls that print an id or an address, and check that the two rules files and the two copies of `lib/index.js` and of the helper are byte-identical with their twins and that the rules version is still 24.
- [ ] **Step 6:** Write the owner's notes in French in the report file: what to republish and in which order, what to check on the tablet and on the computer for stage 3 (lock after relaunch, look change live, logo and caption, public choice, gallery, purge, close and recreate a link, the panel), the known limits (a token minted while a link is open lives until the next hourly run; without the server no token is ever removed; a dark logo on a black strip), and where each choice made during the stage is recorded.
- [ ] **Step 7:** No commit unless a fix was needed.
