# PhotoBooth, Stage 2 (sharing) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A group selects photos in the session gallery, taps "Récupérer", and gets a QR code to a web page where those photos can be downloaded until the link's announced end. Optionally the link is sent by e-mail. Nobody can find the photos by guessing or crawling.

**Architecture:** The booth device (a signed-in team member) writes one Firestore document per photo, uploads the photo and its thumbnail to Firebase Storage with the end of public reading in the file's own metadata, then writes one link document. Rules do all the protection: Storage serves a file without an account only while its `openUntil` is in the future; the link document can be fetched by id while open and never listed; both new collections are taken out of the general member rule. A static page `/b/{orgId}/{linkId}` reads the link document and shows the photos by their plain Storage address. No server code changes in this stage.

**Tech Stack:** Kotlin Multiplatform (Android + desktop JVM; `java.io`, `java.net`, `java.time` are usable in `commonMain`), Compose Multiplatform, GitLive Firestore through `FirestoreGateway`, Firebase Storage (Android SDK, REST on desktop), static web site in `webform/` (ES modules, Firebase JS SDK 10.14.1 from gstatic, no build step), rules tests with `@firebase/rules-unit-testing` in `firebase/tests`.

**Spec:** `docs/superpowers/specs/2026-12-05-photobooth-design.md`, sections 5 (screen 5 and the rules of the flow), 7, 12, 13, and section 14 step 2. Stage 1 plan: `2026-12-05-photobooth-1-booth.md`. Stage 3 (admin, server) gets `2026-12-05-photobooth-3-admin.md`.

## Global Constraints

- Worktree `.claude/worktrees/photobooth`, branch `feature/photobooth`. Use `/usr/bin/git`.
- Gradle needs `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`. Never run `./gradlew --stop`. One Gradle task per call. Tests: `./gradlew :shared:desktopTest --tests "<pattern>"`. Compiles: `:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`. An "Internal error in file lowering ... should not be called" on the Android compile that survives a rerun means an `expect` without an Android `actual`.
- After any Gradle test run: `git checkout -- shared/src/desktopMain/resources/CameraAuthorizationEngine.dylib shared/src/desktopMain/resources/LocalAuthenticationEngine.dylib`.
- Never commit `.DS_Store`, `.claude/`, `guides/`, `.superpowers/`, `node_modules`, `firebase/tests/firebase.json`. No `Co-Authored-By`, Claude or AI attribution in commits.
- Nothing is deployed, published or pushed. No `firebase deploy`, no call to a real Firebase project. Everything is tested against the local emulators (`firebase/tests`, project `demo-noctulist`) or with fakes.
- Rules tests: `cd firebase/tests && npm run test:rules` (auth, firestore, storage emulators; Java 21 picked by `emulators.sh`). Site tests: `npm run test:site`. If `firebase/tests/node_modules` is missing in the worktree, run `npm ci` there once (never commit it).
- The Firestore rules exist in two copies that must stay byte-identical: `firebase/firestore.rules` and `shared/src/commonMain/composeResources/files/firestore.rules`. Same for `firebase/storage.rules` and `shared/src/commonMain/composeResources/files/storage.rules`. The site in `webform/` is copied into the app's resources by the Gradle task `syncWebFormResources`; every site file must be listed in `GuestFormSiteBundle.files` (`shared/src/commonMain/kotlin/com/eventmanager/app/ui/guestform/GuestFormSiteBundle.kt`), or `GuestFormSiteBundleTest` fails.
- Every new app string goes in all 7 locale files (`values`, `values-fr`, `values-es`, `values-hi`, `values-la`, `values-zh-rCN`, `values-zh-rTW`). Web page strings exist in de, en, es, fr, it. No em dash in any UI text, no filler phrasing, no subtitle that only repeats its title. French puts a no-break space before `?`, `:` and `!`.
- Existing spaces, existing web pages and devices on the released app (3.4.1, rules 23) must behave exactly as before. Rules 24 must not refuse any write or read that 3.4.1 does today.
- Values from the spec: link lifetime 24 hours in this stage (a setting in stage 3); rules cap at 31 days; 30 photos per session; 20 photos per link; 3 e-mails per session; photo id 21 characters; the public gets the same neutral message for a link that is expired, closed or unknown.
- The app and the page never request, store or show a token address (`getDownloadURL`, `downloadTokens`, `token=`). Photos are addressed as `https://firebasestorage.googleapis.com/v0/b/{bucket}/o/{url-encoded path}?alt=media`.
- No photo path, file name, photo id, link id or e-mail address in any log line.
- Package for the new logic: `com.eventmanager.app.photobooth.share` in `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/share/`. Tests mirror it under `shared/src/commonTest/kotlin/`.
- Strict TDD: write the failing test, run it, see it fail for the right reason, then write the code. Say in the report which tests were seen failing.

## Decisions taken while planning (binding for every task)

1. **Upload ids.** A photo gets a fresh 21-character upload id (`NanoIdGenerator.generatePhotoBoothPhotoId()`) each time an upload of it starts. It is not the session photo's id. A photo whose upload failed midway is retried under a new id, so a retry never needs to overwrite or update anything. The session remembers `session photo id -> upload id` only once document, thumbnail and photo are all in place.
2. **Order per photo:** Firestore document `photoBoothPhotos/{uploadId}`, then thumbnail, then photo. The Storage rules refuse a file whose document does not exist, so nothing sits in Storage that the admin gallery (stage 3) cannot see.
3. **One end time per session.** The first "Récupérer" of a session fixes `expiresAtMillis = now + 24 h`; later links of the same session reuse it, so every file of the session carries the same `openUntil` and a member never needs to update metadata.
4. **Tokens.** Firebase gives no way for a client to revoke a download token, and anyone allowed to read a file can mint one. The app never does. The residual (someone holding a valid link keeps access to those same photos, as if they had saved them) is accepted for this stage and written down for the owner; stage 3's scheduled function strips tokens with the Admin SDK. The spec's "Si l'envoi en crée un, il est retiré" moves to stage 3.
5. **No `robots.txt` rule for `/b/`.** A `Disallow` would stop crawlers from ever seeing `noindex`, and a crawler that learns a blocked address may list the bare address, which here is the secret. The page is served with `X-Robots-Tag: noindex, nofollow` and carries the meta tag; no `robots.txt` is added. This departs from the letter of spec 7.3 for its purpose.
6. **Downloads on the web page** work without bucket CORS: the photo is an attachment (`Content-Disposition`), so a plain link downloads it, and a long press on the image saves it to the photo library on phones. When the bucket allows cross-origin `fetch`, the page uses the share sheet with the file instead. Configuring bucket CORS belongs to stage 3 ("Mise en service").
7. **E-mail field** shows when `orgs/{orgId}/portalServer/status` exists (the server has run at least once). Stage 3's scheduled function makes this exact.
8. **Linux desktop** writes every document through the REST codec, which adds a `json` string field. The new rules therefore accept an optional `json` string key next to the fixed keys.

## Review Focus

1. No network, or the network drops halfway through an upload: a clear message with "Réessayer", the session and its photos intact, nothing half-published reachable by a link (Task 6 tests `aFailedUploadLeavesNoLinkAndCanBeRetried`, `aRetryUsesNewIdsAndSkipsWhatIsDone`).
2. The session ends (inactivity, exit, space turned off) while an upload runs or while the QR code is shown: the upload stops, the QR code disappears, the next group sees nothing of it (Task 9 tests `endingTheSessionDuringAnUploadShowsNoLink`, `theNextSessionStartsWithoutAnyShareState`).
3. The organisation has not republished the site or the rules: the booth says so before shooting, "Récupérer" is unavailable, and no document is left in a collection that members can still read (Task 7 tests, Task 9 test `recoverIsUnavailableWhenSharingIsNotPublished`).
4. A stranger with a photo's exact address after `openUntil`, a member trying to read or list links and photo documents, anyone trying to list the Storage folder: all refused (Tasks 3 and 4 emulator tests).
5. The device is not signed in with a team account, or the link is opened after it expired, was closed, never existed, or with a malformed address: one neutral message, no difference between the cases (Task 8 tests, Task 6 test `notSignedInIsReportedBeforeAnyWrite`).

---

### Task 1: Leftovers from stage 1

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothSessionHolder.kt`, `.../photobooth/SleepAwareClock.kt` (if needed), `.../ui/screens/photobooth/PhotoBoothCaptureScreen.kt` (camera status block), `.../ui/screens/photobooth/PhotoBoothCountdownOverlay.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothSessionHolderTest.kt` (or the file that holds `theLoopStaysQuietWithoutPhotosAndTicksWithThem`)

**What:**
1. A clock jump of more than 30 s between two readings ends the session even while `busy` (countdown or developing): a device put to sleep mid-countdown must not wake with the previous group's photos. Constant `SLEEP_JUMP_MS = 30_000L` in the holder. A jump below it while busy changes nothing.
2. On a phone-sized preview (width below 360 dp) the camera status block (icon and sentence for DENIED / UNAVAILABLE) starts below the camera name chip and uses a smaller text style; tablet and desktop renders unchanged.
3. In landscape on a short screen (height below 480 dp) the countdown ring is capped at 96 dp so it stays clear of the faces; other sizes unchanged.
4. `theLoopStaysQuietWithoutPhotosAndTicksWithThem` waits until the tick count reaches its target with a 5 s limit instead of sleeping 300 ms.

- [ ] **Step 1:** Tests first: `aLongSleepDuringACountdownEndsTheSession` (photos in the session, `setBusy(true)`, both clocks jump 10 minutes, `checkInactivity()`: session empty, files gone), `aShortPauseDuringACountdownKeepsTheSession` (jump 5 s while busy: photos kept), and the loop test rewritten. Run, see the first fail.
- [ ] **Step 2:** Implement 1 and 4. Run the holder tests and the whole `com.eventmanager.app.ui.screens.photobooth.*` and `com.eventmanager.app.photobooth.*` packages.
- [ ] **Step 3:** Implement 2 and 3. Re-render with the existing offscreen helper used by the booth screen tests: camera-denied and countdown, phone portrait (400x800), phone landscape (800x400), tablet landscape (1280x800), into `/private/tmp/claude-503/s/857175782817/scratchpad/photobooth-stage2/task1/`. Look at them.
- [ ] **Step 4:** Commit: `PhotoBooth: a device asleep during a countdown also ends the session, phone screens tidied`.

### Task 2: Share model, ids and addresses

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothShareModel.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothSession.kt` (`SessionPhoto` gains `val look: String = ""`), the place in `PhotoBoothFlow.kt` that builds a `SessionPhoto` (pass the encoded look), `shared/src/commonMain/kotlin/com/eventmanager/app/data/utils/NanoIdGenerator.kt`, `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/SettingsManager.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothShareModelTest.kt`

**Interfaces (produces):**
```kotlin
object PhotoBoothShare {
    const val PHOTOS_COLLECTION = "photoBoothPhotos"
    const val LINKS_COLLECTION = "photoBoothLinks"
    const val STORAGE_FOLDER = "photoBooth"
    const val LINK_LIFETIME_MS = 24L * 60 * 60 * 1000
    const val MAX_LIFETIME_MS = 31L * 24 * 60 * 60 * 1000
    const val MAX_PHOTOS_PER_LINK = 20
    const val MAX_EMAILS_PER_SESSION = 3
    fun photoPath(orgId: String, uploadId: String): String   // "orgs/$orgId/photoBooth/$uploadId.jpg"
    fun thumbPath(orgId: String, uploadId: String): String   // "orgs/$orgId/photoBooth/${uploadId}_t.jpg"
    fun downloadName(takenAtMillis: Long, index: Int, zone: ZoneId): String // "photobooth-20261206-2341-1.jpg"
}
data class PhotoBoothPhotoDoc(val takenAtMillis: Long, val mode: String, val look: String, val width: Int, val height: Int,
    val sizeBytes: Long, val openUntil: Long, val createdAtMillis: Long) { fun toFirestoreMap(): Map<String, Any?> }
data class PhotoBoothLinkPhoto(val id: String, val width: Int, val height: Int)
data class PhotoBoothLinkDoc(val createdAtMillis: Long, val expiresAtMillis: Long, val bucket: String, val orgName: String,
    val photos: List<PhotoBoothLinkPhoto>) { fun toFirestoreMap(): Map<String, Any?> }
```
- Firestore shapes (exact keys). Photo: `schema` = 1, `takenAtMillis`, `mode`, `look`, `width`, `height`, `sizeBytes`, `openUntil`, `createdAtMillis`. Link: `schema` = 1, `status` = `"OPEN"`, `createdAtMillis`, `expiresAtMillis`, `bucket`, `orgName` (trimmed, at most 80 characters), `photos` = list of maps `{id, w, h}`. Every millisecond and size value goes through `firestoreMillis(...)` (`FirestoreWriteHelpers.kt`), so the rules see numbers; `width`, `height`, `w`, `h`, `schema` are written as `Long`.
- `NanoIdGenerator.generatePhotoBoothLinkId(): String`: 24 characters, letters and digits only (same generator as `generateGuestFormId()`).
- `SettingsManager.photoBoothLinkUrl(orgId: String, linkId: String): String`: `"${resolveGuestFormBaseUrl()}/b/$orgId/$linkId"`, empty when the base is empty (same pattern as `profilePhotoRequestUrl`).
- `SessionPhoto.look`: `PhotoBoothAppearance` encoded string of the look the photo was taken with (`currentPhotoBoothLook()`'s appearance in stage 1).

- [ ] **Step 1:** Tests: `photoAndThumbPaths`, `downloadNameUsesLocalTime`, `photoDocMapHasExactlyTheRuleKeys` (key set equality and number types), `linkDocMapHasExactlyTheRuleKeys` (status OPEN, photos as `{id,w,h}`, orgName trimmed and cut to 80), `linkIdIs24LettersOrDigits`, `linkUrlIsBuiltOnTheSiteAddress`. Run, see them fail.
- [ ] **Step 2:** Implement. Run the tests, then the stage 1 packages (the new `SessionPhoto` parameter has a default).
- [ ] **Step 3:** Commit: `PhotoBooth: the shape of shared photos and links`.

### Task 3: Firestore rules 24

**Files:**
- Modify: `firebase/firestore.rules` and its copy `shared/src/commonMain/composeResources/files/firestore.rules`; `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/FirestorePermissionErrors.kt` (`NOCTULIST_FIRESTORE_RULES_VERSION = 24`); `shared/src/commonTest/kotlin/com/eventmanager/app/data/remote/FirestoreCodecAndRulesShapeTest.kt`
- Create: `firebase/tests/rules/photobooth.test.mjs`

**Rules (header comment becomes `NOCTULIST_RULES_VERSION = 24`):**
- In `match /orgs/{orgId}/{document=**}`: `allow read` and `allow write` both gain `&& document[0] != 'photoBoothPhotos' && document[0] != 'photoBoothLinks'`. Nothing else in that rule changes.
- `match /orgs/{orgId}/photoBoothPhotos/{photoId}`: `allow create` if `isMember(orgId)`, `photoId.matches('^[A-Za-z0-9_-]{21}$')`, keys `hasOnly` the nine keys of Task 2 plus `json`, `hasAll` the nine, `schema == 1`, the six numeric fields `is number`, `mode` and `look` strings of at most 64 and 200 characters, `openUntil > request.time.toMillis()` and `<= request.time.toMillis() + 31 days`, optional `json is string`. `allow get, list, update, delete` if `isOrgAdmin(orgId)`.
- `match /orgs/{orgId}/photoBoothLinks/{linkId}`: `allow get` if `resource.data.status == 'OPEN' && request.time.toMillis() < asMillis(resource.data.expiresAtMillis)` (public, a targeted get only). `allow create` if `isMember(orgId)`, `linkId.matches('^[A-Za-z0-9]{24}$')`, keys `hasOnly` the seven keys plus `json`, `hasAll` the seven, `schema == 1`, `status == 'OPEN'`, `expiresAtMillis` a number in `(now, now + 31 days]`, `createdAtMillis is number`, `bucket` and `orgName` strings of at most 200 and 80 characters, `photos is list` with size 1 to 20, optional `json is string`. `allow get, list, update, delete` if `isOrgAdmin(orgId)`.

**Emulator tests** (`photobooth.test.mjs`, same helpers and seeding as `rules/cloakroom.test.mjs` and `rules/portal.test.mjs`: `staff(uid)`, `anon()`, `seed(fn)`, members `admin1` role admin and `staff1` role member, an outsider signed in but not a member):
- photos: member creates a valid document; member cannot get, list, update or delete it; admin can get, list, update, delete; outsider and anonymous can do nothing; refused creates: wrong id length, an extra key, a missing key, `openUntil` in the past, `openUntil` 32 days ahead, `schema` 2; a document with the extra `json` string is accepted.
- links: member creates a valid link; anonymous `getDoc` succeeds while open; fails once `expiresAtMillis` is in the past (seed it with rules disabled), when `status` is `CLOSED`, and for an unknown id; anonymous and member `getDocs` on the collection fail; member cannot get an existing link by id unless it is open (the public rule applies to everyone), cannot update or delete; admin can list, update to `CLOSED`, delete; refused creates: 21 photos, empty photos, `status` `CLOSED`, id of 23 characters, id with `-`, expiry 32 days ahead.
- regression: a member can still read and write `orgs/{orgId}/guests/x` and read `orgs/{orgId}/institutionSettings/x` exactly as in rules 23 (two assertions), and `collectionGroup` is not used by this file.

- [ ] **Step 1:** Write `photobooth.test.mjs`. Run `npm run test:rules`: the new file fails (rules 23 let members read both collections), the eight existing files pass.
- [ ] **Step 2:** Edit `firebase/firestore.rules`, copy it over the resources copy (`cmp` must report no difference), bump the Kotlin constant, update `FirestoreCodecAndRulesShapeTest` (version string; add assertions that the general rule contains both new exclusions on read and on write, and that the two copies of the rules are identical).
- [ ] **Step 3:** `npm run test:rules` all green. `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.remote.FirestoreCodecAndRulesShapeTest"` green.
- [ ] **Step 4:** Commit: `PhotoBooth: Firestore rules 24, shared photos and links closed to members`.

### Task 4: Storage rules for the photo folder

**Files:**
- Modify: `firebase/storage.rules` and its copy `shared/src/commonMain/composeResources/files/storage.rules`; `FirestoreCodecAndRulesShapeTest.kt` (the two Storage copies are identical; the existing shape assertions still hold)
- Modify: `firebase/tests/rules/photobooth.test.mjs` (a `describe("storage")` block)

**Rules:** add `function isOrgAdmin(orgId)` (`isSignedIn() && firestore.get(memberPath(orgId)).data.role == 'admin'`) and
```
match /orgs/{orgId}/photoBooth/{fileName} {
  // Anyone, without an account, while the file's own end time has not passed. Get only: never list.
  allow get: if resource != null && 'openUntil' in resource.metadata
    && request.time.toMillis() < asMillis(resource.metadata.openUntil);
  allow get: if isOrgAdmin(orgId);
  allow create: if isMember(orgId)
    && fileName.matches('^[A-Za-z0-9_-]{21}(_t)?[.]jpg$')
    && firestore.exists(/databases/(default)/documents/orgs/$(orgId)/photoBoothPhotos/$(fileName[0:21]))
    && request.resource.size < 12 * 1024 * 1024
    && request.resource.contentType.matches('image/jpeg')
    && 'openUntil' in request.resource.metadata
    && request.resource.metadata.openUntil.matches('^[0-9]{13}$')
    && asMillis(request.resource.metadata.openUntil) > request.time.toMillis()
    && asMillis(request.resource.metadata.openUntil) <= request.time.toMillis() + 31 * 24 * 60 * 60 * 1000;
  // Metadata only (closing a link sets openUntil to "0"): the content must not change.
  allow update: if isOrgAdmin(orgId) && request.resource.md5Hash == resource.md5Hash && request.resource.size == resource.size;
  allow delete: if isOrgAdmin(orgId);
}
```
If the emulator refuses a construct above (string slicing, `md5Hash` on a metadata update, two Firestore reads), keep the behaviour and change the expression; say what changed in the report. Storage rules read at most two Firestore documents per evaluation: `create` reads the member and the photo document, nothing more.

**Emulator tests** (same file; `uploadBytes`, `getBytes`, `getMetadata`, `updateMetadata`, `listAll`, `deleteObject` from `firebase/storage`; a 21-character id; the photo document seeded with rules disabled where the test is not about it):
- member uploads `{id}.jpg` and `{id}_t.jpg` with `contentType: image/jpeg` and `customMetadata.openUntil` one hour ahead: succeeds.
- refused uploads: no photo document; anonymous; outsider; name of 20 characters; name `{id}.png`; `contentType: image/png`; no `openUntil`; `openUntil` in the past; 32 days ahead; `openUntil` not 13 digits; a second upload to the same name by the member (an update).
- anonymous `getBytes` succeeds while `openUntil` is ahead; fails when the file was seeded with `openUntil` in the past, with `openUntil` `"0"`, and with no `openUntil`; anonymous `listAll` on the folder fails; member `listAll` fails; member `getBytes` of an expired file fails.
- admin: `getBytes` of an expired file succeeds; `updateMetadata` to `openUntil: "0"` succeeds and the anonymous read then fails; `deleteObject` succeeds; member `deleteObject` and `updateMetadata` fail.

- [ ] **Step 1:** Write the storage tests. Run `npm run test:rules`: they fail (no rule for the path).
- [ ] **Step 2:** Edit both copies of `storage.rules` (identical). Run again until green; the eight older files still pass.
- [ ] **Step 3:** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.remote.FirestoreCodecAndRulesShapeTest"`.
- [ ] **Step 4:** Commit: `PhotoBooth: Storage rules, a shared photo is readable without an account only until its end time`.

### Task 5: Uploading a photo with its end time

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/FirebaseStorageData.kt`, `shared/src/androidMain/kotlin/com/eventmanager/app/data/remote/FirebaseStorageData.android.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/data/remote/FirebaseStorageData.desktop.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothStorage.kt`, `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/StorageMultipartBody.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/remote/StorageMultipartBodyTest.kt`, `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothStorageTest.kt`

**Interfaces (produces):**
```kotlin
// FirebaseStorageData.kt
enum class StoragePutResult { OK, DENIED, FAILED }
internal expect suspend fun firebaseStoragePutJpegWithMetadata(
    bucket: String, path: String, jpegBytes: ByteArray,
    customMetadata: Map<String, String>, contentDisposition: String?,
    platformContext: PlatformContext?,
): StoragePutResult

// StorageMultipartBody.kt (pure, used by the desktop actual)
class StorageMultipartBody(val contentType: String, val bytes: ByteArray)
fun storageMultipartBody(objectName: String, jpegBytes: ByteArray, customMetadata: Map<String, String>,
    contentDisposition: String?, boundary: String): StorageMultipartBody

// PhotoBoothStorage.kt
interface PhotoBoothStorage {
    /** Uploads one file; returns the bucket that took it, or the failure. Never throws. */
    suspend fun put(path: String, jpegBytes: ByteArray, openUntilMillis: Long, downloadName: String?): PhotoBoothPutOutcome
}
sealed interface PhotoBoothPutOutcome { data class Stored(val bucket: String) : PhotoBoothPutOutcome; data object Denied : PhotoBoothPutOutcome; data object Failed : PhotoBoothPutOutcome; data object Paused : PhotoBoothPutOutcome }
class FirebasePhotoBoothStorage(platformContext: PlatformContext?, settingsManager: SettingsManager?,
    put: suspend (bucket: String, path: String, bytes: ByteArray, meta: Map<String, String>, disposition: String?) -> StoragePutResult = ...) : PhotoBoothStorage
```
- Android actual: `StorageMetadata.Builder().setContentType("image/jpeg")`, `setCustomMetadata(k, v)` for each entry, `setContentDisposition(...)` when given, `ref.putBytes(bytes, metadata)`, on `Dispatchers.IO`. It never calls `downloadUrl`. A `StorageException` with code `ERROR_NOT_AUTHORIZED` gives `DENIED`.
- Desktop actual: `POST https://firebasestorage.googleapis.com/v0/b/{bucket}/o?name={url-encoded path}` with headers `X-Goog-Upload-Protocol: multipart`, `Content-Type: multipart/related; boundary=...`, `Authorization: Firebase {idToken}` (same token source as the existing desktop upload), body from `storageMultipartBody`: first part `application/json; charset=utf-8` holding `{"name": path, "contentType": "image/jpeg", "contentDisposition": ..., "metadata": {...}}`, second part `image/jpeg` with the bytes. HTTP 401/403 gives `DENIED`, other failures `FAILED`. The response body is not parsed for tokens and no token address is built. Honour the emulator host the existing desktop code honours, if it has one.
- `FirebasePhotoBoothStorage.put`: returns `Paused` when `RequiredUpdateLock.isEngaged`; tries `firebaseStorageBucketCandidates(storedBucket, projectId)` in order, stops at the first `OK` (returns `Stored(bucket)`) or at the first `DENIED` (a rules refusal is the same on every bucket name that exists; do not try further once a bucket answered with a refusal); custom metadata is exactly `{"openUntil": openUntilMillis.toString()}`; disposition is `attachment; filename="<downloadName>"` when a name is given, none for thumbnails.

- [ ] **Step 1:** Tests: `multipartBodyCarriesMetadataThenBytes` (parse the produced bytes: boundary lines, JSON part with name, contentType, contentDisposition, metadata.openUntil, binary part equal to the input, closing boundary), `multipartBodyOmitsDispositionForThumbnails`, `putSendsOpenUntilAndAttachmentName`, `putStopsAtTheFirstBucketThatAccepts`, `putReportsARefusalWithoutTryingFurther`, `putIsPausedByTheUpdateLock`. Run, see them fail.
- [ ] **Step 2:** Implement common code and both actuals. Run the tests, then `:shared:compileKotlinDesktop` and `:shared:compileDebugKotlinAndroid`.
- [ ] **Step 3:** Check the desktop request against the Storage emulator: start `./emulators.sh emulators:exec --only auth,firestore,storage "<a small node script>"` that seeds a member and a photo document, then replays with `curl` or `fetch` the exact request the Kotlin code builds (dump the body from a throwaway test to a file), and reads the object's metadata back with the Admin SDK: `contentType`, `contentDisposition`, `metadata.openUntil` are as sent. If the emulator cannot be driven this way within reason, say so and what was tried. Nothing from this step is committed.
- [ ] **Step 4:** Commit: `PhotoBooth: upload a photo with its end time and attachment name`.

### Task 6: The sharing sequence

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothSharer.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothSession.kt` (share state, wiped by `end()`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothSharerTest.kt`, additions to the session tests

**Interfaces (produces):**
```kotlin
// PhotoBoothSession
val uploadedIds: Map<String, String> get()            // session photo id -> upload id, complete uploads only
var shareExpiresAtMillis: Long?                       // fixed by the first share of the session
fun markUploaded(sessionPhotoId: String, uploadId: String, epoch: Int): Boolean   // refused when the epoch is stale
// both cleared by end()

enum class ShareFailure { NOT_SIGNED_IN, OFFLINE, DENIED, UPDATE_REQUIRED, TOO_MANY, NOTHING_SELECTED }
sealed interface ShareOutcome {
    data class Ready(val linkId: String, val url: String, val expiresAtMillis: Long, val photoCount: Int) : ShareOutcome
    data class Failed(val reason: ShareFailure) : ShareOutcome
}
class PhotoBoothSharer(
    private val gateway: FirestoreGateway,
    private val storage: PhotoBoothStorage,
    private val orgId: () -> String,
    private val isSignedIn: () -> Boolean,
    private val orgName: () -> String,
    private val linkUrl: (orgId: String, linkId: String) -> String,
    private val now: () -> Long = System::currentTimeMillis,
    private val newPhotoId: () -> String = NanoIdGenerator::generatePhotoBoothPhotoId,
    private val newLinkId: () -> String = NanoIdGenerator::generatePhotoBoothLinkId,
    private val readBytes: (File) -> ByteArray = { it.readBytes() },
) {
    /** [onProgress] gets (files done, files in total); two files per photo that still has to go up. */
    suspend fun share(session: PhotoBoothSession, epoch: Int, onProgress: (Int, Int) -> Unit): ShareOutcome
}
```
- Sequence: selected photos in gallery order; refuse `NOTHING_SELECTED` and `TOO_MANY` (over 20) and `NOT_SIGNED_IN` (not signed in or blank org id) before any write; fix `session.shareExpiresAtMillis` if unset; for each selected photo not in `uploadedIds`: new upload id, `gateway.setPlainDocument(org, "photoBoothPhotos", uploadId, doc.toFirestoreMap(), merge = false)`, `storage.put(thumbPath, ..., downloadName = null)`, `storage.put(photoPath, ..., downloadName = PhotoBoothShare.downloadName(...))`, `session.markUploaded(...)`; then `gateway.setPlainDocument(org, "photoBoothLinks", newLinkId(), link.toFirestoreMap(), merge = false)` with the photos in gallery order and the bucket the files went to; return `Ready`.
- Failures: `isFirestorePermissionDenied(e)` or `PhotoBoothPutOutcome.Denied` gives `DENIED`; `Paused` or a `RequiredUpdateLock` refusal gives `UPDATE_REQUIRED`; anything else gives `OFFLINE`. The sequence stops at the first failure; photos already complete stay in `uploadedIds`; the failed photo will get a new id next time. `CancellationException` is rethrown. If `markUploaded` is refused (the session ended meanwhile) the sequence stops and returns `Failed(OFFLINE)` without writing a link.
- A session whose `epoch` no longer matches when the link is about to be written writes no link.

- [ ] **Step 1:** Tests with an in-memory gateway (pattern of `ct:email/SiteMailOutboxTest.kt`) and a fake `PhotoBoothStorage`: `sharesSelectedPhotosInOrderAndReturnsTheLink` (documents, two files per photo with `openUntil` equal to the link's expiry, link fields, URL), `aFailedUploadLeavesNoLinkAndCanBeRetried`, `aRetryUsesNewIdsAndSkipsWhatIsDone`, `aSecondLinkOfTheSessionReusesUploadsAndTheEndTime`, `refusesMoreThanTwentyPhotos`, `nothingSelectedIsRefused`, `notSignedInIsReportedBeforeAnyWrite`, `aRulesRefusalIsReportedAsDenied`, `progressCountsTwoFilesPerPhoto`, `aSessionEndedMeanwhileGetsNoLink`, `endClearsTheShareState`. Run, see them fail.
- [ ] **Step 2:** Implement. Run the tests and the stage 1 packages.
- [ ] **Step 3:** Commit: `PhotoBooth: send the selected photos and create their link`.

### Task 7: Is sharing in service

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothShareReadiness.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/SettingsManager.kt` (device-local `getPhotoBoothShareReadyVersion(): Int` / `setPhotoBoothShareReadyVersion(Int)`, default 0, not synced)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothShareReadinessTest.kt`

**Interfaces (produces):**
```kotlin
enum class ShareReadiness { READY, NOT_PUBLISHED, NOT_SIGNED_IN, UNKNOWN }
class PhotoBoothShareReadiness(
    private val gateway: FirestoreGateway,
    private val orgId: () -> String,
    private val isSignedIn: () -> Boolean,
    private val siteBase: () -> String,
    private val fetchText: suspend (url: String) -> String?,       // null on any network failure or non-200
    private val readyVersion: () -> Int, private val saveReadyVersion: (Int) -> Unit,
    private val newProbeId: () -> String = NanoIdGenerator::generatePhotoBoothLinkId,
) { suspend fun check(): ShareReadiness
    companion object { const val SITE_MARKER = "noctulist-photobooth-page 1"; const val PAGE = "/photobooth.html" } }
```
- `check()`: not signed in or blank org gives `NOT_SIGNED_IN`. If `readyVersion() == NOCTULIST_FIRESTORE_RULES_VERSION` return `READY` without any network call. Site: `fetchText(siteBase() + "/photobooth.html")`; null gives `UNKNOWN`; text without `SITE_MARKER` gives `NOT_PUBLISHED`. Rules probe: `gateway.setPlainDocument(org, "photoBoothLinks", probeId, mapOf("probe" to true), merge = false)`: refused with `isFirestorePermissionDenied` means rules 24 are live (the probe is not a valid link) and the answer is `READY`, saved with `saveReadyVersion(24)`; accepted means rules 23 (the general rule took it): delete the probe document, answer `NOT_PUBLISHED`; any other failure gives `UNKNOWN`. Nothing is saved for any answer but `READY`.
- A default `fetchText` built on `java.net.HttpURLConnection` (5 s timeouts, `Dispatchers.IO`, GET, at most 64 KB read) lives next to the class.

- [ ] **Step 1:** Tests: `readyWhenThePageIsThereAndTheProbeIsRefused` (and the version is saved), `aSavedVersionSkipsTheNetwork`, `notPublishedWhenThePageIsMissingOrOld`, `notPublishedWhenTheOldRulesTakeTheProbeAndTheProbeIsRemoved`, `unknownWithoutNetwork`, `notSignedIn`. Run, see them fail.
- [ ] **Step 2:** Implement. Run the tests.
- [ ] **Step 3:** Commit: `PhotoBooth: know before shooting whether sharing is in service`.

### Task 8: The download page

**Files:**
- Create: `webform/photobooth.html`, `webform/photobooth.js`, `webform/photobooth-common.js`, `webform/photobooth-i18n.js`, `firebase/tests/site-unit/photobooth.test.mjs`
- Modify: `webform/firebase.json`, `shared/src/commonMain/kotlin/com/eventmanager/app/ui/guestform/GuestFormSiteBundle.kt`, `webform/styles.css` (only additions scoped to the new page; or a new `webform/photobooth.css`, then list it in the bundle)
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/setup/GuestFormSiteBundleTest.kt` (existing, must stay green)

**Page** (model: `webform/photo.html` + `photo.js` + `photo-i18n.js`; same topbar with theme toggle and language select, `theme.js`, `theme.css`, `topo.js`, Nunito, cache-busting `?v=`):
- `photobooth.html` contains the comment `<!-- noctulist-photobooth-page 1 -->` and `<meta name="robots" content="noindex, nofollow">`. Sections `#state-loading`, `#state-closed`, `#gallery`.
- Route: `parseOrgPath("b")` from `firebase-env.js`. A malformed address shows `#state-closed`.
- `photobooth.js`: `initializeApp(await loadConfig())`, emulators when local, `getDoc(doc(db, "orgs", orgId, "photoBoothLinks", linkId))`; any error, a missing document, `status != "OPEN"` or an end time in the past show the same `#state-closed` card, with one neutral sentence and no detail. Otherwise: the organisation name, "Disponible jusqu'au {date et heure}" in the visitor's locale, the line that the association keeps retrieved photos, a responsive grid of thumbnails (`{id}_t.jpg`, `width`/`height` attributes from the link so nothing jumps, `loading="lazy"`), each opening the photo in a simple full-screen view with a "Télécharger" action; a "Tout télécharger" action; on touch devices a hint that a long press on a photo saves it to the photo library. An image that fails to load is replaced by a neutral placeholder; if the first image fails, the page falls back to `#state-closed`.
- Download of one photo: try `fetch(url)` to a `File`; if that works and `navigator.canShare({files})`, `navigator.share({files})`; if it works without share support, save through a blob link; if `fetch` is refused (no CORS on the bucket), navigate a hidden link to the photo's address (it is an attachment). "Tout télécharger": share all files in one sheet when possible, otherwise start the downloads one after the other with a short pause.
- No `getDownloadURL`, no `firebase-storage` SDK import: addresses are built by `photoUrl`.
- `photobooth-common.js` (no side effects, unit-tested): `photoUrl(bucket, orgId, id, thumb)`, `linkState(data, nowMillis)` returning `"open"` or `"closed"` (accepts number or digit-string millis, requires a non-empty `photos` list and a `bucket`), `cleanPhotos(data)` (keeps entries whose id matches `^[A-Za-z0-9_-]{21}$` and whose `w`, `h` are positive numbers, at most 20), `formatUntil(millis, lang)`.
- `photobooth-i18n.js`: de, en, es, fr, it; same storage key and mechanics as `photo-i18n.js`.
- `webform/firebase.json`: rewrite `{"source": "/b/**", "destination": "/photobooth.html"}`; a headers block for `/b/**` and one for `/photobooth.html` with `X-Robots-Tag: noindex, nofollow`, `Cache-Control: no-store`. Check the CSP on `**` already allows what the page needs (`img-src` and `connect-src` to `https://firebasestorage.googleapis.com`, `blob:` for the saved file link if the CSP restricts it); widen only for these two paths if something is missing. Existing blocks unchanged.
- Add every new file to `GuestFormSiteBundle.files`.

- [ ] **Step 1:** `site-unit/photobooth.test.mjs`: `photoUrl` encodes the path and has no token; `linkState` open, expired, closed, missing fields, string millis; `cleanPhotos` drops bad ids and caps at 20; `formatUntil` gives a non-empty string for the five languages; the i18n module has the same keys in the five languages; `firebase.json` has the `/b/**` rewrite and both header blocks with the two headers, and no header block was removed (compare the count of other blocks with a literal). Run `npm run test:site`: fails.
- [ ] **Step 2:** Write the page and the config. `npm run test:site` green.
- [ ] **Step 3:** Look at it: `cd firebase/tests && npm run preview` serves the site with emulators (see `package.json`; `node seed.mjs` shows how demo data is loaded). Seed one open link with three photos (JPEGs made on the spot) and one expired link, open `http://127.0.0.1:5002/b/<org>/<link>` in the Browser pane tools if they are available to you, or fetch the HTML and check the states by script; phone width and desktop width, light and dark. Stop the emulators. Leave screenshots in `/private/tmp/claude-503/s/857175782817/scratchpad/photobooth-stage2/task8/` if you could take any.
- [ ] **Step 4:** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.GuestFormSiteBundleTest"` green.
- [ ] **Step 5:** Commit: `PhotoBooth: the page where a group downloads its photos`.

### Task 9: The retrieval screen

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothController.kt`, `.../ui/screens/photobooth/PhotoBoothFlow.kt`, `PhotoBoothGalleryScreen.kt`, `PhotoBoothCaptureScreen.kt`, `PhotoBoothSessionHolder.kt` (busy during an upload), `.../ui/viewmodel/EventManagerViewModel.kt` (builds the sharer and the readiness check), the 7 `strings.xml`
- Create: `.../ui/screens/photobooth/PhotoBoothShareScreen.kt`
- Test: controller tests, the offscreen render tests of the booth screens

**Interfaces:**
```kotlin
sealed interface BoothScreen { ...
    data class Sharing(val done: Int, val total: Int) : BoothScreen
    data class Shared(val url: String, val expiresAtMillis: Long, val photoCount: Int) : BoothScreen
    data class ShareFailed(val reason: ShareFailure) : BoothScreen }
// PhotoBoothController gains a constructor parameter
//   share: (suspend (epoch: Int, onProgress: (Int, Int) -> Unit) -> ShareOutcome)? = null
fun recover()        // from Gallery, with a selection: Sharing -> Shared | ShareFailed
fun retryShare()     // from ShareFailed
fun backToGallery()  // from Shared or ShareFailed: the selection is kept
```
- Rules: `recover()` is ignored unless the screen is `Gallery`, something is selected and `share` is set. The share job follows the same lock and generation guard as the capture sequence; `endSession()` cancels it and no `Shared` state is published after it. The holder is busy (inactivity paused) while `Sharing`; the timer runs again on `Shared` and `ShareFailed`.
- Gallery: button "Récupérer N photos" (plural-safe wording in the 7 locales), enabled with a selection of 1 to 20; a selection over 20 shows one line and disables it; when sharing is `NOT_PUBLISHED` or `NOT_SIGNED_IN` the button is replaced by one sentence saying why (not published: an admin must republish the site and the rules from the computer; not signed in: sign in with a team account). With readiness `UNKNOWN` the button stays.
- Capture screen: when readiness is `NOT_PUBLISHED`, one discreet line under the top bar says photos cannot be retrieved yet; shooting stays possible. Readiness is checked once when the booth opens and again when the gallery opens if it was not `READY`.
- Share screen (spec 5.5, style of the result and gallery screens: NoctuList background, a card): while `Sharing`, a progress bar and "Envoi des photos" with the count; when `Shared`, a large QR code (`QRCodeUtils.generateQrImageBitmap(url, 720)`, on a white rounded tile so it scans in dark theme), "Scannez pour télécharger", "Disponible jusqu'au {jour} à {heure}" in the device locale, the line "Les photos récupérées sont conservées par l'association. Les autres sont effacées.", actions "Ajouter des photos" (back to the gallery) and "Terminer" (ends the session); when `ShareFailed`, one sentence per reason and "Réessayer" / "Retour". Landscape: QR on the left, text and actions on the right; portrait: stacked. The inactivity banner shows on this screen as on the others.
- No address text is shown under the QR code in this stage, and the URL is not logged.

- [ ] **Step 1:** Controller tests: `recoverGoesThroughSharingToShared`, `recoverNeedsASelection`, `aFailedShareCanBeRetriedAndKeepsTheSelection`, `endingTheSessionDuringAnUploadShowsNoLink`, `theNextSessionStartsWithoutAnyShareState`, `backToGalleryFromSharedKeepsTheSelection`, `recoverIsUnavailableWhenSharingIsNotPublished` (flow-level state holder or controller, wherever readiness gates the action), `uploadPausesTheInactivityTimer`. Run, see them fail.
- [ ] **Step 2:** Implement controller, wiring and screens; strings in the 7 locales.
- [ ] **Step 3:** Offscreen renders of the share screen in its three states and of the gallery with the new button and with the "not published" sentence: tablet landscape 1280x800, portrait 800x1280, phone 400x800, light and dark, into `/private/tmp/claude-503/s/857175782817/scratchpad/photobooth-stage2/task9/`. Look at every one; fix what is cramped, misaligned or unreadable.
- [ ] **Step 4:** Whole `com.eventmanager.app.photobooth.*` and `com.eventmanager.app.ui.screens.photobooth.*` tests, `:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`.
- [ ] **Step 5:** Commit: `PhotoBooth: retrieve the selected photos with a QR code`.

### Task 10: The link by e-mail

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothLinkMail.kt`
- Modify: `.../ui/viewmodel/EventManagerViewModel.kt` (`siteMailTarget()` and the relay), `.../photobooth/PhotoBoothSession.kt` (`emailsSent`, cleared by `end()`), `PhotoBoothShareScreen.kt`, `PhotoBoothFlow.kt`, the 7 `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/share/PhotoBoothLinkMailTest.kt`

**Interfaces (produces):**
```kotlin
enum class LinkMailResult { SENT, INVALID_ADDRESS, LIMIT_REACHED, FAILED, UNAVAILABLE }
class PhotoBoothLinkMail(
    private val serverHasRun: suspend () -> Boolean,                 // orgs/{org}/portalServer/status exists
    private val send: suspend (to: String, mimeFor: (fromName: String) -> String) -> SiteMailOutcome,
    private val texts: (url: String, expiresAtMillis: Long) -> LinkMailTexts,   // subject, plain, html in the app language
) {
    suspend fun isAvailable(): Boolean
    suspend fun send(session: PhotoBoothSession, epoch: Int, to: String, url: String, expiresAtMillis: Long): LinkMailResult
}
data class LinkMailTexts(val subject: String, val plain: String, val html: String)
fun isPlausibleEmail(value: String): Boolean
```
- The relay must work for the booth when the volunteer portal is off: `siteMailTarget()` keeps its portal condition for its existing callers and gets a variant without it (a parameter `requirePortal: Boolean = true`, or a second function); the booth's `send` goes through `SiteMailOutbox` with that target. Existing callers and `SiteMailRelay.isAvailable()` behave as before.
- The message is built with `buildMultipartRelatedEmail` (no attachment): subject, a plain part and a small HTML part with the link and the end time, in the app language. The address is passed to the outbox and kept nowhere else: not in the session, not in settings, not in a log. The outbox document is removed by `SiteMailOutbox.send` as today.
- At most 3 messages per session (`session.emailsSent`, incremented only on `SENT`); a stale epoch sends nothing.
- Share screen: when `isAvailable()` (checked once when `Shared` appears), an e-mail field with "Envoyer le lien", an inline state (sending, sent, invalid address, could not be sent, limit reached); the field is cleared after `SENT`. Keyboard type e-mail, no autocorrect, no suggestion memory where the platform allows it.

- [ ] **Step 1:** Tests: `sendsTheLinkAndCountsIt`, `refusesAnInvalidAddressWithoutSending`, `stopsAfterThreePerSession`, `aFailedSendIsNotCounted`, `unavailableWhenTheServerNeverRan`, `theMessageCarriesTheLinkAndTheEndTime`, `aStaleSessionSendsNothing`, `plausibleEmail` table. Run, see them fail.
- [ ] **Step 2:** Implement; strings in 7 locales; render the share screen with the field (tablet landscape, phone portrait, light and dark) into `.../photobooth-stage2/task10/` and look.
- [ ] **Step 3:** Tests of the package, plus `com.eventmanager.app.email.*` (the relay's existing tests), both compiles.
- [ ] **Step 4:** Commit: `PhotoBooth: send the link by e-mail when the server is there`.

### Task 11: Stage check

- [ ] **Step 1:** `./gradlew :shared:desktopTest` (whole suite). Every failure is reported with its output; fix only what is plainly in this stage's code.
- [ ] **Step 2:** `cd firebase/tests && npm test` (rules, functions, site). The functions tests must be as green as before this stage (no function changed).
- [ ] **Step 3:** One Gradle task per call: `:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`, `:app:assembleDebug`.
- [ ] **Step 4:** End to end against the emulators, without the UI: a throwaway desktop test (deleted afterwards) or a node script that plays the device's exact requests: create the photo documents, upload two photos and thumbnails with the desktop multipart request, write the link; then, with no account, fetch the link document and each image through the addresses the page builds; then set the clock aside and check the expired case with a second link seeded in the past. Report what ran and what could not be run.
- [ ] **Step 5:** Search the diff of the stage for `getDownloadURL`, `downloadTokens`, `token=`, and for log calls in the new files: none carries an id, a path, an address or an e-mail.
- [ ] **Step 6:** Write for the owner, in plain French without em dash: what an organisation must republish from the computer and in which order (site, Firestore rules, Storage rules; Storage only exists once the photos step of the setup was done); the device checks (retrieve photos on the tablet and scan with an iPhone and an Android phone, save a photo to the photo library, open the link after its end, open it on a second phone, e-mail reception, booth on a device that is not signed in, booth before republishing); and the known limit on tokens (decision 4) in two sentences.
