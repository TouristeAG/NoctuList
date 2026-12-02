# Add several shifts at once Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let the manual "Add shift" dialog create shifts for several volunteers in one go, with the Drive import review's cards.

**Architecture:** `DriveImportRow` gets a nullable `match` so a row can be manual. The Drive import's shared settings block and profile card become `internal` and reusable; the card hides the mention chip and match pill when `match == null`. `AddJobDialog` holds a list of rows, uses the shared block and cards, and saves one row through `onConfirm(job)` and several through `onImportJobs`.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform (Material 3), kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-02-multi-shift-add-design.md`

## Global Constraints

- New strings in all 7 locales (values, fr, es, zh-rTW, zh-rCN, la, hi) or the i18n parity check fails.
- UI copy: no em dashes, no AI-sounding phrasing, no redundant subtitles.
- Build with `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`; never `gradlew --stop`; use `/usr/bin/git`.
- Commits: no Claude co-author line.

## Review Focus

- One card only: save behaves exactly like today (single `onConfirm`, dialog closes). Covered by manual check in Task 3.
- Removing cards down to one hides the delete button; the last card can never be removed. Task 3.
- A new card copies the previous card's shift type but not its volunteer or notes. Test in Task 1.
- Orion mandate toggle evaluated per card with that card's volunteer and effective date. Reuses existing logic.
- Batch save failure keeps the dialog open and shows the error. Task 3.

---

### Task 1: Manual rows in `DriveImportRow`

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/driveimport/DriveShiftImportRows.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/driveimport/DriveShiftImportDialog.kt` (null-safe `row.match` uses)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/components/driveimport/ManualShiftRowsTest.kt`

**Interfaces:**
- Produces: `DriveImportRow.match: MentionMatch?` (default `null`), `DriveImportRow.label: String?`, `DriveImportRowFactory.manualRow(key: String, previous: DriveImportRow?, defaultDateTime: Long): DriveImportRow`.

- [ ] Test `newCardCopiesPreviousShiftTypeOnly`: previous row has volunteer, config, notes "x", shiftTime AFTER_MIDNIGHT; `manualRow("k2", previous, 1000L)` has `volunteer == null`, same `jobTypeConfig`, `notes == ""`, `dateTime == 1000L`, `match == null`.
- [ ] Test `manualRowToJobUsesSharedDate`: ready manual row `toJob("GROOVE", 5000L)` gives `date == 5000L`, `venueName == "GROOVE"`, `jobTypeName == config.name`.
- [ ] Run `:shared:desktopTest --tests '*ManualShiftRowsTest*'`, expect compile FAIL.
- [ ] Implement; update the dialog's `confidenceStyle`/`MatchConfidencePill`/`MentionChip` callers to skip when `match == null`.
- [ ] Rerun, expect PASS. Commit.

### Task 2: Reusable shared settings block and card

**Files:**
- Modify: `DriveShiftImportDialog.kt`

**Interfaces:**
- Produces: `internal fun SharedImportSettingsCard(...)` (unchanged parameters), `internal fun DriveImportProfileCard(..., canRemove: Boolean = true)`. When `row.match == null` the top row shows only the volunteer search (label `volunteer`) and, if `canRemove`, the delete button.

- [ ] Change visibility, add `canRemove`, hide mention chip + arrow + pill for manual rows.
- [ ] `:shared:compileKotlinDesktop` passes. Commit.

### Task 3: Rework `AddJobDialog`

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/JobTrackingScreen.kt` (AddJobDialog, call site at ~line 521)
- Modify: 7 `strings.xml`

**Interfaces:**
- Consumes: Task 1 factory, Task 2 composables, existing `onImportJobs(List<Job>, (Result<Int>) -> Unit)`.
- New strings: `add_shift_add_volunteer` ("Add a volunteer" / "Ajouter un bénévole"), `add_shift_confirm_count` ("Add %1$d shift(s)" / "Ajouter %1$d shift(s)").

- [ ] State: `rows` starts with one `manualRow`; venue, shared date and switch as in the import dialog; `saving` and `errorMessage`.
- [ ] Layout: Drive import entry, `SharedImportSettingsCard`, one `DriveImportProfileCard` per row (`canRemove = rows.size > 1`, duplicate warning), `OutlinedButton` with `Icons.Default.PersonAdd` "Add a volunteer".
- [ ] Confirm: enabled when all rows ready and not saving. One row: `onConfirm(job)`. Several: `onImportJobs(jobs)`; on success `onDismiss()`, on failure show the message and stay open.
- [ ] Add strings to all 7 locales. `:shared:compileKotlinDesktop` passes. Commit.

### Task 4: Verify

- [ ] Run `:shared:desktopTest --tests '*driveimport*'` and the i18n parity test.
- [ ] Launch the isolated test session, add 1 then 3 shifts, check them in the list.
