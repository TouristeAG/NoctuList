# Guest list access over a period and by shift type: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let an admin give a profile the whole temporary guest list for a date, a period or without end, and let a shift type give it automatically (the shift day or N days from it). The portal shows one list with a date choice.

**Architecture:** Manual grants keep living in `guestListGrantsJson`, with an end day and an `unlimited` flag. Shift grants are computed from jobs at publish and edit time, and a revocation entry in the JSON hides one. One pure coverage function (`GuestListCoverage`) turns all grants into covered day keys plus venues. The publisher, the edit processor and the summary page all use it. Devices publish a summary page `guestListPortal/{uid}` (schema 3) plus one page per day with content, `guestListPortalDays/{uid}_{yyyymmdd}`. The portal loads only the chosen day.

**Tech Stack:** Kotlin Multiplatform (Compose, Room), kotlinx.serialization, Firestore rules, plain ES modules portal (`webform/`), node:test.

**Spec:** `docs/superpowers/specs/2026-11-26-guest-list-periods-design.md` (read it first, along with `2026-11-21-guest-list-access-design.md` and `2026-11-22-guest-list-review-design.md`).

## Global Constraints

- Work in the worktree `.claude/worktrees/guest-list-periods`, branch `feature/guest-list-periods`. Use `/usr/bin/git`.
- Never add a `Co-Authored-By: Claude` line or any Claude attribution to commits.
- Gradle: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew …`. Never `./gradlew --stop` (shared daemons). If you hit an IR lowering error, rerun the task. Run compile and tests one Gradle call at a time (OOM otherwise).
- Kotlin tests: `./gradlew :shared:desktopTest --tests 'com.eventmanager.app.portal.<Class>'`. `FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode…` already fails on main; ignore it.
- Day key: `yyyymmdd` string of the Geneva calendar day (`DateTimeUtils.GENEVA_TIMEZONE`, same day `DateTimeUtils.getStartOfDayWithOffset(millis, x)` starts from). A day stays visible while `now < TemporaryGuestPortalProjectionBuilder.visibleUntil(dayStart, offsetHours)`.
- Room 57 → 58. Firestore rules: the file already says `NOCTULIST_RULES_VERSION = 21`, so this feature makes it **22** (the spec says v22). Update `NOCTULIST_FIRESTORE_RULES_VERSION` in `data/remote/FirestorePermissionErrors.kt`.
- `webform/` is the source; `shared/build.gradle.kts:352` copies it into `composeResources/files/webform`. Copy `firebase/firestore.rules` to `shared/src/commonMain/composeResources/files/firestore.rules` (the two are identical today), and run the Gradle copy before committing so both stay equal.
- Copy: the 7 app locales (`values`, `-es`, `-fr`, `-hi`, `-la`, `-zh-rCN`, `-zh-rTW`), the 5 portal languages in `webform/i18n.js`. No em dash, no AI-sounding phrasing. Exact French texts are in spec §10.
- Never put `Volunteer.id` or a guest `nanoId` in any web document. The day pages follow the existing guest JSON shape (`guestKey`, never `nanoId`).
- Never write `guestListAccessDays` or grants to Google Sheets.

## Review Focus

1. **A day key at the DST edge or near midnight**: a guest saved at 00:30 Geneva on 30 March must have the key of 30 March, not 29. Test in Task 1 (`dayKeyUsesGenevaCalendarDay`).
2. **A day inside a gap between two periods** (1–3 Dec and 8–10 Dec, edit on 5 Dec): the rules accept it (envelope), so the device must refuse with `NO_GRANT`. Test in Task 6 (`dayInGapIsRefused`).
3. **A shift grant revoked, then the job edited** (date moved): the revocation stays, keyed by `jobNanoId`. Test in Task 3 (`revocationSurvivesJobDateChange`).
4. **An unlimited summary that never changes**: `expiresAtMillis` must keep moving. `todayKey` in the payload changes the hash daily, so the page is rewritten daily. Test in Task 4 (`unlimitedSummaryHashChangesWithToday`).
5. **A portal browser in another time zone** sends an edit for an empty day: it must send the key it was shown, never a key computed from `Date`. Test in Task 9 (`dayKeyFromPickerNeverUsesLocalTime`).

---

### Task 1: Day keys and extended grant codec

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/GuestListDays.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/GuestListGrants.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/GuestListDaysTest.kt`, `GuestListGrantsTest.kt`

**Interfaces:**
- Produces:
  - `object GuestListDays { fun key(millis: Long): String; fun start(key: String): Long?; fun plusDays(key: String, n: Int): String; fun isVisible(key: String, now: Long, offsetHours: Int): Boolean; fun todayKey(now: Long, offsetHours: Int): String }`. `todayKey` is the earliest key still visible: yesterday's key before the offset hour, else today's.
  - `GuestListGrant` new fields: `untilDateMillis: Long = 0L`, `unlimited: Boolean = false`, `jobNanoId: String = ""`; `fun lastDayKey(): String?` (null when unlimited); `isActive` uses the last day.
  - `GuestListGrants.revokeShift(raw: String, jobNanoId: String, shiftDayMillis: Long, by: String, now: Long): String`, which adds or keeps `{id = "shift:$jobNanoId", jobNanoId, eventDateMillis = shiftDayMillis, revokedAt, revokedBy}`.
  - `GuestListGrants.revokedShiftJobs(raw: String): Set<String>`.
  - `const val SHIFT_GRANT_PREFIX = "shift:"`.

- [ ] **Step 1: Write the failing tests**
  - `dayKeyUsesGenevaCalendarDay`: `key(Geneva 2026-03-30 00:30)` == `"20260330"`; `key(Geneva 2026-12-05 23:59)` == `"20261205"`; `start("20261205")` == Geneva midnight; `start("2026-12-05")` == null.
  - `plusDaysCrossesMonthAndDst`: `plusDays("20261230", 3)` == `"20270102"`; `plusDays("20260328", 2)` == `"20260330"`.
  - `todayKeyHonoursOffset`: with offset 6, at Geneva 2026-12-06 05:00 → `"20261205"`; at 07:00 → `"20261206"`.
  - `periodGrantActiveUntilLastDay`: grant 1–10 Dec is active on 10 Dec at 23:00 and inactive on 11 Dec after `visibleUntil`.
  - `unlimitedGrantAlwaysActiveUntilRevoked`.
  - `oldSingleDayJsonStillDecodes`: a JSON without the new fields decodes with `untilDateMillis = 0`, `unlimited = false`, and `lastDayKey()` == the key of `eventDateMillis`.
  - `revokeShiftIsIdempotent`: calling it twice keeps one entry with the first `revokedAt`; `revokedShiftJobs` returns the job id.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests 'com.eventmanager.app.portal.GuestListDaysTest' --tests 'com.eventmanager.app.portal.GuestListGrantsTest'`. Expected: compile failure / FAIL.
- [ ] **Step 3: Implement.** `GuestListDays` uses a `Calendar` in `DateTimeUtils.GENEVA_TIMEZONE` (make it `internal` if it is private). `isActive` = `revokedAt == 0L && (unlimited || now < visibleUntil(start(lastDayKey())))`. `decode` keeps dropping rows with a blank id or `eventDateMillis <= 0`.
- [ ] **Step 4: Run the same command.** Expected: PASS, old `GuestListGrantsTest` cases included.
- [ ] **Step 5: Commit** `Guest list grants: day keys, periods and unlimited grants`.

### Task 2: Shift type setting `guestListAccessDays` (model, Room 58, sync, editor)

**Files:**
- Modify: `data/models/Models.kt` (`JobTypeConfig`), `data/database/EventManagerDatabase.kt` (version 58, `MIGRATION_57_58`, add it to the list near line 1876), `data/remote/GitLiveFirestoreGateway.kt:~719` (write), `data/remote/FirestoreChangeApplier.kt:~341` (read), the Sheets import path that replaces a local `JobTypeConfig` (search `GoogleSheetsService.kt:2413` callers), `ui/screens/JobTypeManagementScreen.kt` (`AddJobTypeConfigDialog`, `EditJobTypeConfigDialog`, `JobTypeDialogFields`), string resources.
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/remote/FirestoreCodecAndRulesShapeTest.kt` (or the existing job type codec test, if one exists).

**Interfaces:**
- Produces: `JobTypeConfig.guestListAccessDays: Int = 0` (0 none, 1 shift day, N days from the shift day; UI clamps to 1..3660); `const val MAX_GUEST_LIST_ACCESS_DAYS = 3660` in `Models.kt`.

- [ ] **Step 1: Write failing tests**
  - `jobTypeGuestListDaysRoundTrips`: a Firestore map with `"guestListAccessDays" to 365L` applied to an existing config gives `365`. A map without the field keeps the existing value.
  - `sheetsImportKeepsLocalGuestListDays`: a config parsed from a Sheets row, merged over a local one with `guestListAccessDays = 30`, keeps `30`. Put the merge in a small pure function, `JobTypeConfig.keepingLocalOnlyFields(local: JobTypeConfig?): JobTypeConfig`, so it can be tested.
- [ ] **Step 2: Run** the test class. Expected: FAIL.
- [ ] **Step 3: Implement.** Migration: `ALTER TABLE job_type_configs ADD COLUMN guestListAccessDays INTEGER NOT NULL DEFAULT 0`, written in the same style as `MIGRATION_56_57`. Firestore write `"guestListAccessDays" to config.guestListAccessDays`; read `intOf(data["guestListAccessDays"]) ?: existing?.guestListAccessDays ?: 0` (use the applier's own number helper). Editor: a block titled `Gère la guestlist temporaire` with three radio buttons, `Non` / `Le jour du shift` / `Pendant N jours à partir du shift`, plus a number field shown only for the third. It is shown for both benefit systems. Saving the third with N < 2 stores 1. Add the string keys `job_type_guest_list_title`, `job_type_guest_list_none`, `job_type_guest_list_shift_day`, `job_type_guest_list_days` (`Pendant %1$d jours à partir du shift`) and `job_type_guest_list_days_field` in all 7 locales.
- [ ] **Step 4: Run** the tests, then `./gradlew :shared:compileKotlinDesktop`. Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `Shift types: setting to manage the temporary guest list`.

### Task 3: Shift grants, computed from jobs

**Files:**
- Create: `portal/ShiftGuestListGrants.kt`
- Test: `commonTest/.../portal/ShiftGuestListGrantsTest.kt`

**Interfaces:**
- Consumes: Task 1 (`GuestListGrant`, `GuestListDays`, `GuestListGrants.revokedShiftJobs`), Task 2 (`guestListAccessDays`).
- Produces: `object ShiftGuestListGrants { fun of(jobs: List<Job>, configs: List<JobTypeConfig>, grantsJson: String, offsetHours: Int): List<GuestListGrant> }`. It returns one grant per job whose type is active and has `guestListAccessDays > 0`, and that is not in `revokedShiftJobs(grantsJson)`. Each grant has `id = "shift:" + jobNanoId`, `jobNanoId`, `eventDateMillis = GuestListDays.start(key(job.date))`, `untilDateMillis = start(plusDays(key, days - 1))`, `venueName = ""` and `grantedBy = ""`. The type is matched by `job.jobTypeName` (trim, ignore case).
- Also produces `fun ShiftGuestListGrants.typeNameOf(grant: GuestListGrant, jobs: List<Job>): String?` for the app dialog.

- [ ] **Step 1: Write failing tests**
  - `shiftDayOnly`: a type with 1 day, job on 5 Dec → one grant 5–5 Dec.
  - `mandate365Days`: a job on 3 Dec 2026 with a 365-day type → until `"20271202"`.
  - `inactiveOrMissingTypeGivesNothing`, `zeroDaysGivesNothing`.
  - `revokedJobGivesNothing`: grantsJson with `revokeShift(…, job.jobNanoId, …)` → empty for that job, other jobs kept.
  - `revocationSurvivesJobDateChange`: revoke, then the same `jobNanoId` with another date → still empty.
- [ ] **Step 2: Run** `--tests 'com.eventmanager.app.portal.ShiftGuestListGrantsTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** `of` as specified.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `Guest list: grants given by shift types`.

### Task 4: Coverage and the two page builders

**Files:**
- Create: `portal/GuestListCoverage.kt`
- Modify: `portal/GuestListPortalProjection.kt` (schema 3 summary plus day pages), `portal/GuestListReviews.kt` (add `coveredOn`)
- Test: `commonTest/.../portal/GuestListCoverageTest.kt`, `GuestListPortalProjectionBuilderTest.kt` (rewrite for schema 3)

**Interfaces:**
- Consumes: Tasks 1 and 3.
- Produces:
  - `data class DayCover(val venueNames: Set<String> /* empty = all, lowercase-insensitive compare, original case kept */, val grantId: String) { fun allows(venue: String): Boolean }`.
  - `data class GuestListCoverage(val days: Map<String, DayCover> /* finite covered visible days */, val unlimited: DayCover?, val todayKey: String) { fun on(key: String): DayCover?; val isEmpty: Boolean; fun lastFiniteKey(): String? }`.
  - `GuestListCoverage.of(grants: List<GuestListGrant>, now: Long, offsetHours: Int): GuestListCoverage`. It uses active grants only and drops days that are no longer visible. `on(key)` merges the finite day and `unlimited`: the venues are joined, and empty (all venues) wins. The `grantId` comes from the first grant (by `eventDateMillis`, then id) that covers the day.
  - `GuestListCoverage.coversGuest(key: String, cover: DayCover, g: Guest): Boolean`, built on `GuestListPortalProjectionBuilder.venueOf` and `GuestListDays.key(g.temporaryEventDate)`.
  - `GuestListReviews.coveredOn(key: String, cover: DayCover, forms: List<GuestForm>, orgId: String): List<GuestForm>`. Keep `covered(grant, …)` as a thin wrapper, or remove it once Task 6 no longer uses it.
  - `GuestListPortalProjectionBuilder.SCHEMA = 3`, `DAYS_COLLECTION = "guestListPortalDays"`, `fun dayDocId(uid: String, key: String) = "${uid}_$key"`.
  - `fun buildSummary(coverage, dayKeysWithContent: List<String>, accesses, associationName, now, offsetHours): PortalProjection?`. It returns null when the coverage is empty. Payload fields: `association`, `todayKey`, `unlimited {venueNames, grantId} | null`, `ranges [{fromKey, untilKey, venueNames, grantId}]` (consecutive keys with the same venues and grant are merged), `accesses` (from venues covered anywhere; all venues if any day is all-venue), `daysWithContent`. Extra fields: `expiresAtMillis` (unlimited: `now + 400 days`; else `visibleUntil(start(lastFiniteKey))`), `coverFromKey` (= `todayKey` floor of the first covered key), `coverUntilKey` (`""` when unlimited), `coverUnlimited`.
  - `fun buildDays(coverage, guests, accesses, now, offsetHours, reviewForms, holderNames, reviewsEnabled, orgId): Map<String, PortalProjection>`, keyed by day key. Days with no covered guest and no review are absent. Payload fields: `dayKey`, `date` (start millis), `venueNames`, `grantId`, `visibleUntil`, `lists`, `guests`, `reviews`, the last three in the current shape. Extra fields: `uid` (passed in, add a `uid: String` parameter), `expiresAtMillis` = `visibleUntil`. Candidate days are the finite keys plus, when unlimited, the keys of covered guests and forms that are `>= todayKey`.

- [ ] **Step 1: Write failing tests**
  - Coverage: `pastDaysDropped`, `allVenuesWinsOverVenue`, `unionOfVenues` (unlimited A plus a one-day grant for B on the 5th → `on("…05").venueNames == {A, B}`, `on("…06") == {A}`), `revokedGrantIgnored`, `gapIsNotCovered`.
  - Builder: `summaryRangesMergeConsecutiveDays` (1–3 and 4–6 with the same venue → one range), `emptyDayHasNoPage`, `dayPageHasNoNanoIdNorQr` (the payload has no `nanoId`, no `qr`), `dayPageOnlyCoveredVenue`, `unlimitedPublishesFutureDaysWithGuestsOnly`, `unlimitedSummaryHashChangesWithToday` (the same data at `now` and `now + 1 day` gives a different `contentHash`), `envelopeFields` (`coverFromKey`, `coverUntilKey`, `coverUnlimited`).
- [ ] **Step 2: Run** both test classes. Expected: FAIL.
- [ ] **Step 3: Implement.** Remove `build`, `covers` and `effective` once Tasks 5 and 6 no longer use them. Until then they may stay, but must not appear in the final diff.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** `Guest list: coverage, summary page and day pages`.

### Task 5: Publisher writes the summary and day pages

**Files:**
- Modify: `portal/GuestPortalPublisher.kt` (`publish`, `unpublishAll`, the grant loop at lines ~103–135), `portal/VolunteerPortalService.kt:1563` (pass `snapshot.jobs`, `snapshot.configs`)
- Test: `commonTest/.../portal/GuestPortalPublisherTest.kt`

**Interfaces:**
- Consumes: Task 4 builders, Task 3 `ShiftGuestListGrants.of`.
- Produces: `publish(…, jobs: List<Job> = emptyList(), jobTypeConfigs: List<JobTypeConfig> = emptyList())`; hash keys `LIST_SUFFIX` (summary) and `"#guestListDay@$key"` per day (`const val LIST_DAY_SUFFIX = "#guestListDay@"`).

- [ ] **Step 1: Write failing tests** with the existing fake gateway:
  - `publishesSummaryAndOnlyDaysWithGuests`: the documents written are `guestListPortal/uid` and `guestListPortalDays/uid_20261205`, and nothing for the empty 6th.
  - `shiftGrantPublishesWithoutStoredGrant`: a volunteer with a portal account, no JSON, and a job of a 1-day type → a summary is published.
  - `removedGuestDeletesDayPage`: publish, delete the only guest of the day, publish again → the day doc is deleted and its hash key removed.
  - `revokedLastGrantDeletesEverything`.
  - `unpublishAllRemovesDayPages`.
  - `nextExpiryIsFirstVisibleDayEnd`.
- [ ] **Step 2: Run** `--tests 'com.eventmanager.app.portal.GuestPortalPublisherTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Per uid, build the grants from the JSON of every row of the uid plus `ShiftGuestListGrants.of(jobs of the uid's volunteers (job.volunteerId == volunteer.id), configs, that volunteer's JSON, offset)`, then compute the coverage. Write the day pages with a generalised `writePage(collection, docId, hashKey, …)`, and the summary with `daysWithContent` = keys of the built days. Delete the day docs whose hash key is not produced this pass: parse the uid and the key from the `"$orgId/$uid#guestListDay@$key"` hash keys.
- [ ] **Step 4: Run** the publisher tests. Expected: PASS. Confirm that `VolunteerPortalService` already republishes when `jobs` or `jobTypeConfigs` change (the `combine` at line ~252), which gives shift grants with no extra trigger.
- [ ] **Step 5: Commit** `Guest list: publish the summary and one page per day`.

### Task 6: Edit processor uses day keys and coverage

**Files:**
- Modify: `portal/GuestListEditProcessor.kt` (`GuestListEdit.dayKey`, `parse`, `apply`, `add`, `change`, `decide`), `portal/VolunteerPortalService.kt` (`VolunteerPortalHost`: `suspend fun jobs(): List<Job> = emptyList()`, `suspend fun jobTypeConfigs(): List<JobTypeConfig> = emptyList()`; `processListEdit` passes them), `ui/viewmodel/EventManagerViewModel.kt:3582` (host implements both from the repository)
- Test: `commonTest/.../portal/GuestListEditProcessorTest.kt`

**Interfaces:**
- Consumes: Tasks 1, 3 and 4.
- Produces: `GuestListEdit.dayKey: String`. `parse` accepts `dayKey` matching `^[0-9]{8}$` with `GuestListDays.start(dayKey) != null`. Then `eventDateMillis` = that start, and the document's `eventDateMillis` may be absent or 0. Without `dayKey`, the old path keeps working (`key(eventDateMillis)`). `apply(edit, volunteers, guests, forms, jobs: List<Job> = emptyList(), configs: List<JobTypeConfig> = emptyList())`.

- [ ] **Step 1: Write failing tests**
  - `addOnEmptyDayOfUnlimitedGrant`: DONE, and the batch date == `GuestListDays.start(key)`.
  - `dayInGapIsRefused`: grants 1–3 and 8–10 Dec, edit on the 5th → `REJECTED`/`NO_GRANT`.
  - `pastDayRefused`.
  - `revokedShiftGrantRefused`.
  - `venueOutsideUnionRefused`: cover `{A, B}`, ADD with venue C → `INVALID`. For an UPDATE of a guest at venue C → `NOT_FOUND`.
  - `addPicksTheOnlyVenue`: cover `{A}`, ADD without a venue → the list is created at A.
  - `legacyEditWithEventDateMillisStillWorks`.
  - The existing cases still pass (ENTRY_USED, ACCEPT/REJECT on a covered day).
- [ ] **Step 2: Run** `--tests 'com.eventmanager.app.portal.GuestListEditProcessorTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Holders as today, plus shift grants of the uid's volunteers. Then `coverage.on(key)`; null means `NO_GRANT`. ADD venue: `cover.venueNames.singleOrNull() ?: edit.venueName`; it must be allowed by `cover` and be an active venue (empty only if the cover is all venues). Replace `covers(grant, g)` with `coversGuest(key, cover, g)`, and `covered` with `coveredOn`.
- [ ] **Step 4: Run** the processor tests, then the whole `com.eventmanager.app.portal.*` package. Expected: PASS.
- [ ] **Step 5: Commit** `Guest list edits: check the covered day, not one grant`.

### Task 7: Firestore rules v22

**Files:**
- Modify: `firebase/firestore.rules` (lines ~616–655), its copy in `composeResources/files/firestore.rules`, `data/remote/FirestorePermissionErrors.kt:78` (22)
- Test: `firebase/tests/rules/guest-list.test.mjs`

**Interfaces:**
- Produces the shape the portal (Task 9) writes: `guestListEdits` docs may carry `dayKey`; `eventDateMillis` becomes optional.

- [ ] **Step 1: Write failing rules tests.** Seed `guestListPortal/v1` with `coverFromKey: "20261201"`, `coverUntilKey: "20261210"`, `coverUnlimited: false`, and `guestListPortalDays/v1_20261205` with `uid: "v1"` and a future `expiresAtMillis`.
  - Day page: `v1` reads it; `v2` cannot; an expired day page is refused; a day page whose id does not start with its `uid` is refused (seed `guestListPortalDays/v2_20261205` with `uid: "v1"`); `list` is refused; writes are refused.
  - Edits: `dayKey "20261205"` OK; `"20261130"` refused; `"20261211"` refused; `"2026125"` refused; an unlimited page (`coverUnlimited: true`, `coverUntilKey: ""`) accepts `"20301231"`; an edit without `dayKey` is refused (portal and devices ship together).
- [ ] **Step 2: Run** `cd firebase/tests && npm test` (or `node --test rules/guest-list.test.mjs` against running emulators). Expected: the new tests FAIL.
- [ ] **Step 3: Implement** the rules from spec §7. Add `'dayKey'` to `hasOnly`. Replace the `grantDates` check with the key comparison. Add `match /orgs/{orgId}/guestListPortalDays/{dayId}` with `get` only. Bump the header comment to 22.
- [ ] **Step 4: Run** `npm test` and `./gradlew :shared:desktopTest --tests '*FirestoreCodecAndRulesShapeTest*'`. Expected: PASS.
- [ ] **Step 5: Commit** `Rules v22: guest list day pages and day-key edits`.

### Task 8: App: grants dialog (date, period, unlimited, via shift)

**Files:**
- Modify: `ui/components/GuestListGrantsUi.kt` (`GuestListGrantsDialog`, `GrantText`, `AddGrantDialog`), `ui/viewmodel/EventManagerViewModel.kt:1642–1700` (`grantGuestListAccess`, new `shiftGuestListGrantsOf`, `revokeShiftGuestListAccess`), string resources (7 locales)

**Interfaces:**
- Consumes: Tasks 1 and 3.
- Produces:
  - `suspend fun grantGuestListAccess(holder: PortalHolder, fromMillis: Long, untilMillis: Long?, unlimited: Boolean, venueName: String): Boolean`. Use `untilMillis == null` for one date. Refuse `until < from`.
  - `fun shiftGuestListGrantsOf(holder: PortalHolder): List<Pair<GuestListGrant, String>>` (grant plus type name). Volunteers only, active grants only.
  - `suspend fun revokeShiftGuestListAccess(holder: PortalHolder, jobNanoId: String, shiftDayMillis: Long): Boolean`, which writes on the volunteer row.

- [ ] **Step 1:** Implement the VM functions. Add a unit test in `GuestListGrantsTest` for the grant JSON a period produces, if the VM builds it through a pure helper: `GuestListGrants.newGrant(id, from, until, unlimited, venue, by, at)`.
- [ ] **Step 2:** Dialog. "Accès en cours" shows manual grants, then shift grants, ordered by first day. Text forms:
  - one day: date;
  - period: `du %1$s au %2$s`;
  - unlimited: `Sans fin`;
  - shift: `Via le shift %1$s`, followed by the date or the period.
  Each line has `Retirer`. History shows past manual grants and revoked shift grants whose job still exists; expired shift grants are not listed (my call, so the history does not fill with every past shift). `AddGrantDialog` gets three choices, `Une date` / `Une période` / `Sans fin`. The period shows `Du` / `Au` pickers; `Ajouter` is disabled while `Au` is before `Du`. The venue stays optional.
- [ ] **Step 3:** Add the strings `guest_list_access_kind_date`, `_kind_period`, `_kind_unlimited`, `_from`, `_until`, `_period` (`du %1$s au %2$s`), `_unlimited` (`Sans fin`) and `_via_shift` (`Via le shift %1$s`) in all 7 locales.
- [ ] **Step 4:** Run `./gradlew :shared:compileKotlinDesktop`. Then launch the isolated test app (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`) and check the following: add a period, add an unlimited grant, see a shift line for a volunteer with a shift of a 1-day type, revoke it, and see it move to the history.
- [ ] **Step 5: Commit** `Guest list access dialog: periods, unlimited and shift grants`.

### Task 9: Portal: one list with a date choice

**Files:**
- Modify: `webform/portal-common.js` (new pure functions; `guestListOnly` takes the summary), `webform/portal.js` (`watchGuestList`, `guestListChanged`, `appendGuestLists`, `guestListSection`, `sendGuestListEdit`, the add form's venue options), `webform/i18n.js` (5 languages), `webform/portal.css` if needed
- Test: `firebase/tests/site-unit/portal-guest-list.test.mjs`

**Interfaces:**
- Consumes: the summary and day payloads from Task 4, and the edit shape from Task 7.
- Produces (exported from `portal-common.js`):
  - `coveredDayKeys(summary): string[]`, the finite keys expanded from `ranges` and `>= todayKey`, sorted.
  - `guestListDayMode(summary): "none" | "single" | "chips" | "picker" | "calendar"`. `calendar` when `unlimited`; `none` with no key; `single` with 1 key; `chips` with 2–5 keys, all `<= plusDayKey(todayKey, 13)`; otherwise `picker`.
  - `plusDayKey(key, n)` and `dayKeyLabel(key, lang)`. Both use `Date.UTC` and `timeZone: "UTC"` only.
  - `coverOn(summary, key): { venueNames, grantId } | null`, the same union rule as Kotlin `GuestListCoverage.on`.
  - `guestListOnly(available, summary)` is true when there is no other profile and `guestListDayMode(summary) !== "none"`.

- [ ] **Step 1: Write failing tests**
  - `guestListDayMode`: single, chips (3 near days), picker (6 days), picker (2 days, one 20 days away), calendar.
  - `coveredDayKeys` merges ranges and drops keys before `todayKey`.
  - `coverOn` returns the union of venues, and `[]` (all venues) wins.
  - `dayKeyFromPickerNeverUsesLocalTime`: with `process.env.TZ = "Pacific/Kiritimati"` set before the import, `plusDayKey("20261231", 1) === "20270101"` and `dayKeyLabel` shows 5 Dec for `"20261205"`.
  - The existing `guestListOnly` test is rewritten for the summary.
- [ ] **Step 2: Run** `cd firebase/tests && node --test site-unit/portal-guest-list.test.mjs`. Expected: FAIL.
- [ ] **Step 3: Implement the pure functions.**
- [ ] **Step 4: Implement the UI in `portal.js`.**
  - Watch the summary as now. Keep a `guestListDay` key, initialised to the first covered key or `todayKey`. Watch `guestListPortalDays/{uid}_{key}` with `onSnapshot`, and swap the watch when the key changes. `not-found` or a missing doc is an empty day.
  - Build the section's view object from the summary and the day page: `{ grantId, dayKey, venueName: venueNames.length === 1 ? venueNames[0] : "", venueNames, accesses filtered to venueNames, lists, guests, reviews }`, then reuse `guestListSection`.
  - Title: `Guestlist du {date}` in `single`, otherwise `Guestlist temporaire` with the day choice above. Chips show a dot on `daysWithContent`. In picker mode, previous and next go to covered keys only, and the date input refuses keys outside `coveredDayKeys`. Calendar mode allows any key `>= todayKey`. The picker component is the builder's choice (spec §11).
  - An empty day shows `Aucun invité pour ce jour` plus the add button.
  - `sendGuestListEdit` sends `dayKey: view.dayKey` and `grantId: view.grantId`, and no longer sends `eventDateMillis`. The venue options of a new list are `venueNames` when not empty.
  - Add the i18n keys `guestListTemporary`, `chooseDate`, `noGuestsThatDay`, `previousDay` and `nextDay` in the 5 languages.
- [ ] **Step 5: Run** the site-unit tests (`node --test site-unit/`). Expected: PASS.
- [ ] **Step 6: Browser check.**
  - Start the emulators and `npm run preview` (`firebase/tests`). Extend `seed.mjs` with:
    - a 3-day account;
    - an account with 1–10 Dec;
    - an unlimited account, with a day page on one future date.
  - Open the preview in the built-in browser and check each mode: chips, picker, calendar. Check an empty day, then add a guest on it. With no device running, the edit stays `PENDING` with the "En cours…" badge.
- [ ] **Step 7: Commit** `Portal: one temporary guest list with a date choice`.

### Task 10: End-to-end check and memory

- [ ] **Step 1:** Run, one call at a time:
  - `./gradlew :shared:desktopTest`;
  - `./gradlew :shared:compileKotlinDesktop`;
  - the Android compile used in this repo (`./gradlew :androidApp:compileDebugKotlin`, or whatever the release process memory names);
  - `cd firebase/tests && npm test`.
  Expected: all pass, except the known `FirebaseOrgBootstrapProbeTest` case.
- [ ] **Step 2:** Run the isolated test app against the emulators with seed data, so that a device processes edits:
  - a portal ADD on an empty day of an unlimited account is applied, and a day page appears;
  - an edit on a gap day is refused with the `NO_GRANT` message.
- [ ] **Step 3:** Check that `webform/` and `composeResources/files/webform`, and the two rules files, are identical (`diff -r`).
- [ ] **Step 4:** Update the memory file `guest-portal.md` or add `guest-list-periods.md`: branch, rules v22, Room 58, release note "rules v22 + hosting + devices together".
- [ ] **Step 5: Commit** any remaining copies, with the message `Guest list periods: sync copies`.
