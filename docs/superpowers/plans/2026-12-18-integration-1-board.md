# Intégration, Part 1: the Board Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the admin area an "Intégration" tab: a board of people in renameable columns, synced live between devices, with follow-up checkboxes, a detail sheet, manual add, archive and delete, and its settings page.

**Architecture:** People and board configuration live in two Firestore collections listened live (`listenCollection`), with no Room copy, exactly like the volunteer portal. One `OnboardingService` in `commonMain` owns the listeners and every write; the ViewModel only creates and stops it and hands it to the screens. All board logic that can be pure (ordering, grouping, drag targets, codecs) is pure and unit tested; Compose code stays thin.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform 1.7.3 (desktop and Android), GitLive Firebase Firestore, Compose resources (7 locales), kotlin.test, Firestore rules with `@firebase/rules-unit-testing`.

**Spec:** `docs/superpowers/specs/2026-12-18-integration-design.md`. This plan covers "Données" (people, board, fields, the two settings keys below, rules) and "Partie 1 : le tableau". Parts 2 to 4 (form sources, NoctuList accounts, Workspace accounts) get their own plans. Left to them, although the spec lists them on the board: the "last check" status and button in the top bar, the account state pills on cards, the "Comptes" block of the sheet, the "Formulaire" and "Comptes" settings blocks, the rule on `volunteerSignupForms` (Part 3 raises the rules version again).

**Look:** the approved mockup is `.superpowers/brainstorm/5503-1797607606/content/integration-v1.html` (tabs Tableau, Fiche, Réglages; light and dark). Open it in a browser before any UI task. Match it with Material 3 theme roles, never with hard-coded colours, except the green of a ticked box, which reuses the `PillTone.OK` colours of `SettingsKit`.

## Global Constraints

- Collections, verbatim: `onboardingPeople`, `onboardingConfig` (documents `board`, `fields`; `source` and `intake` arrive in Part 2), `onboardingPrivate` (Part 2). All under `orgs/{orgId}/`. Every document carries `schema: 1` and `lastModified` (milliseconds).
- Institution keys, verbatim: `space_onboarding_enabled` (default `false`), `onboarding_archive_months` (default `12`, `0` = never). Both in `FIREBASE_ONLY_KEYS`. The space is available only when the backend is Firebase AND the toggle is on.
- Limits: 12 columns, 8 checks, 60 fields, 2000 characters per field value and per note.
- Rules version becomes 26 in `firebase/firestore.rules`, in its identical copy `shared/src/commonMain/composeResources/files/firestore.rules`, and in `NOCTULIST_FIRESTORE_RULES_VERSION`.
- No Room migration, no new library, no change to `webform/`, no version bump, no release.
- Every write goes through `FirestoreGateway`, which already refuses while `RequiredUpdateLock` is engaged. The UI disables its actions when the lock is engaged or the server is unreachable.
- Follow-up marks are stored as `checks.{checkId} = { on, at, by }` (a merge write cannot remove a map key, so an unticked box is `on: false`). Marks of a removed check stay in the documents and are ignored.
- Every new string in all 7 Compose resource locales (`values`, `-fr`, `-es`, `-zh-rTW`, `-zh-rCN`, `-la`, `-hi`), and in the 7 Android `app/src/main/res/values*` sets when the Android root reads it through `R.string`. `python3 scripts/check-i18n.py` must pass.
- Copy: French is the reference. Short sentences, "tu", no em dash, a subtitle only when it adds information. French labels are given in the tasks; translate the other locales in the same register.
- Gradle: prefix `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, one task per call, never `./gradlew --stop`. An "IR lowering" error means rerun the task. After any test or app run: `/usr/bin/git checkout -- shared/src/desktopMain/resources/*.dylib`.
- Git: use `/usr/bin/git`. Never commit `.DS_Store`, `.claude/`, `guides/` or `.superpowers/`. No Co-Authored-By or Claude attribution lines.
- Work on branch `feature/integration-board`, cut from `main`.

## Review Focus

There is no Compose UI test harness in this project, so behaviour that only exists on screen is checked by hand in Task 10. These five are the ones most likely to bite; each is pinned by a test in the task named.

1. Two admins move two different cards, or tick two different boxes of the same card, at the same moment: both changes survive. (Task 4, `twoWritesToOneCardTouchOnlyTheirOwnFields`.)
2. A card is dropped many times between the same two neighbours: its position stays strictly between them and the column never ends up with two equal positions. (Task 3, `orderBetweenNeverCollapses`; Task 4, `aTightGapRenumbersTheColumn`.)
3. A card points to a column that no longer exists (deleted on another device a second earlier): it shows in the arrival column instead of vanishing. (Task 3, `aCardOfAnUnknownColumnLandsInArrival`.)
4. A document written by a newer app (`schema: 2`) or with a damaged shape: it is skipped, the rest of the board still loads. (Task 3, `aNewerSchemaIsSkipped`.)
5. A device whose account is refused by the rules, or that is offline with nothing cached: the screen says the board cannot be loaded, it does not show an empty board that invites adding people. (Task 4, `nothingIsLoadedUntilTheFirstSnapshot`; screen state in Task 6.)

---

### Task 1: The Intégration space flag

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/InstitutionSettings.kt` (two keys, `ALL`, `FIREBASE_ONLY_KEYS`)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/SettingsManager.kt` (private keys next to `KEY_SPACE_PHOTOBOOTH_ENABLED` L268, accessors after L572, the two `when` mappings near L1588 and L1799)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/models/EnabledSpaces.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt` (`setSpaceEnabled`, L1286)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/SpacesSettingsContent.kt`
- Modify: the 7 `shared/src/commonMain/composeResources/values*/strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/models/EnabledSpacesTest.kt`, `shared/src/commonTest/kotlin/com/eventmanager/app/data/sync/SettingsManagerSpacesTest.kt`

**Interfaces:**
- Produces: `AppSpace.ONBOARDING`; `EnabledSpaces.onboarding: Boolean` (last constructor parameter, default `false`); `EnabledSpaces.resolve(..., onboardingEnabled: Boolean = false)`; `SettingsManager.isOnboardingSpaceEnabled(): Boolean`, `setOnboardingSpaceEnabled(Boolean)`, `getOnboardingArchiveMonths(): Int`, `setOnboardingArchiveMonths(Int)`; `InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED`, `ONBOARDING_ARCHIVE_MONTHS`.

- [ ] **Step 1: Write the failing tests.** In `EnabledSpacesTest`:

```kotlin
@Test fun onboardingNeedsFirebaseAndItsToggle() {
    assertTrue(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, false, false, onboardingEnabled = true).onboarding)
    assertFalse(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, false, false, onboardingEnabled = false).onboarding)
    assertFalse(EnabledSpaces.resolve(BackendType.SHEETS, true, true, false, false, onboardingEnabled = true).onboarding)
}
@Test fun onboardingIsNotAWelcomeSpace() {
    val s = EnabledSpaces(ticketing = false, pos = false, cloakroom = false, photobooth = false, onboarding = true)
    assertFalse(s.any); assertEquals(0, s.count)
}
```

In `SettingsManagerSpacesTest`, mirroring the PhotoBooth assertions at L73-81: default `false`, key string `space_onboarding_enabled`, in `ALL`, not synced to Sheets, round trip through `rowValue` and `applyInstitutionSettingFromRemote`; and for `onboarding_archive_months`: default `12`, `applyInstitutionSettingFromRemote(key, "0", …)` gives `0`, `"abc"` and `"-3"` leave `12`, `"999"` is clamped to `120`.

- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.models.EnabledSpacesTest" --tests "com.eventmanager.app.data.sync.SettingsManagerSpacesTest"`; expected: compilation fails (unknown parameter and members).
- [ ] **Step 3: Implement.** Copy the PhotoBooth wiring line for line for the toggle. `any` and `count` keep counting the four welcome spaces only: the Intégration has no welcome card. `setSpaceEnabled` returns early for `ONBOARDING` when the backend is not Firebase, like `PHOTOBOOTH`. Archive months are stored as an Int clamped to `0..120`.
- [ ] **Step 4: Add the switch row** in `SpacesSettingsContent`, after the PhotoBooth row and inside the same `if (cloakroomAvailable)`: title `onboarding_title`, subtitle `onboarding_space_hint`.

Strings (French): `onboarding_title` = « Intégration », `onboarding_space_hint` = « Suivre les nouvelles personnes, du formulaire au compte ».

- [ ] **Step 5: Run** the two test classes (pass), then `python3 scripts/check-i18n.py` (pass), then `./gradlew :shared:compileDebugKotlinAndroid`.
- [ ] **Step 6: Commit** `Intégration: space toggle and archive setting`.

---

### Task 2: Firestore rules 26

**Files:**
- Modify: `firebase/firestore.rules` (header L2, new matches before the general match at L993, the general match itself)
- Modify: `shared/src/commonMain/composeResources/files/firestore.rules` (identical copy)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/FirestorePermissionErrors.kt` (`NOCTULIST_FIRESTORE_RULES_VERSION = 26`)
- Create: `firebase/tests/rules/onboarding.test.mjs`

**Interfaces:**
- Produces: the access model every later task relies on. Roles are the `role` field of `orgs/{orgId}/members/{uid}`.

| Path | read | write |
|---|---|---|
| `onboardingPeople/{id}` | `admin`, `member` | `admin`, `member` |
| `onboardingConfig/board`, `onboardingConfig/intake` | `admin`, `member` | `admin`, `member` |
| `onboardingConfig/{other}` (`fields`, `source`) | `admin`, `member` | `admin` |
| `onboardingPrivate/{id}` | `admin` | `admin` |

- [ ] **Step 1: Write the failing tests** in `onboarding.test.mjs`, with the helpers of `photobooth.test.mjs` (`staff(uid)`, `seed`, `path`). Seed members `adm` (`admin`), `mem` (`member`), `door1` (`door`), `pos1` (`pos`), and one document in each collection. Tests, one behaviour each:
  - `aMemberReadsAndMovesACard`: `mem` gets `onboardingPeople/p1`, lists the collection, updates `columnId`.
  - `aDoorDeviceNeverSeesACard`: `door1` and `pos1` fail to get, list, create, update, delete in `onboardingPeople`; an unauthenticated context fails too.
  - `aDoorDeviceNeverSeesTheConfig`: `door1` fails to get `onboardingConfig/board` and `onboardingConfig/fields`.
  - `aMemberEditsTheBoardButNotTheFields`: `mem` sets `onboardingConfig/board` and `onboardingConfig/intake`; fails to set `onboardingConfig/fields` and `onboardingConfig/source`; `adm` sets both.
  - `onlyAnOrgAdminTouchesThePrivateCollection`: `mem` fails to get and set `onboardingPrivate/webhook`; `adm` succeeds.
  - `theGeneralRuleNoLongerCoversTheseCollections`: `door1` fails to list `onboardingPrivate`, and still succeeds to read `venues/v1` (unchanged behaviour).
- [ ] **Step 2: Run** `npm run test:rules` in `firebase/tests` (`npm ci` first if `node_modules` is missing); expected: the "fails" assertions fail, because the general rule still grants access.
- [ ] **Step 3: Write the rules.** Add a helper `function isAdminOrMember(orgId) { return isMember(orgId) && memberRole(orgId) in ['admin', 'member']; }` next to `isOrgAdmin`. Add the three matches of the table. In the general match: extend the read regular expression's alternation with `onboarding(People|Config|Private)`, and add `document[0] != 'onboardingPeople'`, `'onboardingConfig'`, `'onboardingPrivate'` to the write list. Set the header to `NOCTULIST_RULES_VERSION = 26`. Copy the file over the composeResources copy and set the Kotlin constant.
- [ ] **Step 4: Run** `npm run test:rules` (all rule suites pass), then `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.remote.FirestoreCodecAndRulesShapeTest" --tests "com.eventmanager.app.setup.*"` (the copy and version checks pass).
- [ ] **Step 5: Commit** `Intégration: rules 26, people and board reserved to admin and member accounts`.

---

### Task 3: Model, codecs and board logic

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingModels.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingCodec.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingBoardLogic.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingCodecTest.kt`, `OnboardingBoardLogicTest.kt`

**Interfaces:**
- Produces (package `com.eventmanager.app.onboarding`):

```kotlin
object OnboardingPaths { const val PEOPLE = "onboardingPeople"; const val CONFIG = "onboardingConfig"; const val BOARD = "board"; const val FIELDS = "fields" }
object OnboardingLimits { const val COLUMNS = 12; const val CHECKS = 8; const val FIELDS = 60; const val TEXT = 2000 }

enum class OnboardingStatus { ACTIVE, ARCHIVED, DELETED }
enum class OnboardingSourceKind { GOOGLE_FORMS, GOOGLE_SHEETS, WEBHOOK, CSV, MANUAL }
enum class OnboardingTarget { FIRST_NAME, LAST_NAME, FULL_NAME, EMAIL, PHONE, BIRTH_DATE, AGE, GENDER, CUSTOM }

data class OnboardingSource(val kind: OnboardingSourceKind, val responseId: String = "", val receivedAt: Long = 0L)
data class OnboardingMark(val on: Boolean, val at: Long, val by: String)
data class OnboardingPerson(
    val id: String, val status: OnboardingStatus, val columnId: String, val order: Double, val seen: Boolean,
    val createdAt: Long, val archivedAt: Long, val lastModified: Long, val source: OnboardingSource,
    val fields: Map<String, String>, val edited: Set<String>, val checks: Map<String, OnboardingMark>, val note: String,
)
data class OnboardingColumn(val id: String, val name: String)
data class OnboardingCheck(val id: String, val name: String)
data class OnboardingBoard(val columns: List<OnboardingColumn>, val arrivalColumnId: String, val checks: List<OnboardingCheck>)
data class OnboardingField(val id: String, val label: String, val target: OnboardingTarget, val primary: Boolean, val active: Boolean, val sourceKey: String)
/** Localised names used the first time an organisation opens the space. */
data class OnboardingDefaultNames(val columns: List<String>, val checks: List<String>, val firstName: String, val lastName: String, val email: String, val phone: String)

// OnboardingCodec.kt
fun personFromMap(id: String, map: Map<String, Any?>): OnboardingPerson?
fun personToMap(person: OnboardingPerson): Map<String, Any?>
fun tombstoneMap(person: OnboardingPerson, now: Long): Map<String, Any?>
fun boardFromMap(map: Map<String, Any?>): OnboardingBoard?
fun boardToMap(board: OnboardingBoard, now: Long): Map<String, Any?>
fun fieldsFromMap(map: Map<String, Any?>): List<OnboardingField>?
fun fieldsToMap(fields: List<OnboardingField>, now: Long): Map<String, Any?>
fun cleanText(value: String): String   // trimmed, capped at OnboardingLimits.TEXT

// OnboardingBoardLogic.kt
data class BoardColumn(val column: OnboardingColumn, val cards: List<OnboardingPerson>)
fun defaultBoard(names: OnboardingDefaultNames): OnboardingBoard
fun defaultFields(names: OnboardingDefaultNames): List<OnboardingField>
fun displayName(person: OnboardingPerson, fields: List<OnboardingField>): String   // "" when nothing usable
fun initials(name: String): String                                                 // at most 2 letters, "?" for ""
fun boardColumns(board: OnboardingBoard, people: List<OnboardingPerson>, fields: List<OnboardingField>, query: String): List<BoardColumn>
fun orderBetween(before: Double?, after: Double?): Double
fun gapTooTight(before: Double?, after: Double?): Boolean
fun unseenCount(people: List<OnboardingPerson>): Int
fun archiveCutoff(now: Long, months: Int): Long?                                   // null when months <= 0
```

- Fixed ids, so two devices that create the defaults at the same time agree: columns `c_new`, `c_contacted`, `c_progress`, `c_accounts`, `c_done` (arrival = `c_new`); checks `k_visit`, `k_training`; fields `f_first`, `f_last`, `f_email`, `f_phone` (targets `FIRST_NAME`, `LAST_NAME`, `EMAIL`, `PHONE`; all `primary = true`, `active = true`, `sourceKey = ""`).

- [ ] **Step 1: Write the failing codec tests** (`OnboardingCodecTest`):
  - `aPersonRoundTrips`: `personFromMap(id, personToMap(p)) == p` for a person with two fields, one edited field, one mark on and one off, a note.
  - `numbersComeBackAsLongOrDouble`: `order` given as `Long 3` and as `Double 3.0` both decode to `3.0`; `createdAt` given as `Double` decodes to `Long`.
  - `aNewerSchemaIsSkipped`: `schema = 2` returns `null`; a missing `schema` returns `null`; an unknown `status` returns `null`.
  - `aDamagedShapeDoesNotThrow`: `fields` holding a number, `checks` holding a string, `source` missing: decodes with empty `fields` and `checks` and `source.kind == MANUAL`.
  - `aTombstoneKeepsOnlyWhatStopsAReimport`: keys of `tombstoneMap` are exactly `schema`, `status` (`"DELETED"`), `source`, `lastModified`.
  - `textIsTrimmedAndCapped`: `cleanText(" a ".repeat(3000))` has length `2000`; `personToMap` applies it to every field value and to the note.
  - `aBoardRoundTripsAndRespectsLimits`: 14 columns and 10 checks encode to 12 and 8; a board whose `arrivalColumnId` is not among its columns decodes with the first column as arrival; a board with no column returns `null`.
  - `fieldsKeepOneOfEachBuiltInTarget`: two fields with `EMAIL` decode with the second turned into `CUSTOM`; more than 60 are cut.
- [ ] **Step 2: Write the failing logic tests** (`OnboardingBoardLogicTest`):
  - `defaultsUseTheFixedIds`: ids as listed above, 5 columns, 2 checks, 4 fields.
  - `theNameComesFromFirstAndLastThenFullThenEmail`: «Léa» + «Martin» gives «Léa Martin»; only `FULL_NAME` gives it; only e-mail gives the e-mail; nothing gives `""`. Inactive fields are ignored.
  - `initialsTakeTwoLetters`: «Léa Martin» gives «LM», «léa» gives «L», `""` gives «?».
  - `cardsAreGroupedSortedAndFiltered`: only `ACTIVE` people; inside a column ascending `order`, ties by `createdAt` descending; `query = "mart"` keeps people whose name or e-mail contains it, ignoring case and accents; every column is returned even when empty.
  - `aCardOfAnUnknownColumnLandsInArrival`.
  - `orderBetweenNeverCollapses`: `(null, null)` gives `0.0`; `(null, 5.0)` gives `4.0`; `(5.0, null)` gives `6.0`; `(1.0, 2.0)` gives `1.5`; applying it 40 times between a fixed `before` and the previous result always returns a value strictly between the two.
  - `aGapUnderOneMillionthIsTooTight`: `gapTooTight(1.0, 1.0000001)` is `true`, `gapTooTight(1.0, 2.0)` and `gapTooTight(null, 2.0)` are `false`.
  - `unseenCountsOnlyActiveUnseenPeople`.
  - `theArchiveCutoffIsMonthsOfThirtyDays`: `archiveCutoff(now, 12) == now - 12L * 30 * 86_400_000`; `0` and negative give `null`.
- [ ] **Step 3: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`; expected: compilation fails.
- [ ] **Step 4: Implement** the three files. Codec maps use plain Kotlin types only (`String`, `Boolean`, `Long`, `Double`, `Map`, `List`); read numbers through `(value as? Number)`. `personToMap` writes every key of the spec table except `noctulist` and `workspace`, which this part never writes.
- [ ] **Step 5: Run** the same command; expected: pass.
- [ ] **Step 6: Commit** `Intégration: people and board model`.

---

### Task 4: Gateway "create if absent" and `OnboardingService`

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/FirestoreGateway.kt` (new method with a default)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/GitLiveFirestoreGateway.kt` (implementation next to `claimDocument`, L275)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingService.kt`
- Modify: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/PortalServiceFakes.kt` (`FakeGateway` gains the new method)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingServiceTest.kt`

**Interfaces:**
- Consumes: Task 3 types and functions; `FirestoreGateway.listenCollection`, `setPlainDocument(orgId, collection, docId, data, merge)`, `deleteDocument`.
- Produces:

```kotlin
// FirestoreGateway
/** Transaction: writes [data] only when the document does not exist. True when this call created it. */
suspend fun createDocumentIfAbsent(orgId: String, collection: String, docId: String, data: Map<String, Any?>): Boolean = false

class OnboardingService(
    private val orgId: String,
    private val gateway: FirestoreGateway,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String,          // NanoID in production
    private val actor: () -> String,          // name stored in a mark's `by`, may be ""
) {
    val people: StateFlow<List<OnboardingPerson>>     // ACTIVE and ARCHIVED, never DELETED
    val board: StateFlow<OnboardingBoard?>            // null until the document exists
    val fields: StateFlow<List<OnboardingField>>      // the stored list, or defaultFields(names) once ensureDefaults ran
    val loaded: StateFlow<Boolean>                    // true after the first snapshot of BOTH collections

    fun start()
    fun stop()
    suspend fun ensureDefaults(names: OnboardingDefaultNames)

    // Each returns true when the write was sent, false when it was refused (lock, offline, rules).
    suspend fun addPerson(values: Map<String, String>): Boolean
    suspend fun movePerson(id: String, toColumnId: String, before: OnboardingPerson?, after: OnboardingPerson?): Boolean
    suspend fun setCheck(id: String, checkId: String, on: Boolean): Boolean
    suspend fun setField(id: String, fieldId: String, value: String): Boolean
    suspend fun setNote(id: String, note: String): Boolean
    suspend fun markSeen(id: String): Boolean
    suspend fun archive(id: String): Boolean
    suspend fun restore(id: String): Boolean
    suspend fun delete(id: String): Boolean
    suspend fun purgeArchives(months: Int): Int      // number deleted
    suspend fun saveBoard(board: OnboardingBoard): Boolean
    suspend fun deleteColumn(columnId: String): Boolean
    suspend fun saveFields(fields: List<OnboardingField>): Boolean
}
```

- Write rules of the service, which the tests pin:
  - A change to a card is a merge write (`merge = true`) of only the keys it changes, plus `lastModified`. `setCheck` writes `checks: { checkId: { on, at, by } }`; `setField` writes `fields: { fieldId: value }` and `edited: { fieldId: true }` (a map, so two corrections made at the same moment add up).
  - `movePerson` writes `columnId`, `order = orderBetween(before?.order, after?.order)` and `seen = true`. When `gapTooTight`, it first rewrites the `order` of every card of the target column as `0.0, 1.0, 2.0…` in their current order, then places the card.
  - `addPerson` creates a NanoID document with `status ACTIVE`, the arrival column, `order` one below the column's smallest, `seen = true`, `source.kind = MANUAL`.
  - `delete`: a `MANUAL` person is removed with `deleteDocument`; any other becomes `tombstoneMap` written with `merge = false`.
  - `deleteColumn` refuses the arrival column; it moves the column's `ACTIVE` and `ARCHIVED` people to the arrival column (keeping their relative order, placed after the existing cards), then saves the board without the column.
  - `saveBoard` and `saveFields` replace the document (`merge = false`).
  - `ensureDefaults` does nothing until `loaded`; then, when `board` is null, it calls `createDocumentIfAbsent` with `defaultBoard(names)`. It never writes the `fields` document (only an org admin may): while that document is absent, `fields` exposes `defaultFields(names)`.

- [ ] **Step 1: Extend `FakeGateway`** with `createDocumentIfAbsent` (returns false and writes nothing when `docs["$collection/$docId"]` exists) and a flag `var refuseWrites = false` that makes `setPlainDocument` and `createDocumentIfAbsent` throw `IllegalStateException("offline")`. Make its merge deep for nested maps, since Firestore merges map fields key by key: without that the tests below cannot tell a correct service from a wrong one.
- [ ] **Step 2: Write the failing tests** (`OnboardingServiceTest`, `runTest`, service built on `FakeGateway`, `clock = { 1000L }`, `newId` from a counter, `actor = { "Leo" }`; seed with `gateway.docs[...]` then `gateway.push(collection)`):
  - `nothingIsLoadedUntilTheFirstSnapshot`: `loaded` is false after `start()`, still false after pushing only `onboardingPeople`, true after pushing `onboardingConfig` as well.
  - `tombstonesAreNotExposed`.
  - `defaultsAreCreatedOnceAndOnlyTheBoard`: `ensureDefaults` before `loaded` writes nothing; after, `onboardingConfig/board` exists and `onboardingConfig/fields` does not; a second call writes nothing; `fields.value` has the 4 default fields.
  - `twoWritesToOneCardTouchOnlyTheirOwnFields`: after `setCheck("p1", "k_visit", true)` then `setNote("p1", "x")`, the stored document has both, the mark is `{on=true, at=1000, by="Leo"}`, and the keys of the second write were exactly `note` and `lastModified`.
  - `movingACardSetsColumnOrderAndSeen`: between cards of order `1.0` and `2.0` the stored order is `1.5`.
  - `aTightGapRenumbersTheColumn`: with neighbours `1.0` and `1.0000001`, the column ends with distinct ascending orders and the moved card sits between its two neighbours.
  - `aManualPersonIsRemovedAnImportedOneLeavesATombstone`.
  - `correctingAValueRecordsItAsEdited`: `setField("p1", "f_email", " a@b.ch ")` stores `a@b.ch` and `edited` contains `f_email`.
  - `deletingAColumnSendsItsPeopleToArrival`, and `theArrivalColumnCannotBeDeleted` (returns false, nothing written).
  - `oldArchivesArePurged`: `purgeArchives(12)` deletes an archive whose `archivedAt` is older than the cutoff, keeps a recent one and every active person, returns `1`; `purgeArchives(0)` returns `0`.
  - `aRefusedWriteReturnsFalse`: with `refuseWrites = true`, `setNote` returns false and does not throw.
- [ ] **Step 3: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingServiceTest"`; expected: compilation fails.
- [ ] **Step 4: Implement** `createDocumentIfAbsent` in `GitLiveFirestoreGateway` with `runTransaction` (get, return when it exists, set), returning false while `RequiredUpdateLock.isEngaged` and on any failure. Implement the service; catch every write exception (rethrow `CancellationException`) and return false. `stop()` closes both listeners and resets the flows.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*" --tests "com.eventmanager.app.portal.*"`; expected: pass (the portal tests prove the fake's deep merge did not change them).
- [ ] **Step 6: Commit** `Intégration: live service for people and board`.

---

### Task 5: The admin tab, on both platforms

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/navigation/AppNavigation.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingScreen.kt` (placeholder body in this task)
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/desktop/DesktopAdminShell.kt`
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/AppRootContent.desktop.kt` (L515-557 cycling, L669-691 sync, L693-715 shell call, L769-866 content)
- Modify: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/AppRootContent.kt` (L257, L1039-1072, L1094-1121, L1180-1206, L1341-1371, L1500-1521, L1622-1643)
- Modify: the 7 Compose `strings.xml` and the 7 `app/src/main/res/values*/strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/navigation/AdminTabsTest.kt`

**Interfaces:**
- Consumes: `EnabledSpaces.onboarding`; `OnboardingService`.
- Produces:

```kotlin
// AppNavigation.kt — Onboarding gets index 6 so the stored indices 0..5 keep their meaning
enum class AdminTab(val index: Int) { Dashboard(0), Guests(1), Volunteers(2), Shifts(3), Benefits(4), Settings(5), Onboarding(6) }
/** Tabs in display order: Onboarding sits between Benefits and Settings, and only when its space is on. */
fun adminTabsFor(spaces: EnabledSpaces): List<AdminTab>
/** The tab to show for [index]: Dashboard when that tab is not in [tabs]. */
fun visibleAdminTab(index: Int, tabs: List<AdminTab>): AdminTab
/** Neighbour of [current] in [tabs], wrapping when [wrap]; [current] itself at an end otherwise. */
fun adjacentAdminTab(current: AdminTab, tabs: List<AdminTab>, forward: Boolean, wrap: Boolean): AdminTab

// EventManagerViewModel
val onboardingService: StateFlow<OnboardingService?>
val onboardingUnseenCount: StateFlow<Int>

// OnboardingScreen.kt
@Composable fun OnboardingScreen(viewModel: EventManagerViewModel, isPhone: Boolean, modifier: Modifier = Modifier)
```

- [ ] **Step 1: Write the failing test** (`AdminTabsTest`): with the space off the list is the six existing tabs in today's order; with it on, `Onboarding` is at position 5 and `Settings` last; `visibleAdminTab(6, tabsOff) == Dashboard`; `adjacentAdminTab(Benefits, tabsOn, forward = true, wrap = false) == Onboarding`; `adjacentAdminTab(Settings, tabsOn, true, wrap = true) == Dashboard`; `adjacentAdminTab(Settings, tabsOn, true, wrap = false) == Settings`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.ui.navigation.AdminTabsTest"`; expected: compilation fails.
- [ ] **Step 3: Implement** the three functions and the enum entry.
- [ ] **Step 4: ViewModel.** Add `ensureOnboardingService()`, modelled on `ensureVolunteerPortalService()` (L3781): the service runs only while `_adminPanelActive` is true, `enabledSpaces.onboarding` is true, the write org id is not blank, the gateway is available and `RequiredUpdateLock` is not engaged; otherwise it is stopped and both flows reset. Call it from `setAdminPanelActive`, from `publishEnabledSpaces`, and wherever `ensureVolunteerPortalService()` is called for an organisation switch. On each start, launch `purgeArchives(settings.getOnboardingArchiveMonths())` once `loaded` is true. `actor`: the display name of the admin authenticated in this admin session when the ViewModel knows it, otherwise `""`. `newId`: the NanoID generator already used for guest forms.
- [ ] **Step 5: Desktop.** `DesktopAdminShell` gains `tabs: List<AdminTab>` and `badges: Map<AdminTab, Int> = emptyMap()`, passed down to both nav composables, which iterate `tabs` instead of `AdminTab.entries`; a positive badge shows as a Material `Badge` on the item (count, "99+" above 99). `adminTabIcon`: `Icons.Default.HowToReg`; `adminTabLabel`: `Res.string.onboarding_title`. In the root: collect `enabledSpaces` and `onboardingUnseenCount` in the admin branch, build `tabs = adminTabsFor(spaces)`, use `visibleAdminTab(selectedTab, tabs)` in the content and sync `when`s (the `Onboarding` sync branch does nothing: the service listens live), replace the cycling arithmetic with `adjacentAdminTab(…, wrap = true)`, add the content branch `AdminTab.Onboarding -> OnboardingScreen(viewModel, isPhone = false, modifier)`, and add `LaunchedEffect(tabs) { if (AdminTab.fromIndex(selectedTab) !in tabs) selectedTab = AdminTab.Dashboard.index }`.
- [ ] **Step 6: Android.** Keep `selectedTab` as the tab's `index`. Collect `enabledSpaces` before L1039 and build `tabs`. Replace both hard-coded `tabs` lists by a mapping over `adminTabsFor(spaces)` (label and icon per `AdminTab`, keeping today's labels and icons, plus `R.string.onboarding_title` and `Icons.Default.HowToReg`), with `selectedTab = tab.index` on click. Swipe: `adjacentAdminTab(…, wrap = false)`. `goingLeft` compares positions in `tabs`, not raw indices. Add the content branch in both chains (`"tab:6"` and `selectedTab == 6`) calling `OnboardingScreen(viewModel, isPhone = !isTablet())`, an empty sync branch, and the same bounce-back effect. `selectedTab != 5` at L257 stays as it is.
- [ ] **Step 7: Placeholder screen.** `OnboardingScreen` shows the title only, so the tab can be checked before the board exists.
- [ ] **Step 8: Run** the test (pass), `python3 scripts/check-i18n.py`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`.
- [ ] **Step 9: Commit** `Intégration: admin tab shown when the space is on`.

---

### Task 6: The board screen

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingScreen.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingBoard.kt` (columns row, one column, phone pager)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingCard.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingColumnDialogs.kt` (rename, add, delete confirmation)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingDefaults.kt`
- Modify: the 7 Compose `strings.xml`

**Interfaces:**
- Consumes: `viewModel.onboardingService`, the service flows and operations, `boardColumns`, `displayName`, `initials`.
- Produces:

```kotlin
/** What the screen can do right now. */
enum class OnboardingAccess { LOADING, UNAVAILABLE, READ_ONLY, EDIT }
@Composable fun rememberOnboardingDefaultNames(): OnboardingDefaultNames      // OnboardingDefaults.kt, from string resources
@Composable fun OnboardingCard(person: OnboardingPerson, name: String, checks: List<OnboardingCheck>, enabled: Boolean,
    onOpen: () -> Unit, onToggleCheck: (checkId: String, on: Boolean) -> Unit, moveTargets: List<OnboardingColumn>, onMoveTo: (columnId: String) -> Unit, modifier: Modifier = Modifier)
```

- [ ] **Step 1: Access state.** `LOADING` until `loaded`; `UNAVAILABLE` when the service is null, or when `loaded` is still false 10 seconds after the screen opened; `READ_ONLY` when `RequiredUpdateLock.isEngaged` or `gateway.isServerReachable()` is false (expose that through the ViewModel the way the app's offline banner reads it); `EDIT` otherwise. `UNAVAILABLE` shows `onboarding_unavailable` centred, with no board and no add button. `READ_ONLY` shows the board with every action disabled and the app's usual offline line.
- [ ] **Step 2: Layout**, following the mockup's Tableau tab:
  - Top bar: title, a search field (filters through `boardColumns(…, query)`), the primary button `onboarding_add` (wired in Task 8).
  - Columns: `surfaceContainerLow`, 16 dp corners, width `(available / count)` kept within 240 to 280 dp, 12 dp gap, horizontal scroll when they do not fit; each column scrolls its cards vertically. Header: an inbox icon in `primary` on the arrival column, the name, the count in a small pill, a menu (Rename, Move left, Move right, Delete; Delete absent on the arrival column). A dashed "+" tile after the last column, absent at 12 columns.
  - Card: `surfaceContainerLowest` in light, `surfaceContainerHigh` with a 1 dp `outlineVariant` border in dark, 12 dp corners. A 30 dp initials circle (`primaryContainer` while unseen, `secondaryContainer` after), the name on one line, a `primary` dot while unseen, then one chip per check: outlined when off, filled with the `PillTone.OK` colours and a tick when on. A click on a chip toggles it without opening the sheet. An empty name shows `onboarding_no_name`.
  - Footer: the `onboarding_archives` button with the archive count (wired in Task 8), and `onboarding_in_progress` with the number of active people.
  - Empty board (no active person): one sentence `onboarding_empty` and the add button, columns still visible.
- [ ] **Step 3: Phone.** When `isPhone` or the width is under 600 dp: a scrollable row of column names with counts on top, a `HorizontalPager` with one column per page, cards full width.
- [ ] **Step 4: Column actions** through `saveBoard` and `deleteColumn`. Names are trimmed, 40 characters at most, never blank. Deleting a column that holds people asks `onboarding_column_delete_confirm`. Each card has an overflow menu "Déplacer vers" listing the other columns, calling `movePerson(id, columnId, before = null, after = firstCardOfThatColumn)`.
- [ ] **Step 5: Defaults.** `LaunchedEffect(service, loaded) { service.ensureDefaults(rememberedNames) }`.

Strings (French): `onboarding_add` « Ajouter », `onboarding_search` « Rechercher », `onboarding_archives` « Archives », `onboarding_in_progress` « %1$d en cours », `onboarding_no_name` « Sans nom », `onboarding_empty` « Personne en cours pour le moment. », `onboarding_unavailable` « Le tableau ne peut pas être chargé. Vérifie la connexion et les règles Firestore. », `onboarding_move_to` « Déplacer vers », `onboarding_column_rename` « Renommer », `onboarding_column_move_left` « Déplacer à gauche », `onboarding_column_move_right` « Déplacer à droite », `onboarding_column_delete` « Supprimer », `onboarding_column_add` « Ajouter une colonne », `onboarding_column_delete_confirm` « Les %1$d personnes de cette colonne iront dans « %2$s ». », defaults `onboarding_default_column_new` « Nouvelles », `_contacted` « Contactées », `_progress` « En intégration », `_accounts` « Comptes à créer », `_done` « Intégrées », `onboarding_default_check_visit` « Visite », `onboarding_default_check_training` « Formation », `onboarding_field_first_name` « Prénom », `onboarding_field_last_name` « Nom », `onboarding_field_email` « E-mail », `onboarding_field_phone` « Téléphone ».

- [ ] **Step 6: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`.
- [ ] **Step 7: Commit** `Intégration: board with columns, cards and follow-up boxes`.

---

### Task 7: Drag and drop

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingDragLogic.kt` (pure)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingDrag.kt` (state holder, modifiers, overlay)
- Modify: `OnboardingBoard.kt`, `OnboardingCard.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingDragLogicTest.kt`

**Interfaces:**
- Produces:

```kotlin
/** Bounds in the board's own coordinates, in pixels. */
data class ColumnBounds(val columnId: String, val left: Float, val right: Float, val cardTops: List<Float>, val cardBottoms: List<Float>, val cardIds: List<String>)
data class DropTarget(val columnId: String, val index: Int)   // index among the column's cards WITHOUT the dragged one
fun dropTarget(pointerX: Float, pointerY: Float, columns: List<ColumnBounds>, draggedId: String): DropTarget?
/** Neighbours of the drop, for OnboardingService.movePerson. */
fun dropNeighbours(target: DropTarget, cards: List<OnboardingPerson>, draggedId: String): Pair<OnboardingPerson?, OnboardingPerson?>
/** Pixels per frame to scroll the board: negative near the left edge, positive near the right, 0 elsewhere. */
fun edgeScroll(pointerX: Float, viewportWidth: Float, edge: Float, maxSpeed: Float): Float
```

- [ ] **Step 1: Write the failing tests:**
  - `thePointerPicksTheColumnUnderIt`: an x inside column B returns B; an x in the gap between two columns returns the nearer one; an empty list returns null.
  - `theIndexIsTheNumberOfCardsWhoseMiddleIsAbove`: above the first card gives 0, below the last gives the card count, between the middles of cards 1 and 2 gives 2.
  - `theDraggedCardDoesNotCountInItsOwnColumn`: dragging the first card of a column over its own slot gives index 0.
  - `anEmptyColumnTakesTheCardAtIndexZero`.
  - `neighboursMatchTheIndex`: index 0 gives `(null, first)`, the end gives `(last, null)`, the middle gives both, and the dragged card is never one of them.
  - `scrollGrowsTowardsTheEdge`: 0 in the middle, `-maxSpeed` at x = 0, `+maxSpeed` at x = width, half of it at half the edge distance.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.ui.screens.onboarding.OnboardingDragLogicTest"`; expected: compilation fails.
- [ ] **Step 3: Implement the logic**, then run the tests: pass.
- [ ] **Step 4: Wire it** with `pointerInput`, no new library. Mouse: `detectDragGestures` (the touch slop keeps a plain click opening the sheet). Touch: `detectDragGesturesAfterLongPress`. Choose by the pointer type of the first down event. While dragging: the card in place is drawn at 35 % alpha; a copy follows the pointer in an overlay above the board, slightly lifted (8 dp shadow, 2 degrees of rotation); the target column takes `secondaryContainer` with a 2 dp `secondary` outline; a 2 dp `primary` line marks the slot; the board scrolls with `edgeScroll` (edge 64 dp, max 18 px per frame). On release: `movePerson` with `dropNeighbours`; on cancel or a drop outside every column, nothing is written. Disabled unless access is `EDIT`. On phone, cards reorder inside the shown column only; the "Déplacer vers" menu changes column.
- [ ] **Step 5: Run** `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`.
- [ ] **Step 6: Commit** `Intégration: cards move by drag and drop`.

---

### Task 8: The sheet, adding, archiving and deleting

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingPersonSheet.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingPersonDialogs.kt` (add, archives, delete confirmation)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingSheetLogic.kt`
- Modify: `OnboardingScreen.kt`
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingSheetLogicTest.kt`

**Interfaces:**
- Produces:

```kotlin
data class SheetField(val field: OnboardingField, val value: String)
data class SheetContent(val primary: List<SheetField>, val secondary: List<SheetField>)
/** Active fields only, in configuration order; primary ones first block, the others second. Empty secondary values are left out, empty primary ones are kept. */
fun sheetContent(person: OnboardingPerson, fields: List<OnboardingField>): SheetContent
/** "Reçue le …" line: null for a manual person. */
fun receivedAt(person: OnboardingPerson): Long?
```

- [ ] **Step 1: Write the failing tests:** `inactiveFieldsAreNotShown`; `primaryAndSecondaryKeepTheConfiguredOrder`; `anEmptyPrimaryValueStaysAnEmptySecondaryOneGoes`; `aManualPersonHasNoReceivedDate` and an imported one returns `source.receivedAt`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingSheetLogicTest"`; fails to compile. Implement; pass.
- [ ] **Step 3: The sheet**, following the mockup's Fiche tab. At 840 dp or wider: a 452 dp panel sliding in from the end side over a 32 % scrim, start corners 20 dp. Narrower: a full-screen dialog with a back arrow. Top to bottom:
  1. Initials circle (52 dp), name, the received line when there is one, a column selector (a tonal chip opening the list of columns, calling `movePerson`), a close button.
  2. The primary block: one row per field, label above value; a copy button on `EMAIL` and `PHONE`. A click on a value edits it in place and saves with `setField` on confirmation.
  3. "Suivi": one row per check with a checkbox; under a ticked one, `onboarding_checked_by` (date and name) or `onboarding_checked_on` (date only) when `by` is blank.
  4. "Autres réponses": the secondary block, in `onSurfaceVariant` for labels, absent when empty.
  5. "Note": a text field saved with `setNote` 800 ms after the last keystroke and when the sheet closes.
  6. Bottom bar: Archive, Delete.
  Opening the sheet calls `markSeen` when the person is unseen. If the person disappears while the sheet is open (deleted elsewhere), the sheet closes.
- [ ] **Step 4: Add.** The top bar button opens a dialog with one text field per active field, in order. It needs at least one non-blank value. It calls `addPerson`.
- [ ] **Step 5: Archive and delete.** Archive closes the sheet and calls `archive`. Delete asks `onboarding_delete_confirm` and calls `delete`. The footer button opens the archives dialog: full screen under 600 dp, a large rounded window otherwise (same shell as `PhotoBoothAdminDialogHost`), with a search field, and per row the name, the archive date, "Restaurer" and "Supprimer". An empty list shows `onboarding_archives_empty`.

Strings (French): `onboarding_received_on` « Reçue le %1$s », `onboarding_follow_up` « Suivi », `onboarding_other_answers` « Autres réponses », `onboarding_note` « Note », `onboarding_checked_by` « Cochée le %1$s par %2$s », `onboarding_checked_on` « Cochée le %1$s », `onboarding_archive` « Archiver », `onboarding_delete` « Supprimer », `onboarding_delete_confirm` « Supprimer %1$s ? C'est définitif. », `onboarding_restore` « Restaurer », `onboarding_archived_on` « Archivée le %1$s », `onboarding_archives_empty` « Aucune personne archivée. », `onboarding_add_title` « Ajouter une personne ».

- [ ] **Step 6: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`.
- [ ] **Step 7: Commit** `Intégration: person sheet, manual add, archives`.

---

### Task 9: The settings page

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/OnboardingSettingsContent.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingSettingsLogic.kt`
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.desktop.kt` (`DesktopSettingsNav` L88, nav items L232-234, pages L520-538)
- Modify: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.kt` (state near L1942, card after the PhotoBooth block, before L2378)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt`
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingSettingsLogicTest.kt`

**Interfaces:**
- Consumes: the service, `canEditInstitutionSettings` as computed by both settings screens.
- Produces:

```kotlin
@Composable fun OnboardingSettingsContent(viewModel: EventManagerViewModel, canEditOrganisation: Boolean, modifier: Modifier = Modifier)

// OnboardingSettingsLogic.kt
fun <T> moveItem(list: List<T>, from: Int, to: Int): List<T>                       // out-of-range indices return the list unchanged
fun addColumn(board: OnboardingBoard, name: String, id: String): OnboardingBoard? // null at the limit or for a blank name
fun addCheck(board: OnboardingBoard, name: String, id: String): OnboardingBoard?
fun removeCheck(board: OnboardingBoard, checkId: String): OnboardingBoard
fun addManualField(fields: List<OnboardingField>, label: String, id: String): List<OnboardingField>?   // CUSTOM, active, not primary, sourceKey ""
fun setTarget(fields: List<OnboardingField>, fieldId: String, target: OnboardingTarget): List<OnboardingField>  // a built-in target already used elsewhere moves here; the other field becomes CUSTOM

// EventManagerViewModel
val onboardingArchiveMonths: StateFlow<Int>
fun setOnboardingArchiveMonths(months: Int)
```

- [ ] **Step 1: Write the failing tests:** `movingKeepsEveryItem`; `aThirteenthColumnIsRefused`; `aNinthCheckIsRefused`; `aBlankNameIsRefused`; `removingACheckLeavesTheOthers`; `aManualFieldIsCustomActiveAndSecondary`; `aSixtyFirstFieldIsRefused`; `aBuiltInTargetStaysUnique`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingSettingsLogicTest"`; fails to compile. Implement; pass.
- [ ] **Step 3: The page**, with `SettingsBlock`, `SettingsRow`, `SettingsSwitchRow`, `SettingsDivider`, following the mockup's Réglages tab. It must not scroll by itself (the desktop detail area already scrolls). Blocks, in this order; "Formulaire" and "Comptes" are added by Parts 2 to 4 and do not appear yet:
  1. **Champs** (`onboarding_settings_fields`): one row per field: label (editable), a dropdown for the target (the eight built-in targets by their French names, and « Champ libre » for `CUSTOM`), a star toggling `primary`, a switch for `active`, and a delete button on fields whose `sourceKey` is blank. Last row: `onboarding_settings_field_add`. Saved with `saveFields`. Editable only when `canEditOrganisation`; otherwise every control is disabled and the block ends with the line `spaces_settings_admin_only`.
  2. **Colonnes** (`onboarding_settings_columns`): one row per column with up and down arrows (`moveItem`), rename, delete (not on the arrival column, which carries a pill `onboarding_settings_arrival`). Last row: add. Saved with `saveBoard` and `deleteColumn`, with the same confirmation as on the board.
  3. **Cases de suivi** (`onboarding_settings_checks`): chips with a remove cross and an add chip. Removing asks `onboarding_settings_check_delete_confirm`.
  4. **Données** (`onboarding_settings_data`): one row `onboarding_settings_archives_delete` with a dropdown: « Jamais », « Après 6 mois », « Après 12 mois », « Après 24 mois » (0, 6, 12, 24). Editable only when `canEditOrganisation`.
  While the service is not `loaded`, the page shows a single line `onboarding_unavailable`.
- [ ] **Step 4: Desktop.** Add `DesktopSettingsNav.Onboarding`; a nav item after PhotoBoothAdmin when `enabledSpaces.onboarding` (icon `Icons.Default.HowToReg`, title `onboarding_title`); a `DesktopSettingsCategory` calling `OnboardingSettingsContent(viewModel, canEditInstitutionSettings)`.
- [ ] **Step 5: Android.** `var showOnboardingSettings by remember { mutableStateOf(false) }`; an `ExpandableSettingsCategory` after the PhotoBooth block inside `if (enabledSpaces.onboarding)`, followed by the same 24 dp spacer.
- [ ] **Step 6: The service must be alive in settings too:** settings are part of the admin area, so `_adminPanelActive` already covers it; check it by opening the settings page directly after signing in to the admin.

Strings (French): `onboarding_settings_fields` « Champs », `onboarding_settings_field_add` « Ajouter un champ rempli à la main », `onboarding_settings_field_custom` « Champ libre », `onboarding_settings_field_primary` « En avant », `onboarding_settings_field_active` « Actif », target names `onboarding_target_full_name` « Nom complet », `onboarding_target_birth_date` « Date de naissance », `onboarding_target_age` « Âge », `onboarding_target_gender` « Genre » (the four others reuse the `onboarding_field_*` keys), `onboarding_settings_columns` « Colonnes », `onboarding_settings_arrival` « Arrivée des réponses », `onboarding_settings_checks` « Cases de suivi », `onboarding_settings_check_delete_confirm` « Retirer « %1$s » de toutes les fiches ? », `onboarding_settings_data` « Données », `onboarding_settings_archives_delete` « Supprimer les archives », `onboarding_archives_never` « Jamais », `onboarding_archives_after_months` « Après %1$d mois ».

- [ ] **Step 7: Run** `python3 scripts/check-i18n.py`, the `onboarding` tests, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`.
- [ ] **Step 8: Commit** `Intégration: settings page for fields, columns, follow-up boxes and archives`.

---

### Task 10: Whole-feature verification

**Files:** none, unless a check fails.

- [ ] **Step 1:** `./gradlew :shared:desktopTest` (whole suite): all pass except the test already failing on `main` (`FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode…`). Restore the two dylibs.
- [ ] **Step 2:** `cd firebase/tests && npm run test:rules`: all rule suites pass.
- [ ] **Step 3:** `python3 scripts/check-i18n.py`: pass. Search the new French strings for an em dash: none.
- [ ] **Step 4: Run the desktop app in the isolated test session** (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`), against the test Firebase project with rules 26 published there. Check, in light and dark, next to the mockup:
  - Espaces: the Intégration switch appears, the tab appears between Avantages and Paramètres when it is on, and disappears when it is off while the tab is open (back to the dashboard).
  - First opening creates the five columns and two checks once.
  - Add a person, move it by drag and by the menu, reorder inside a column, tick a box on the card, open the sheet, correct a value, write a note, archive, restore, delete.
  - Rename, move, add and delete a column, from the board and from the settings.
  - Review Focus 5: with the network cut before the first load, the screen says the board cannot be loaded.
  - Two app instances on the same organisation: a move on one shows on the other within a few seconds, and two different boxes ticked at the same time on the same card both stay.
- [ ] **Step 5: Android.** Install the debug build on a tablet or the emulator and on a phone-sized emulator: the tab, the pager on phone, the long-press drag on tablet, the settings card.
- [ ] **Step 6:** Report what was checked and what could not be, with screenshots of the board and the sheet in both themes.
