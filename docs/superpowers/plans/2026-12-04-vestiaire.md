# Cloakroom (Vestiaire) Mode Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a Cloakroom mode that checks, by NFC scan at coat pickup, that a numbered card is the active card of its number for the selected venue, with an admin page to manage the cards and a POS category.

**Architecture:** One synced record per venue and number (`CloakroomCard`) in Room and in a new Firestore collection `orgs/{orgId}/cloakroomCards`. The record has two field groups with their own timestamps: the card group (active UID, former cards) and the loss group (lost date, comment). Loss actions write only the loss group, so a stale device can never put a replaced card back in service. All decisions (scan verdict, transitions, remote merge, inventory) are pure functions in `data/cloakroom`, tested without UI. Screens live in commonMain and are shared by desktop and Android.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform (Material 3), Room (manual migrations), GitLive Firestore, kotlinx.serialization, kotlin.test, Node `@firebase/rules-unit-testing`.

**Spec:** `docs/superpowers/specs/2026-12-04-vestiaire-design.md`

Path shorthands: `C/` = `shared/src/commonMain/kotlin/com/eventmanager/app/`, `D/` = `shared/src/desktopMain/kotlin/com/eventmanager/app/`, `A/` = `shared/src/androidMain/kotlin/com/eventmanager/app/`, `T/` = `shared/src/commonTest/kotlin/com/eventmanager/app/`, `VM` = `C/ui/viewmodel/EventManagerViewModel.kt`.

## Global Constraints

- Platforms: desktop and Android. Firebase backend only: nothing Cloakroom is shown when `getActiveBackendType() != BackendType.FIREBASE`. The POS category works on both backends.
- No Firestore rules change. `NOCTULIST_RULES_VERSION` stays 23. The catch-all `match /orgs/{orgId}/{document=**}` already covers `cloakroomCards`.
- Room goes from 59 to 60 with a manual migration. No destructive change to existing tables.
- All Firestore writes go through `FirebaseRemoteBackend` and the gateway, so `RequiredUpdateLock.checkWritable()` applies.
- A deactivated or lost card never shows green. A scan never needs a tap. Nothing but an explicit action on one number can mark a card lost.
- Result screen stays 10 s (`CLOAKROOM_RESULT_VISIBLE_MS = 10_000L`), then returns to waiting. A new scan replaces it and replays the animation.
- Code identifiers use the root `Cloakroom`. The POS enum value is `VESTIAIRE`.
- New strings in all 7 locales (values, fr, es, zh-rTW, zh-rCN, la, hi), in Compose resources and, where used through `R.string`, in `app/src/main/res`. `python3 scripts/check-i18n.py` must pass. No `\'` in Compose strings.
- UI copy: no em dashes, no AI-sounding phrasing, no subtitle that repeats its title.
- Build with `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`. One Gradle call at a time. Never `gradlew --stop`. An "IR lowering" error means rerun. Use `/usr/bin/git`.
- Commits: no Claude co-author line. Work on a branch `cloakroom-mode`, not on `main`.
- Known pre-existing failure on main: `FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode…`.

Commands used below:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :shared:desktopTest --tests '*Cloakroom*'
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :shared:compileKotlinDesktop
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:compileDebugKotlin
python3 scripts/check-i18n.py
```

## Review Focus

- Corrupt stored JSON (former cards, inventory): decoding returns an empty value, the screen still opens. Tests in Task 2 and Task 5.
- Number range input: `from > to`, zero, negative, above 9999, more than 1000 at once, numbers that already exist. Test in Task 2.
- Manual UID entry with separators, lower case, odd length or non-hex text: normalized or refused, never stored as typed. Test in Task 2.
- A venue renamed or deleted after its cards were created: its cards stay visible and deletable in the admin page under the old name. Test in Task 5.
- Lost-card number field: empty, letters, a number from another venue, a number without card, a number already lost. Test in Task 2.
- A short (4-byte) read that fits two stored cards: never green. Test in Task 3.

---

### Task 1: Storage

**Files:**
- Create: `C/data/models/CloakroomCard.kt`, `C/data/dao/CloakroomCardDao.kt`
- Modify: `C/data/database/EventManagerDatabase.kt` (entity list, version 60, `cloakroomCardDao()`, `MIGRATION_59_60`, `ALL_MIGRATIONS`)
- Modify: `C/data/repository/EventManagerRepository.kt` (constructor, methods, `deleteAllDataForOrg`, `deleteAllDataNotInOrgs`, `backfillEmptyOrgIds`, `clearAllData`)
- Modify the four repository construction sites: `D/ui/AppRootContent.desktop.kt:234`, `A/ui/AppRootContent.kt:332`, `C/ui/screens/SetupWizardScreen.kt:411` and `:444`

**Interfaces:**
- Produces:

```kotlin
@Entity(
    tableName = "cloakroom_cards",
    indices = [Index(value = ["firebaseOrgId", "venueName", "number"], unique = true)],
)
data class CloakroomCard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val firebaseOrgId: String = "",
    val venueName: String,
    val number: Int,
    val activeUid: String = "",          // NfcUid.normalize form, "" when the number has no card
    val formerCardsJson: String = "[]",
    val lostAt: Long = 0L,               // 0 = not lost
    val lostComment: String = "",
    val createdAt: Long = 0L,
    val cardLastModified: Long = 0L,
    val lossLastModified: Long = 0L,
)
```

- DAO: `getAll(): Flow<List<CloakroomCard>>`, `getById(id: Long): CloakroomCard?`, `getByKey(orgId: String, venueName: String, number: Int): CloakroomCard?`, `getAllForOrgOnce(orgId: String): List<CloakroomCard>`, `upsert(card: CloakroomCard): Long` (`@Insert(onConflict = REPLACE)`), `delete(card: CloakroomCard)`, `deleteAll()`, `deleteAllForOrg(orgId)`, `deleteAllNotInOrgs(orgIds: List<String>)`, `backfillEmptyOrgIds(orgId: String)`.
- Repository: `getAllCloakroomCards(): Flow<List<CloakroomCard>>`, `getCloakroomCardById(id)`, `getCloakroomCardByKey(orgId, venueName, number)`, `getCloakroomCardsForOrgOnce(orgId)`, `saveCloakroomCard(card): Long`, `deleteCloakroomCard(card)`.

- [ ] Add the entity and DAO. Mirror `GuestForm` (`C/data/models/GuestForm.kt:81`) and `VenueDao` for annotations and query style.
- [ ] Add `MIGRATION_59_60` in the style of `MIGRATION_46_47` (DB:1550): `CREATE TABLE IF NOT EXISTS cloakroom_cards (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, firebaseOrgId TEXT NOT NULL DEFAULT '', venueName TEXT NOT NULL, number INTEGER NOT NULL, activeUid TEXT NOT NULL DEFAULT '', formerCardsJson TEXT NOT NULL DEFAULT '[]', lostAt INTEGER NOT NULL DEFAULT 0, lostComment TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL DEFAULT 0, cardLastModified INTEGER NOT NULL DEFAULT 0, lossLastModified INTEGER NOT NULL DEFAULT 0)` and `CREATE UNIQUE INDEX IF NOT EXISTS index_cloakroom_cards_firebaseOrgId_venueName_number ON cloakroom_cards (firebaseOrgId, venueName, number)`. Register it in `ALL_MIGRATIONS`, bump the version to 60.
- [ ] Add the repository methods and call the new DAO from the four org housekeeping functions. Pass the DAO at the four construction sites.
- [ ] Run `:shared:compileKotlinDesktop` and `:app:compileDebugKotlin`, expect success (Room KSP validates the entity).
- [ ] Launch the isolated test session (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`) on an existing version 59 database, expect the log line of migration 59→60 and no data loss. Commit.

### Task 2: Card rules

**Files:**
- Create: `C/data/cloakroom/CloakroomCardCodec.kt`, `C/data/cloakroom/CloakroomTransitions.kt`
- Test: `T/data/cloakroom/CloakroomTransitionsTest.kt`, `T/data/cloakroom/CloakroomCardCodecTest.kt`

**Interfaces:**
- Consumes: `CloakroomCard` (Task 1), `NfcUid.normalize`, `NfcUid.matches` (`C/data/nfc/NfcUid.kt`).
- Produces:

```kotlin
enum class CloakroomCardState { EMPTY, ACTIVE, LOST }
val CloakroomCard.state: CloakroomCardState      // EMPTY if activeUid blank, LOST if lostAt > 0, else ACTIVE
enum class CloakroomFormerReason { REPLACED, LOST }
@Serializable data class CloakroomFormerCard(val uid: String, val deactivatedAt: Long, val reason: String)
val CloakroomCard.formerCards: List<CloakroomFormerCard>

enum class CloakroomWriteParts { ALL, CARD, LOSS }
object CloakroomCardCodec {
    const val COLLECTION = "cloakroomCards"
    fun documentId(venueName: String, number: Int): String          // "${venueName.trim()}__$number"
    fun decodeFormer(json: String): List<CloakroomFormerCard>       // empty on blank or corrupt input
    fun encodeFormer(cards: List<CloakroomFormerCard>): String
    fun toMap(card: CloakroomCard, parts: CloakroomWriteParts): Map<String, Any?>
}

object CloakroomTransitions {
    const val MAX_NUMBER = 9999
    const val MAX_BATCH = 1000
    fun numbersToCreate(from: Int, to: Int, existing: Set<Int>): List<Int>
    fun newNumber(orgId: String, venueName: String, number: Int, now: Long): CloakroomCard
    fun assign(card: CloakroomCard, uid: String, now: Long): CloakroomCard
    fun declareLost(card: CloakroomCard, comment: String, now: Long): CloakroomCard?   // null unless ACTIVE
    fun cancelLoss(card: CloakroomCard, now: Long): CloakroomCard?                     // null unless LOST
    fun withoutFormer(card: CloakroomCard, uid: String, now: Long): CloakroomCard
    fun parseManualUid(raw: String): String?
}

sealed interface CloakroomAssignCheck {
    data object Ok : CloakroomAssignCheck
    data object Unchanged : CloakroomAssignCheck                        // uid is already the target's active card
    data class ActiveElsewhere(val owner: CloakroomCard) : CloakroomAssignCheck
    data class FormerOf(val owner: CloakroomCard) : CloakroomAssignCheck
}
fun checkCloakroomAssign(cards: List<CloakroomCard>, target: CloakroomCard, uid: String): CloakroomAssignCheck

sealed interface CloakroomLossTarget {
    data class Ok(val card: CloakroomCard) : CloakroomLossTarget
    data object NotANumber : CloakroomLossTarget
    data object UnknownNumber : CloakroomLossTarget
    data object NoCard : CloakroomLossTarget
    data object AlreadyLost : CloakroomLossTarget
}
fun findCloakroomLossTarget(venueCards: List<CloakroomCard>, numberText: String): CloakroomLossTarget
```

Rules the tests pin:
- `toMap` keys. Always `venueName`, `number`. CARD adds `activeUid`, `formerCardsJson`, `createdAt`, `cardLastModified`. LOSS adds `lostAt`, `lostComment`, `lossLastModified`. ALL is both. A LOSS map never contains `createdAt`, `activeUid` or `formerCardsJson`.
- Timestamps are monotonic: a transition sets the touched timestamp to `maxOf(now, previous + 1)`.
- `assign`: ACTIVE or LOST target moves its old UID to the former list with reason REPLACED (was ACTIVE) or LOST (was LOST); clears `lostAt` and `lostComment`; bumps both timestamps; stores `NfcUid.normalize(uid)`. If the new UID is in the target's own former list it is removed from it.
- `declareLost` and `cancelLoss` touch only `lostAt`, `lostComment` (trimmed, max 200 chars) and `lossLastModified`.
- `withoutFormer` removes every former card for which `NfcUid.matches(former.uid, uid)` and bumps `cardLastModified` only.
- `numbersToCreate`: empty when `from > to`, values clamped to `1..MAX_NUMBER`, existing numbers skipped, at most `MAX_BATCH` results (the lowest ones).
- `parseManualUid`: returns the normalized UID for 8, 14 or 20 hex characters after normalization, else null.
- `checkCloakroomAssign` compares with `NfcUid.matches` over every card of the list (all venues, same org as the target). Order: `Unchanged`, `ActiveElsewhere`, `FormerOf` (a former card of another number, or of the target itself counts as `Ok` because `assign` handles it), `Ok`.
- `findCloakroomLossTarget`: trims the text; `NotANumber` for empty or non-digits.

- [ ] Write `CloakroomCardCodecTest`:
  - `documentIdTrimsVenue`: `documentId(" Groove ", 37) == "Groove__37"`.
  - `corruptFormerJsonDecodesToEmpty`: `decodeFormer("{oops")`, `decodeFormer("")` and `decodeFormer("null")` are empty.
  - `formerRoundTrip`: encode then decode two cards gives the same list.
  - `lossMapHasNoCardFields`: keys of `toMap(card, LOSS)` are exactly `venueName, number, lostAt, lostComment, lossLastModified`.
  - `allMapHasBothGroups`: `toMap(card, ALL)` contains `createdAt`, `activeUid`, `formerCardsJson`, `cardLastModified`, `lostAt`, `lossLastModified`.
- [ ] Write `CloakroomTransitionsTest`:
  - `assignOnEmptyNumber`: state ACTIVE, former list empty, `activeUid == "04A31F229B80"` for input `"04:a3:1f:22:9b:80"`.
  - `replaceActiveCardKeepsOldAsFormer`: former list is `[old uid, REPLACED]`.
  - `replaceLostCardClearsLoss`: former reason LOST, `lostAt == 0L`, `lostComment == ""`, state ACTIVE.
  - `declareLostKeepsActiveCard`: `activeUid` and `formerCardsJson` unchanged, `cardLastModified` unchanged, `lostAt == now`, comment trimmed.
  - `declareLostRefusedOnEmptyOrLost`: null for EMPTY and for LOST.
  - `cancelLossRestoresActive`: state ACTIVE, `cardLastModified` unchanged; null when not LOST.
  - `timestampsNeverGoBack`: `assign(card.copy(cardLastModified = 5000), uid, now = 1000).cardLastModified == 5001`.
  - `numbersToCreateEdgeCases`: `(5, 1, {})` empty; `(-3, 2, {})` is `[1, 2]`; `(1, 5, {2, 4})` is `[1, 3, 5]`; `(9998, 12000, {})` is `[9998, 9999]`; `(1, 5000, {})` has size 1000 and starts at 1.
  - `parseManualUidCases`: `"04:a3:1f:22"` gives `"04A31F22"`; `"04 A3 1F 22 9B 80 11"` gives 14 characters; `"xyz"`, `"04A3"`, `"04A31F2"` give null.
  - `assignCheckCases`: same UID as target gives `Unchanged`; UID active on another number (also when stored 4 bytes and scanned 7 with the same prefix) gives `ActiveElsewhere`; UID in another number's former list gives `FormerOf`; UID in the target's own former list gives `Ok`; unseen UID gives `Ok`.
  - `lossTargetCases`: `""` and `"12a"` give `NotANumber`; `"99"` gives `UnknownNumber`; EMPTY card gives `NoCard`; LOST card gives `AlreadyLost`; `" 37 "` on an ACTIVE card gives `Ok`.
- [ ] Run `:shared:desktopTest --tests '*Cloakroom*'`, expect compile failure.
- [ ] Implement both files.
- [ ] Rerun, expect PASS. Commit.

### Task 3: Scan verdict

**Files:**
- Modify: `C/data/nfc/NfcUid.kt` (add `isExactMatch`)
- Create: `C/data/cloakroom/CloakroomScanResolver.kt`
- Test: `T/data/cloakroom/CloakroomScanResolverTest.kt`, extend `T/data/nfc/NfcUidTest.kt`

**Interfaces:**
- Consumes: Task 2 types.
- Produces:

```kotlin
// NfcUid: true when the normalized values are equal, or equal after byte reversal. No prefix rule.
fun isExactMatch(stored: String, scanned: String): Boolean

sealed interface CloakroomVerdict {
    data class Valid(val card: CloakroomCard) : CloakroomVerdict
    data class Lost(val card: CloakroomCard) : CloakroomVerdict
    data class Deactivated(val card: CloakroomCard, val former: CloakroomFormerCard) : CloakroomVerdict
    data class OtherVenue(val card: CloakroomCard) : CloakroomVerdict
    data object Unknown : CloakroomVerdict
    data object Ambiguous : CloakroomVerdict
}
object CloakroomScanResolver {
    fun resolve(cards: List<CloakroomCard>, orgId: String, venueName: String, scannedUid: String): CloakroomVerdict
}
```

Algorithm (the signature and tests do not determine it):
1. Keep cards with `firebaseOrgId == orgId`. A candidate is a card plus one stored UID of it (the active UID if not blank, or a former card) for which `NfcUid.matches(stored, scanned)`.
2. If the normalized scan is longer than 8 characters and at least one candidate is an exact match, keep only exact candidates.
3. If the remaining candidates reference more than one distinct normalized stored UID, return `Ambiguous`.
4. Otherwise return the first that exists, venue compared on trimmed names: active UID of a LOST card of this venue → `Lost`; active UID of an ACTIVE card of this venue → `Valid`; former card of this venue → `Deactivated`; any candidate of another venue → `OtherVenue`; else `Unknown`.

- [ ] Write the tests:
  - `activeCardIsValid`, `lostCardIsLostNotValid`, `formerCardIsDeactivated` (carries the former entry), `cardOfOtherVenue`, `unknownCard`.
  - `otherOrgIsUnknown`: same UID stored under another org gives `Unknown`.
  - `fullScanMatchesTruncatedStoredUid`: stored `"04AABBCC"` active, scan `"04AABBCC112233"` gives `Valid`.
  - `fullScanPrefersExactOverPrefix`: stored former `"04AABBCC"` on n°12 and active `"04AABBCC112233"` on n°40, scan `"04AABBCC112233"` gives `Valid(n°40)`.
  - `shortScanFittingTwoCardsIsAmbiguous`: active `"04AABBCC112233"` on n°40 and former `"04AABBCC998877"` on n°12, scan `"04AABBCC"` gives `Ambiguous`.
  - `shortScanFittingOneCardResolves`: only n°40 stored, scan `"04AABBCC"` gives `Valid`.
  - `blankScanIsUnknown`.
  - `NfcUidTest.exactMatchIgnoresPrefixRule`: `isExactMatch("04AABBCC", "04AABBCC112233")` is false, `isExactMatch("04aabbcc", "04:AA:BB:CC")` is true, reversed bytes are true.
- [ ] Run, expect compile failure. Implement. Rerun, expect PASS. Commit.

### Task 4: Synchronisation

**Files:**
- Create: `C/data/cloakroom/CloakroomRemoteMerge.kt`
- Modify: `C/data/remote/RemoteBackend.kt`, `SheetsRemoteBackend.kt`, `SyncCoordinator.kt`, `FirebaseRemoteBackend.kt`, `FirestoreChangeApplier.kt`, `PendingRemoteWriteQueue.kt`, `C/data/dao/PendingRemoteWriteDao.kt`
- Modify watched collection lists: `C/data/remote/GitLiveFirestoreGateway.kt:45` and `D/data/remote/DesktopFirestoreGateway.kt:64` (add `"cloakroomCards"`)
- Test: `T/data/cloakroom/CloakroomRemoteMergeTest.kt`, `T/data/remote/PendingRemoteWriteQueueMergeTest.kt`, extend `T/data/remote/FirestoreCodecAndRulesShapeTest.kt`
- Test: `firebase/tests/rules/cloakroom.test.mjs`

**Interfaces:**
- Consumes: Task 1 repository methods, Task 2 codec.
- Produces:

```kotlin
sealed interface CloakroomRemoteMerge {
    data object Keep : CloakroomRemoteMerge
    data class Upsert(val card: CloakroomCard) : CloakroomRemoteMerge
    data object DeleteLocal : CloakroomRemoteMerge
}
fun mergeRemoteCloakroomCard(local: CloakroomCard?, orgId: String, data: Map<String, Any?>): CloakroomRemoteMerge

// RemoteBackend (Sheets implementation: = Unit), passthroughs in SyncCoordinator
suspend fun afterCloakroomCardSaved(card: CloakroomCard, parts: CloakroomWriteParts)
suspend fun afterCloakroomCardDeleted(card: CloakroomCard)

// PendingRemoteWriteQueue
suspend fun pendingUpsertPayload(collection: String, documentId: String): String?   // stored payload of a queued UPSERT, else null
suspend fun discard(collection: String, documentId: String)
```

Merge rules:
- A document without a `createdAt` key is the leftover of a loss written on a deleted number. `local == null` → `Keep`; otherwise `DeleteLocal`.
- Missing or invalid `venueName` or `number` → `Keep`.
- `local == null` → `Upsert` of a new row built from every field present (numbers accepted as `Number` or numeric `String`), `firebaseOrgId = orgId`.
- Otherwise each group is taken only when strictly newer: card group (`activeUid`, `formerCardsJson`, `createdAt`, `cardLastModified`) when `remote.cardLastModified > local.cardLastModified`; loss group (`lostAt`, `lostComment`, `lossLastModified`) when `remote.lossLastModified > local.lossLastModified`. No group newer → `Keep`.

Write path in `FirebaseRemoteBackend`:
- `afterCloakroomCardSaved` sends `CloakroomCardCodec.toMap(card, parts)` to document `CloakroomCardCodec.documentId(card.venueName, card.number)` of collection `cloakroomCards`, org `card.firebaseOrgId`, through a new private `upsertMerging(collection, docId, data, orgId)`.
- `upsertMerging` behaves like `upsert` (:638) with one difference: if `pendingWrites.pendingUpsertPayload(collection, docId)` is not null, the data sent is `decodeMap(previous, targetOrg) + stamped`, and after a successful direct write the queued row is removed with `discard`. Reason: the queue keeps one row per document, so a queued loss-only write would otherwise erase a queued card write.
- `afterCloakroomCardDeleted` uses the existing `delete`.
- Do not add cloakroom cards to `pushAllLocalEntities` (:544). Add a one-line comment there: it only runs for the Sheets to Firebase migration, where no cloakroom data exists, and a bulk push of full records from a stale device would break the loss rule.
- A stale association (parts ALL or CARD) on a deleted number recreates it. This is accepted: it is a deliberate admin action. A stale loss never recreates it (merge rule 1).

Read path in `FirestoreChangeApplier`:
- `"cloakroomCards" -> applyCloakroomCard(orgId, docId, payload, repository)`: look up the local row with `getCloakroomCardByKey(orgId, venueName, number)` from the payload, call `mergeRemoteCloakroomCard`, then save, delete or do nothing. For a document without `venueName`/`number`, do nothing.
- In `applyDelete`: find the local row of that org whose `documentId(venueName, number)` equals the removed document id (via `getCloakroomCardsForOrgOnce`) and delete it.

- [ ] Write `CloakroomRemoteMergeTest`:
  - `newRemoteCardIsInserted`.
  - `staleLossOnlyDocumentIsIgnoredWhenNoLocalRow`: data from `toMap(card, LOSS)` with `local = null` gives `Keep`.
  - `lossOnlyDocumentDeletesLocalRow`: same data with a local row gives `DeleteLocal`.
  - `newerLossAppliesWithoutTouchingCard`: local `activeUid = "NEW"`, `cardLastModified = 200`; remote full map with `activeUid = "OLD"`, `cardLastModified = 100`, `lostAt = 300`, `lossLastModified = 300` gives `Upsert` with `activeUid == "NEW"`, `lostAt == 300`.
  - `olderLossIsIgnored`, `newerCardGroupReplacesCardAndFormer`, `nothingNewerKeeps`.
  - `numbersAsStringsAreAccepted`: `"number" to "37"`, `"cardLastModified" to "100"`.
- [ ] Write `PendingRemoteWriteQueueMergeTest` with the in-memory queue (`dao = null`): after `enqueueUpsert("cloakroomCards", "Groove__37", payload, "org")`, `pendingUpsertPayload` returns a non-null value; after `enqueueDelete` on the same document it returns null; `discard` empties it.
- [ ] Extend `FirestoreCodecAndRulesShapeTest`: `ruleCompatibleFirestoreMap(CloakroomCardCodec.toMap(card, ALL))` keeps `number` and the three timestamps as flat fields; the rules text still contains the catch-all `match /orgs/{orgId}/{document=**}` and does not list `'cloakroomCards'` among its exclusions.
- [ ] Write `firebase/tests/rules/cloakroom.test.mjs` in the style of `rules/portal-qr.test.mjs`: `memberReadsAndWritesCloakroomCard` (assertSucceeds set and get on `orgs/o1/cloakroomCards/Groove__37`), `outsiderIsDenied` (assertFails for both).
- [ ] Run the Kotlin tests, expect compile failure. Implement everything above.
- [ ] Rerun `:shared:desktopTest --tests '*Cloakroom*' --tests '*PendingRemoteWriteQueueMerge*' --tests '*FirestoreCodecAndRulesShape*'`, expect PASS. Run `cd firebase/tests && npm run test:rules`, expect PASS. Run `:app:compileDebugKotlin`. Commit.

### Task 5: Settings, inventory rules, ViewModel

**Files:**
- Create: `C/data/cloakroom/CloakroomVenues.kt`, `C/data/cloakroom/CloakroomInventory.kt`
- Modify: `C/data/sync/SettingsManager.kt`, `VM`
- Test: `T/data/cloakroom/CloakroomVenuesTest.kt`, `T/data/cloakroom/CloakroomInventoryTest.kt`, `T/data/sync/SettingsManagerCloakroomTest.kt`

**Interfaces:**
- Consumes: Tasks 1 to 4.
- Produces:

```kotlin
data class CloakroomVenueRef(val orgId: String, val venueName: String)
/** Active venues of [orgIds], plus venue names that only exist on cards, sorted by org then name. */
fun cloakroomVenueOptions(venues: List<VenueEntity>, cards: List<CloakroomCard>, orgIds: Set<String>): List<CloakroomVenueRef>
/** The single option that has cards, else null. */
fun defaultCloakroomVenue(options: List<CloakroomVenueRef>, cards: List<CloakroomCard>): CloakroomVenueRef?
fun List<CloakroomCard>.forVenue(ref: CloakroomVenueRef): List<CloakroomCard>   // sorted by number

@Serializable data class CloakroomInventoryAnomaly(val uid: String, val kind: String, val number: Int? = null, val at: Long)
@Serializable data class CloakroomInventory(val orgId: String, val venueName: String,
    val scanned: Set<Int> = emptySet(), val anomalies: List<CloakroomInventoryAnomaly> = emptyList())
data class CloakroomInventorySummary(val expected: Int, val scanned: Int, val missing: List<Int>,
    val lost: List<Int>, val empty: List<Int>)
object CloakroomInventoryCalc {
    fun record(inventory: CloakroomInventory, verdict: CloakroomVerdict, uid: String, now: Long): CloakroomInventory
    fun summary(inventory: CloakroomInventory, venueCards: List<CloakroomCard>): CloakroomInventorySummary
    fun encode(inventory: CloakroomInventory): String
    fun decode(json: String): CloakroomInventory?        // null on blank or corrupt input
}

// SettingsManager, per device, not institution-synced (pattern of getPosSelectedVenue / isDriveImportEnabled)
fun getCloakroomVenue(): CloakroomVenueRef?               // keys "cloakroom_venue_org", "cloakroom_venue_name"
fun setCloakroomVenue(ref: CloakroomVenueRef?)
fun isCloakroomSoundEnabled(): Boolean                    // "cloakroom_sound", default true
fun setCloakroomSoundEnabled(enabled: Boolean)
fun isCloakroomVibrationEnabled(): Boolean                // "cloakroom_vibration", default true
fun setCloakroomVibrationEnabled(enabled: Boolean)
fun isKeepScreenOnCloakroomEnabled(): Boolean             // "keep_screen_on_cloakroom", default false
fun setKeepScreenOnCloakroomEnabled(enabled: Boolean)
fun getCloakroomInventoryJson(): String                   // "cloakroom_inventory"
fun saveCloakroomInventoryJson(json: String)

// EventManagerViewModel
val cloakroomCards: StateFlow<List<CloakroomCard>>        // every row of the configured orgs
fun isCloakroomEnabled(): Boolean                         // getActiveBackendType() == BackendType.FIREBASE
fun cloakroomOrgIds(): Set<String>                        // configured org ids in ALL mode, else the active org
fun cloakroomAdminOrgId(): String                         // resolveActiveFirebaseOrgIdForWrites()
fun addCloakroomNumbers(venueName: String, from: Int, to: Int)
fun assignCloakroomCard(target: CloakroomCard, uid: String, formerOwner: CloakroomCard? = null)
fun declareCloakroomCardLost(card: CloakroomCard, comment: String)
fun cancelCloakroomLoss(card: CloakroomCard)
fun deleteCloakroomNumber(card: CloakroomCard)
```

Rules:
- `record`: `Valid` adds the card number to `scanned`; every other verdict adds one anomaly (`kind` is LOST, DEACTIVATED, OTHER_VENUE, UNKNOWN or AMBIGUOUS, `number` when the verdict has a card), deduplicated on the normalized UID.
- `summary`: `expected` counts ACTIVE cards of the venue; `scanned` counts those whose number is in `inventory.scanned`; `missing` is the rest, sorted; `lost` and `empty` list the LOST and EMPTY numbers.
- ViewModel writes follow the venue pattern (VM:4934): `viewModelScope.launch`, `rejectIfCrudSoftLocked`, errors to `_syncError`. Each one reloads the row with `repository.getCloakroomCardById` before applying a Task 2 transition, saves it, then calls `syncCoordinator?.afterCloakroomCardSaved(saved, parts)`. Parts: `addCloakroomNumbers` and `assignCloakroomCard` use ALL; declare and cancel use LOSS; the `withoutFormer` update of `formerOwner` uses CARD. `addCloakroomNumbers` uses `cloakroomAdminOrgId()` and `numbersToCreate` with the numbers already present for that venue.
- `assignCloakroomCard` does nothing unless `checkCloakroomAssign` on the current list returns `Ok`, or `FormerOf(owner)` with `formerOwner?.id == owner.id`.
- `cloakroomCards` is collected like `_salesSheetItems` (VM:2498), without the visible-org filter. Screens filter by org themselves.

- [ ] Write `CloakroomVenuesTest`: `optionsListActiveVenuesOfOrg`; `renamedVenueStaysVisible` (cards under "Old name", venue list has only "New name": both appear); `otherOrgExcluded`; `defaultIsTheOnlyVenueWithCards`; `noDefaultWhenTwoVenuesHaveCards`.
- [ ] Write `CloakroomInventoryTest`: `validScanCountsOnce` (two records of the same card, `scanned == 1`); `missingListsUnscannedActiveNumbers` (cards 1 to 5 active, 2 lost, 4 empty, scanned {1}: `expected == 3`, `missing == [3, 5]`, `lost == [2]`, `empty == [4]`); `anomalyDeduplicatedByUid`; `corruptJsonDecodesToNull` (`decode("{")`, `decode("")`); `roundTrip`.
- [ ] Write `SettingsManagerCloakroomTest` with an in-memory `AppStorage` (copy the private one from `SettingsManagerConfiguredOrgsSyncTest.kt:163`): defaults (venue null, sound true, vibration true, keep screen on false); `venueRoundTrip`; `clearingVenueReturnsNull`.
- [ ] Run, expect compile failure. Implement. Rerun, expect PASS. `:shared:compileKotlinDesktop` passes. Commit.

### Task 6: Scan feedback and keep-awake space

**Files:**
- Create: `C/platform/CloakroomScanFeedback.kt`, `D/platform/CloakroomScanFeedback.desktop.kt`, `A/platform/CloakroomScanFeedback.android.kt`
- Modify: `C/ui/components/KeepScreenAwake.kt` (enum value `Cloakroom`, both `when`s in `KeepScreenAwakePreferences`, description `when` at :231), every exhaustive `when (space)` the compiler reports (Android `SettingsScreen.kt`)

**Interfaces:**
- Produces: `expect fun playCloakroomScanFeedback(context: PlatformContext, accepted: Boolean, sound: Boolean, vibrate: Boolean)`; `KeepAwakeSpace.Cloakroom` backed by `isKeepScreenOnCloakroomEnabled`.

- [ ] Desktop actual: synthesize a tone with `javax.sound.sampled` on a daemon thread, 880 Hz for 120 ms when accepted, 220 Hz for 350 ms otherwise; swallow every exception; ignore `vibrate`.
- [ ] Android actual: `ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)` with `TONE_PROP_ACK` or `TONE_PROP_NACK`, released after the tone; vibration through the existing vibrator helpers (40 ms accepted, 250 ms otherwise); swallow every exception.
- [ ] Add `KeepAwakeSpace.Cloakroom` and the string `keep_screen_on_cloakroom_description` (see Strings).
- [ ] `:shared:compileKotlinDesktop` and `:app:compileDebugKotlin` pass. Commit.

### Task 7: Scan screen

**Files:**
- Create: `C/ui/screens/cloakroom/CloakroomScanScreen.kt`, `CloakroomResultContent.kt`, `CloakroomLostCardDialog.kt`, `CloakroomVenuePicker.kt`
- Modify: the 7 Compose `strings.xml`

**Interfaces:**
- Consumes: Tasks 2, 3, 5, 6; `NfcUidListenerEffect` and the reader-status polling as used in `C/ui/screens/PosScreen.kt:325-346` and `:688`; colours `SuccessGreen`, `ErrorRed`, `TemporaryGuestUsedAmber`, `ScannerDark` and the check animation of `C/ui/screens/BilleterieScannerUi.kt` (:52-56, :530).
- Produces:

```kotlin
const val CLOAKROOM_RESULT_VISIBLE_MS = 10_000L

@Composable
fun CloakroomScanScreen(
    viewModel: EventManagerViewModel,
    venue: CloakroomVenueRef,
    showPosButton: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPos: () -> Unit,
)
@Composable
fun CloakroomResultContent(verdict: CloakroomVerdict, onReactivate: ((CloakroomCard) -> Unit)?, modifier: Modifier = Modifier)
@Composable
fun CloakroomLostCardDialog(venueCards: List<CloakroomCard>, onDeclare: (CloakroomCard, String) -> Unit,
    onReactivate: (CloakroomCard) -> Unit, onDismiss: () -> Unit)
@Composable
fun CloakroomVenuePicker(options: List<CloakroomVenueRef>, showOrg: Boolean, onPick: (CloakroomVenueRef) -> Unit)
```

- [ ] `CloakroomResultContent`, one full-screen layout per verdict (spec 6.4):
  - `Valid`: `SuccessGreen`, bouncing `CheckCircle`, the number. The number's font size is computed in a `BoxWithConstraints` so that it fills about 55 % of the height without exceeding the width for its digit count.
  - `Deactivated`: `ErrorRed`, number with line-through, `cloakroom_card_deactivated`, then `cloakroom_replaced_on` or `cloakroom_lost_on` with the date (dd.MM).
  - `Lost`: `ErrorRed`, number with line-through, `cloakroom_card_reported_lost`, the comment if any, a `cloakroom_reactivate` button when `onReactivate != null`.
  - `OtherVenue`: `TemporaryGuestUsedAmber`, number, `cloakroom_card_other_venue` with the venue name.
  - `Unknown`: `ErrorRed`, `cloakroom_card_unknown`. `Ambiguous`: `ErrorRed`, `cloakroom_card_ambiguous`.
- [ ] `CloakroomScanScreen`:
  - State `display: Pair<Int, CloakroomVerdict>?` where the Int is a scan counter. Wrap the result in `key(counter)` so every scan, even of the same card, replays the entrance animation.
  - On each UID: `CloakroomScanResolver.resolve(cards, venue.orgId, venue.venueName, uid)`, set `display`, call `playCloakroomScanFeedback(accepted = verdict is Valid, sound and vibrate from settings)`.
  - A thin bottom bar animates from full to empty over `CLOAKROOM_RESULT_VISIBLE_MS`; at the end `display = null`. Tapping the result sets `display = null` at once.
  - `NfcUidListenerEffect(enabled = no dialog open)`. While the lost dialog or the reactivate confirmation is open, the countdown is paused and scans are ignored.
  - Waiting state: `ScannerDark`, `cloakroom_present_card`, and the reader status line exactly as PosScreen shows it (reader not connected, NFC disabled).
  - Top bar: back arrow, `cloakroom_mode` and the venue name, then `KeepScreenAwakeToggle(KeepAwakeSpace.Cloakroom)` and a settings `IconButton`.
  - Bottom left: `cloakroom_lost_card_button`. Bottom right: a compact announcement button shown when `viewModel.announcementsBilleterieSendEnabled` is true, calling `viewModel.openSendAnnouncementDialog()`, and a POS button when `showPosButton`.
  - No card for the venue: `cloakroom_no_cards_for_venue` in place of the waiting text.
  - Reactivate (from a `Lost` result or from the dialog list): confirmation `cloakroom_reactivate_confirm`, then `viewModel.cancelCloakroomLoss(card)`.
- [ ] `CloakroomLostCardDialog`: number field (numeric keyboard), comment field, confirm button `cloakroom_report_lost_confirm` enabled when `findCloakroomLossTarget` returns `Ok`; the other results show their error string under the field; below, the list of LOST cards of the venue with a `cloakroom_reactivate` action each.
- [ ] `CloakroomVenuePicker`: full-screen list of options, org name next to the venue when `showOrg`.
- [ ] Add the strings of this task in the 7 locales. `python3 scripts/check-i18n.py` passes. `:shared:compileKotlinDesktop` passes. Commit.

### Task 8: Cloakroom settings and inventory screens

**Files:**
- Create: `C/ui/screens/cloakroom/CloakroomSettingsScreen.kt`, `CloakroomInventoryScreen.kt`
- Modify: the 7 Compose `strings.xml`

**Interfaces:**
- Consumes: Tasks 5, 6, 7.
- Produces:

```kotlin
@Composable
fun CloakroomSettingsScreen(viewModel: EventManagerViewModel, venue: CloakroomVenueRef?,
    onVenueChange: (CloakroomVenueRef) -> Unit, onOpenInventory: () -> Unit, onBack: () -> Unit)
@Composable
fun CloakroomInventoryScreen(viewModel: EventManagerViewModel, venue: CloakroomVenueRef, onBack: () -> Unit)
```

- [ ] Settings: venue row opening `CloakroomVenuePicker`; switches for sound and vibration (vibration row only on Android: hide when `platformContext.isDesktop`); `KeepScreenAwakeSettingRow(KeepAwakeSpace.Cloakroom)`; an Inventory row.
- [ ] Inventory:
  - Loads `CloakroomInventoryCalc.decode(settings.getCloakroomInventoryJson())`; starts a new inventory when it is null or belongs to another venue. Saves after every scan.
  - Each scan: resolve, `record`, feedback, and a result banner at the top for 1.5 s (colour by verdict, number or message). No 10 s wait.
  - Shows `cloakroom_inventory_progress` (scanned, expected), then three lists from `summary`: missing numbers, numbers already lost or without card, unexpected cards.
  - `cloakroom_inventory_finish` with a confirmation clears the saved inventory and goes back. Nothing is written to the cards.
- [ ] Add the strings, run the i18n check and `:shared:compileKotlinDesktop`. Commit.

### Task 9: Navigation

**Files:**
- Create: `C/ui/screens/cloakroom/CloakroomFlow.kt`
- Modify: `C/ui/screens/WideWelcomeContent.kt`, `D/ui/desktop/DesktopNavigationHolder.kt`, `D/ui/AppRootContent.desktop.kt`, `A/ui/AppRootContent.kt`
- Modify: Compose strings and `app/src/main/res/values*/strings.xml` (`cloakroom_mode`)

**Interfaces:**
- Consumes: Tasks 7, 8; `PosFlow` and `performPosFlowExit` (`C/ui/screens/PosFlow.kt:22,31`); `PlatformBackHandler`.
- Produces:

```kotlin
@Composable
fun CloakroomFlow(viewModel: EventManagerViewModel, salesItems: List<SalesSheetItem>, volunteers: List<Volunteer>,
    guests: List<Guest>, onExit: () -> Unit, onFactoryResetComplete: () -> Unit)
// WideWelcomeContent gets: onCloakroomSelected: (() -> Unit)? = null
// DesktopNavigationHolder gets: showCloakroom (saver index 18), showCloakroomManagement (index 19), restored with getOrNull
```

- [ ] `CloakroomFlow`: sections Scan, Settings, Inventory, Pos held in `rememberSaveable`.
  - Venue: `settings.getCloakroomVenue()` if it is still in `cloakroomVenueOptions(venues, cards, viewModel.cloakroomOrgIds())`; else `defaultCloakroomVenue`, saved; else `CloakroomVenuePicker` before the scan screen.
  - `KeepScreenAwakeForSpace(KeepAwakeSpace.Cloakroom, active = section != Pos)`.
  - Back: Inventory → Settings → Scan → `onExit()`; Pos → `performPosFlowExit(viewModel) { section = Scan }`.
  - Opening POS: when a sales item has `SalesCategory.VESTIAIRE` in `SalesCategory.parseList(item.categories)`, call `settings.setPosSelectedCategoryName("VESTIAIRE")` first. Until Task 11 adds the enum value, compare on the string name.
  - `showPosButton` is always true.
  - `CloakroomVenuePicker` gets `showOrg = viewModel.cloakroomOrgIds().size > 1`.
- [ ] `WideWelcomeContent`: when `onCloakroomSelected != null`, add a third `WideWelcomeModeCard` (`cloakroom_mode`, `welcome_cloakroom_hint`, `Icons.Default.Checkroom`, `emphasized = false`) and raise the row's max width from 760 dp to 1140 dp.
- [ ] Desktop root: pass `onCloakroomSelected` only when `viewModel.isCloakroomEnabled()`; add `else if (showCloakroom)` next to `showTicketCheck` (:518) with `DesktopDramaticSpaceEntrance(space = Billeterie)` and `CloakroomFlow(onExit = { showCloakroom = false; showWelcome = true })`; add `!showCloakroom` to `adminSurfaceActive` (:407) and to the `DisposableEffect` test (:448); reset the flag in every place that resets `showTicketCheck` (:166, :186, :408, :727-741).
- [ ] Android root: same with a `rememberSaveable` flag `showCloakroom`; `adminSurfaceActive` (:544); reset wherever `showTicketCheck` is reset; `WelcomeScreen` gets `onCloakroomSelected: (() -> Unit)? = null`, passed to `WideWelcomeContent` on tablets and, on phones, shown as a `WelcomeSecondaryButton` (`Icons.Default.Checkroom`, `R.string.cloakroom_mode`) between POS and Admin.
- [ ] Add strings, run the i18n check, `:shared:compileKotlinDesktop` and `:app:compileDebugKotlin`.
- [ ] Manual check in the isolated test session: the third card opens the mode; back returns to the welcome screen; with the Sheets backend the card is absent. Commit.

### Task 10: Admin page

**Files:**
- Create: `C/ui/screens/CloakroomManagementScreen.kt`, `C/ui/screens/cloakroom/CloakroomAssignDialog.kt`
- Modify: `C/ui/screens/SettingsScreen.kt` (expect), `D/ui/screens/SettingsScreen.desktop.kt`, `A/ui/screens/SettingsScreen.kt`, `D/ui/AppRootContent.desktop.kt`, `A/ui/AppRootContent.kt`
- Modify: Compose strings and `app/src/main/res/values*/strings.xml` (`cloakroom_management_title`, `cloakroom_management_description`, `manage_cloakroom`)

**Interfaces:**
- Consumes: Tasks 2, 5; `VenueManagementScreen` as layout model (`C/ui/screens/VenueManagementScreen.kt:35`); `NfcUidCaptureContent` (`C/ui/components/NfcUidComponents.kt:51`).
- Produces:

```kotlin
@Composable
fun CloakroomManagementScreen(viewModel: EventManagerViewModel, onBack: () -> Unit)
@Composable
fun CloakroomAssignDialog(allCards: List<CloakroomCard>, targets: List<CloakroomCard>, chain: Boolean,
    onAssign: (target: CloakroomCard, uid: String, formerOwner: CloakroomCard?) -> Unit, onDismiss: () -> Unit)
// SettingsScreen (expect and both actuals) gets: onNavigateToCloakroomManagement: () -> Unit = {}
```

- [ ] `CloakroomManagementScreen`, header and list built like `VenueManagementScreen` (close button, title, responsive utilities):
  - Cards shown: `viewModel.cloakroomCards` filtered on `viewModel.cloakroomAdminOrgId()`.
  - Warning block at the top, shown only when a LOST card exists, title `cloakroom_cards_to_redo`. It lists every LOST card of the org regardless of the venue filter: number, venue, lost date, comment, and the actions `cloakroom_assign_new_card` and `cloakroom_reject_loss` (calls `cancelCloakroomLoss`).
  - Venue filter from `cloakroomVenueOptions(venues, cards, setOf(adminOrgId))`, first option selected by default.
  - Actions row: `cloakroom_add_numbers` (dialog with From and To, defaults 1 and 100, then `addCloakroomNumbers(venue, from, to)` and an offer to start the chain association) and `cloakroom_assign_chain`.
  - List rows: number, UID in pairs separated by spaces, state label. Row menu: replace or assign the card, report lost (comment dialog), reject the loss, delete the number (confirmation `cloakroom_delete_number_confirm`, then `deleteCloakroomNumber`).
- [ ] `CloakroomAssignDialog`:
  - Large text `cloakroom_scan_card_number` with the current target's number. `NfcUidCaptureContent` provides the scan and the manual field; a manual value goes through `CloakroomTransitions.parseManualUid` and is refused when null.
  - On a UID, call `checkCloakroomAssign(allCards, target, uid)`: `Ok` → `onAssign(target, uid, null)`; `Unchanged` → move on; `ActiveElsewhere` → show `cloakroom_error_card_active_elsewhere`, stay on the number; `FormerOf` → confirmation `cloakroom_reuse_former_confirm`, then `onAssign(target, uid, owner)`.
  - `chain = true`: `targets` starts as the EMPTY numbers from the chosen start number (a start-number field, default the first EMPTY number). After each assignment play the accepted feedback and move to the next target. Buttons `cloakroom_skip`, `cloakroom_previous`, `cloakroom_finish`. Closes itself after the last target.
  - `chain = false`: one target, closes after the assignment.
- [ ] Desktop: `DesktopManagementCard` in the Catalog section (:535), after venues, only when `viewModel.isCloakroomEnabled()` (`Icons.Default.Checkroom`, strings above); a `showCloakroomManagement` branch in the `when` at :617 with a wrapper like `DesktopVenueManagement` (:1381); clear the flag wherever `showVenueManagement` is cleared (:415, :465, :593-600, :731).
- [ ] Android: a card like the venue card (:4206) using `R.string`; route it in both `SettingsScreen` calls (:1407, :1515), in `currentScreenState` (:1272, value `"management:cloakroom"`), in the AnimatedContent branch (:1340) and the plain `when` (:1449), with a wrapper like `VenueManagementScreenWithViewModel` (:3245, with `BackHandler`); clear the flag wherever `showVenueManagement` is cleared (:551, :1003, :1087, :1143, :1231, :1248, :1423, :1531).
- [ ] Add strings, run the i18n check and both compile tasks.
- [ ] Manual check in the test session: add numbers 1 to 5, type UIDs by hand for 1 and 2, report 2 lost from the row menu, see the warning block, reject the loss, see it disappear. Commit.

### Task 11: POS category

**Files:**
- Modify: `C/data/models/Models.kt:438` (`SalesCategory`), `C/ui/screens/PosScreen.kt` (:1585, :2012), `C/ui/screens/SalesSheetItemManagementScreen.kt` (:192, :473, :656), `C/ui/components/PosStatsGraphs.kt` (:133, :270), `C/ui/screens/cloakroom/CloakroomFlow.kt`
- Modify: the 7 Compose `strings.xml` (`sales_category_vestiaire`)
- Test: `T/data/models/SalesCategoryTest.kt`

**Interfaces:**
- Produces: `SalesCategory.VESTIAIRE`, declared between `BAR` and `OTHER`.

- [ ] Test `vestiaireRoundTrips`: `SalesCategory.parseList("BAR,VESTIAIRE") == setOf(BAR, VESTIAIRE)` and `formatList` of that set contains `"VESTIAIRE"`. Test `unknownNameIsDropped`: `parseList("BAR,NOPE") == setOf(BAR)`. Run, expect compile failure.
- [ ] Add the value; fill every `when` the compiler reports: icon `Icons.Default.Checkroom`, label `sales_category_vestiaire`; add a colour to `CategoryColors` and a label branch in `PosStatsGraphs`. Check `C/data/utils/PosDashboardStats.kt:280` and `C/data/reports/PosAccountingReportBuilder.kt:110` list the new category instead of folding it into Other.
- [ ] Replace the string comparison in `CloakroomFlow` with `SalesCategory.VESTIAIRE`.
- [ ] Rerun the test, expect PASS. Run the i18n check and both compile tasks. Commit.

### Task 12: Full UID on desktop readers

**Files:**
- Modify: `C/platform/CardReaderService.kt`, `D/platform/CardReaderService.desktop.kt`, `A/platform/CardReaderService.android.kt`, `C/ui/platform/NfcUidListenerEffect.kt`, `ExternalCardReaderUidEffect.kt`, both `NfcUidListenerEffect` actuals, `D/platform/hardware/DesktopExternalNfcReader.kt`, `D/platform/hardware/DesktopPcscCardReader.kt`
- Modify: the Cloakroom callers (`CloakroomScanScreen`, `CloakroomInventoryScreen`, `CloakroomAssignDialog`)

**Interfaces:**
- Produces: `suspend fun readUid(preferFullUid: Boolean = false): UidReadResult` on `CardReaderService`; `NfcUidListenerEffect(..., preferFullUid: Boolean = false)` and the same parameter on `ExternalCardReaderUidEffect`. Default false everywhere, so guest and volunteer card reading is unchanged.

Context: Android paths already return the full UID. On desktop the reader keeps the longest plausible answer (`preferredUidResponse`), but on macOS the full-length request can fail and leave 4 bytes of a 7-byte UID (see the comment in `NfcUid.kt`).

- [ ] Thread `preferFullUid` from the composables down to `DesktopPcscCardReader.readUid`.
- [ ] In the macOS/Linux path (`readUidWiredClassic`, :675): when `preferFullUid` is true and the best answer is 4 bytes, also run the PN532 poll that the Windows path already uses as a fallback, and keep the longer UID when the 4 bytes are its prefix. Any failure of the extra poll keeps the 4-byte answer.
- [ ] Pass `preferFullUid = true` from the three Cloakroom callers (`NfcUidCaptureContent` gets the same optional parameter and forwards it).
- [ ] Both compile tasks pass. Commit.
- [ ] Manual check, to be done by the owner with real cards: the UID shown in the admin list for a card assigned on the Mac has the same length as for a card assigned on the phone. If it is still shorter on the Mac, the Task 3 rule keeps the mode safe (never green on an ambiguous read) and the finding goes back to the owner.

### Task 13: Verification

- [ ] `:shared:desktopTest`, expect only the known pre-existing failure.
- [ ] `python3 scripts/check-i18n.py`, `:shared:compileKotlinDesktop`, `:app:compileDebugKotlin`, `cd firebase/tests && npm run test:rules`.
- [ ] Isolated test session, with UIDs typed by hand in the admin page if no reader is plugged in:
  - welcome card, venue choice, waiting screen with reader status;
  - a valid card shows green with a large number, returns to waiting after 10 s, and a second scan during the display replays the animation;
  - a replaced card shows "Carte désactivée"; a card reported lost shows red with Réactiver;
  - report a loss from the scan screen with a comment, see it in the admin warning block, assign a new card, the warning goes;
  - inventory lists the right missing numbers, survives an app restart, and changes no card;
  - POS button opens the POS on the Vestiaire category and back returns to the Cloakroom.
- [ ] Offline check on two devices if available: report a loss in airplane mode, reconnect, the admin device shows it.
- [ ] Note for the release notes (spec 6.11): the update stays optional; editing a Vestiaire product from an older version drops its category.

---

## Strings

English and French. Translate the other five locales in the same plain tone. Keys marked (R) also go in `app/src/main/res`.

| Key | en | fr |
|---|---|---|
| `cloakroom_mode` (R) | Cloakroom | Vestiaire |
| `welcome_cloakroom_hint` | Check cards at pickup | Vérifier les cartes au rendu |
| `cloakroom_present_card` | Present a card | Présente une carte |
| `cloakroom_card_deactivated` | Card deactivated | Carte désactivée |
| `cloakroom_replaced_on` | Replaced on %1$s | Remplacée le %1$s |
| `cloakroom_lost_on` | Lost on %1$s | Perdue le %1$s |
| `cloakroom_card_reported_lost` | Card reported lost | Carte déclarée perdue |
| `cloakroom_reactivate` | Reactivate | Réactiver |
| `cloakroom_reactivate_confirm` | Reactivate card %1$d? | Réactiver la carte %1$d ? |
| `cloakroom_card_other_venue` | Card from %1$s | Carte de %1$s |
| `cloakroom_card_unknown` | Unknown card | Carte inconnue |
| `cloakroom_card_ambiguous` | Present the card again | Représente la carte |
| `cloakroom_lost_card_button` | Lost card | Carte perdue |
| `cloakroom_lost_dialog_title` | Report a lost card | Déclarer une carte perdue |
| `cloakroom_number_label` | Number | Numéro |
| `cloakroom_comment_label` | Comment (optional) | Commentaire (facultatif) |
| `cloakroom_report_lost_confirm` | Report lost | Déclarer perdue |
| `cloakroom_error_unknown_number` | This number does not exist here | Ce numéro n’existe pas dans ce lieu |
| `cloakroom_error_no_card` | This number has no card | Ce numéro n’a pas de carte |
| `cloakroom_error_already_lost` | This card is already reported lost | Cette carte est déjà déclarée perdue |
| `cloakroom_currently_lost` | Lost cards | Cartes perdues |
| `cloakroom_choose_venue` | Choose the venue | Choisis le lieu |
| `cloakroom_no_cards_for_venue` | No cards for this venue. Add them in Admin, Catalog and venues, Cloakroom. | Aucune carte pour ce lieu. Ajoute-les dans Admin, Catalogue et lieux, Vestiaire. |
| `cloakroom_settings_title` | Cloakroom settings | Réglages du vestiaire |
| `cloakroom_setting_venue` | Venue | Lieu |
| `cloakroom_setting_sound` | Sound on scan | Son au scan |
| `cloakroom_setting_vibration` | Vibration on scan | Vibration au scan |
| `keep_screen_on_cloakroom_description` | Keeps the screen on in the cloakroom | Garde l’écran allumé au vestiaire |
| `cloakroom_inventory` | Inventory | Inventaire |
| `cloakroom_inventory_progress` | %1$d of %2$d | %1$d sur %2$d |
| `cloakroom_inventory_missing` | Missing | Manquantes |
| `cloakroom_inventory_lost_or_empty` | Already lost or without card | Déjà perdues ou sans carte |
| `cloakroom_inventory_unexpected` | Unexpected cards | Cartes inattendues |
| `cloakroom_inventory_finish` | Finish inventory | Terminer l’inventaire |
| `cloakroom_inventory_finish_confirm` | Finish and clear this inventory? | Terminer et effacer cet inventaire ? |
| `cloakroom_management_title` (R) | Cloakroom | Vestiaire |
| `cloakroom_management_description` (R) | NFC cards of each venue | Cartes NFC de chaque lieu |
| `manage_cloakroom` (R) | Manage cards | Gérer les cartes |
| `cloakroom_cards_to_redo` | Cards to replace | Cartes à refaire |
| `cloakroom_assign_new_card` | Assign a new card | Associer une nouvelle carte |
| `cloakroom_reject_loss` | Not lost | Refuser la perte |
| `cloakroom_add_numbers` | Add numbers | Ajouter des numéros |
| `cloakroom_from` | From | De |
| `cloakroom_to` | To | À |
| `cloakroom_assign_chain` | Assign cards in a row | Associer les cartes à la chaîne |
| `cloakroom_start_number` | Start at number | Commencer au numéro |
| `cloakroom_scan_card_number` | Scan card %1$d | Scanne la carte %1$d |
| `cloakroom_skip` | Skip | Passer |
| `cloakroom_previous` | Previous | Précédent |
| `cloakroom_finish` | Finish | Terminer |
| `cloakroom_state_active` | Active | Active |
| `cloakroom_state_no_card` | No card | Sans carte |
| `cloakroom_state_lost` | Lost | Perdue |
| `cloakroom_replace_card` | Replace the card | Remplacer la carte |
| `cloakroom_delete_number` | Delete the number | Supprimer le numéro |
| `cloakroom_delete_number_confirm` | Delete number %1$d and its former cards? | Supprimer le numéro %1$d et ses anciennes cartes ? |
| `cloakroom_error_card_active_elsewhere` | This card is already number %1$d at %2$s | Cette carte est déjà le numéro %1$d à %2$s |
| `cloakroom_reuse_former_confirm` | This is a former card of number %1$d. Use it anyway? | C’est une ancienne carte du numéro %1$d. L’utiliser quand même ? |
| `cloakroom_error_invalid_uid` | This is not a valid card number | Ce n’est pas un numéro de carte valide |
| `sales_category_vestiaire` | Cloakroom | Vestiaire |

Write apostrophes the way the existing French strings do in each `strings.xml`, never as `\'` in Compose resources.
