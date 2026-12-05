# Space Toggles Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let an org admin turn the Billetterie, POS and Vestiaire spaces on or off for every device of the organisation, and hide every trace of a space that is off.

**Architecture:** Three synced institution settings (same mechanism as `GUEST_FORMS_ENABLED`) feed one `EnabledSpaces` value exposed by the ViewModel as a `StateFlow`. Every entry point (welcome cards, POS buttons in other spaces, dashboard, admin settings) collects that flow, so a change made on another device shows up live. A space that turns off while open sends the device back (POS through its normal exit path).

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform (desktop + Android), Compose resources (7 locales), kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-05-space-toggles-design.md`

## Global Constraints

- Institution keys, verbatim: `space_ticketing_enabled` (default `true`), `space_pos_enabled` (default `true`), `space_cloakroom_enabled` (default `false`).
- Billetterie and POS sync over Firebase and Sheets; `space_cloakroom_enabled` is Firebase only (in `FIREBASE_ONLY_KEYS`). The Vestiaire is available only when the backend is Firebase AND the toggle is on.
- Only `canEditSyncedInstitutionSettings(...)` may change the toggles; everyone else sees them disabled.
- Credits, balances, the web portal, the POS product category « Vestiaire », the Benefits tab and « Boissons gratuites aujourd'hui » do not change.
- No Firestore rules change, no Room migration, no version bump, no release.
- Every new string in all 7 Compose resource locales (`values`, `-fr`, `-es`, `-zh-rTW`, `-zh-rCN`, `-la`, `-hi`); `python3 scripts/check-i18n.py` must pass; no em dash (—) in UI copy.
- Tooling: use `/usr/bin/git`; never run `./gradlew --stop`; run Gradle tasks one at a time (compile and tests together ran out of memory before). An "IR lowering" error means rerun the task.
- Commits: no Co-Authored-By or Claude attribution lines.

## Review Focus

The project has no Compose UI test harness, so these are checked in Task 5 (off-screen renders and a run of the app), not by unit tests.

1. A device inside the POS (standalone, Billetterie POS section, Vestiaire POS section) when another device turns the POS off: it leaves through `performPosFlowExit` (POS session ended) and lands on the parent screen, which no longer shows a POS button.
2. A change synced from another device while the welcome screen or the admin dashboard is open: cards and POS traces appear or disappear in place, because every screen collects `enabledSpaces` instead of reading it once.
3. All three spaces off: the welcome screen shows the brand and the Admin link only, with no empty card row; the announcements send toggle is hidden.
4. Billetterie wide home with the POS off, in landscape (guest list and POS stacked next to the people counter) and in tablet portrait (side by side): the guest list card fills the slot, no empty half.
5. A Firebase org member who is not an org admin opens the Espaces page: switches are disabled and the admin-only line shows; a Sheets local admin can change Billetterie and POS and sees no Vestiaire switch.

---

### Task 1: Settings keys, SettingsManager accessors and the `EnabledSpaces` model

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/InstitutionSettings.kt` (keys, `ALL`, `FIREBASE_ONLY_KEYS`)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/SettingsManager.kt` (storage keys, accessors, `readInstitutionSettingValue`, `writeInstitutionSettingValue`)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/data/models/EnabledSpaces.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/sync/SettingsManagerSpacesTest.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/models/EnabledSpacesTest.kt`

**Interfaces:**
- Produces:
  - `InstitutionSettingsKeys.SPACE_TICKETING_ENABLED = "space_ticketing_enabled"`, `SPACE_POS_ENABLED = "space_pos_enabled"`, `SPACE_CLOAKROOM_ENABLED = "space_cloakroom_enabled"`
  - `SettingsManager.isTicketingSpaceEnabled(): Boolean` / `setTicketingSpaceEnabled(enabled: Boolean)`; same pair for `PosSpace` and `CloakroomSpace`. Setters call `touchInstitutionSettingLastModified(key)`.
  - `enum class AppSpace { TICKETING, POS, CLOAKROOM }`
  - `data class EnabledSpaces(val ticketing: Boolean, val pos: Boolean, val cloakroom: Boolean)` with `val any: Boolean` (at least one on), `val count: Int`, and in its companion: `val DEFAULT = EnabledSpaces(true, true, false)`, `fun resolve(backend: BackendType, ticketingEnabled: Boolean, posEnabled: Boolean, cloakroomEnabled: Boolean): EnabledSpaces` (cloakroom = `backend == FIREBASE && cloakroomEnabled`) and `fun from(backend: BackendType, settings: SettingsManager?): EnabledSpaces` (null settings → `DEFAULT`).

- [ ] **Step 1: Write the failing tests**

`SettingsManagerSpacesTest` (own private in-memory `AppStorage`, as in `SettingsManagerPortalQrTest`):
```kotlin
@Test fun defaultsTicketingAndPosOnCloakroomOff() {
    val s = settings()
    assertTrue(s.isTicketingSpaceEnabled()); assertTrue(s.isPosSpaceEnabled()); assertFalse(s.isCloakroomSpaceEnabled())
}
@Test fun togglesRoundTripAsInstitutionRows() {
    val s = settings()
    s.setTicketingSpaceEnabled(false); s.setPosSpaceEnabled(false); s.setCloakroomSpaceEnabled(true)
    assertEquals("false", s.rowValue(InstitutionSettingsKeys.SPACE_TICKETING_ENABLED))
    assertEquals("false", s.rowValue(InstitutionSettingsKeys.SPACE_POS_ENABLED))
    assertEquals("true", s.rowValue(InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED))
    assertTrue(s.getInstitutionSettingLastModified(InstitutionSettingsKeys.SPACE_POS_ENABLED) > 0L)
}
@Test fun togglesApplyFromAnotherDevice() {
    val s = settings()
    s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_POS_ENABLED, "false", 10L)
    s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED, "TRUE", 10L)
    assertFalse(s.isPosSpaceEnabled()); assertTrue(s.isCloakroomSpaceEnabled())
}
@Test fun untouchedDefaultsAreNotPushed() {
    val pending = settings().getInstitutionSettingRowsPendingRemotePush().map { it.key }
    assertFalse(InstitutionSettingsKeys.SPACE_POS_ENABLED in pending)
}
@Test fun keysAreSyncedAndCloakroomStaysOffSheets() {
    listOf(SPACE_TICKETING_ENABLED, SPACE_POS_ENABLED, SPACE_CLOAKROOM_ENABLED).forEach { assertTrue(it in InstitutionSettingsKeys.ALL) }
    assertTrue(InstitutionSettingsKeys.isSyncedToSheets(SPACE_TICKETING_ENABLED))
    assertTrue(InstitutionSettingsKeys.isSyncedToSheets(SPACE_POS_ENABLED))
    assertFalse(InstitutionSettingsKeys.isSyncedToSheets(SPACE_CLOAKROOM_ENABLED))
}
```
`EnabledSpacesTest`:
```kotlin
@Test fun cloakroomNeedsFirebase() {
    assertFalse(EnabledSpaces.resolve(BackendType.SHEETS, true, true, true).cloakroom)
    assertTrue(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, true).cloakroom)
}
@Test fun anyAndCount() {
    assertFalse(EnabledSpaces(false, false, false).any)
    assertEquals(2, EnabledSpaces(true, false, true).count)
}
@Test fun defaultIsTicketingAndPos() = assertEquals(EnabledSpaces(true, true, false), EnabledSpaces.DEFAULT)
```

- [ ] **Step 2: Run them and see them fail**

Run: `./gradlew :shared:desktopTest --tests '*SpacesTest*' --tests '*EnabledSpacesTest*'`
Expected: compilation failure (unresolved `isTicketingSpaceEnabled`, `EnabledSpaces`).

- [ ] **Step 3: Implement**

Keys next to `ANNOUNCEMENTS_NON_ADMIN_SEND_ENABLED` with a one-line KDoc each; add the three to `ALL`, `SPACE_CLOAKROOM_ENABLED` to `FIREBASE_ONLY_KEYS`. In `SettingsManager`, follow the `GUEST_FORMS_ENABLED` pattern exactly (storage key string = institution key, read as `toString()`, write with `value.trim().equals("true", ignoreCase = true)`). `EnabledSpaces.kt` holds `AppSpace`, `EnabledSpaces` and `from(...)`.

- [ ] **Step 4: Run the tests and see them pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

`/usr/bin/git add` the five files; message: `Spaces: synced on/off settings for Billetterie, POS and Vestiaire`.

---

### Task 2: ViewModel state and the « Espaces » settings page

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt` (state next to `_announcementsBilleterieSendEnabled` ~line 1028; publish in the refresh block ~line 7687; `isCloakroomEnabled()` ~line 4958)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/SpacesSettingsContent.kt`
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.desktop.kt` (enum `DesktopSettingsNav`, nav list after Association, new `DesktopSettingsCategory`)
- Modify: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.kt` (new `ExpandableSettingsCategory` right after Association, Full variant only)
- Modify: `shared/src/commonMain/composeResources/values*/strings.xml` (7 files)

**Interfaces:**
- Consumes: Task 1 accessors, `EnabledSpaces`, `AppSpace`.
- Produces:
  - `EventManagerViewModel.enabledSpaces: StateFlow<EnabledSpaces>` (initial value `EnabledSpaces.from(getActiveBackendType(), settingsManagerCached)`)
  - `EventManagerViewModel.setSpaceEnabled(space: AppSpace, enabled: Boolean)`: writes the setting (ignores `CLOAKROOM` when not Firebase), republishes, calls `backupInstitutionSettingsToSheets()`.
  - `isCloakroomEnabled()` returns `enabledSpaces.value.cloakroom`; the Catalogue cards on both settings screens switch from this snapshot to the collected flow.
  - `@Composable fun SpacesSettingsContent(spaces: EnabledSpaces, cloakroomAvailable: Boolean, canEdit: Boolean, onChange: (AppSpace, Boolean) -> Unit)`
  - Strings: `settings_category_spaces`, `spaces_settings_intro`, `spaces_settings_admin_only`.

- [ ] **Step 1: ViewModel**

Private `publishEnabledSpaces()` recomputes from settings; call it inside `setSpaceEnabled` and in the refresh block beside `publishGuestFormSettings()`.

- [ ] **Step 2: `SpacesSettingsContent`**

A `Column`: intro text (`spaces_settings_intro`, bodyMedium, onSurfaceVariant), then `SettingsSwitchRow` for Billetterie (`ticket_check_mode` / `welcome_ticketing_hint`), POS (`pos_welcome_button` / `welcome_pos_hint`) and, only if `cloakroomAvailable`, Vestiaire (`cloakroom_mode` / `welcome_cloakroom_hint`), each `enabled = canEdit`; when `!canEdit`, a bodySmall line `spaces_settings_admin_only` in primary colour (same look as the announcements admin-only line).

- [ ] **Step 3: Strings**

| key | en | fr |
|---|---|---|
| `settings_category_spaces` | Spaces | Espaces |
| `spaces_settings_intro` | A space that is turned off disappears from the home screen and the settings on every device of the organisation. | Un espace désactivé disparaît de l'accueil et des réglages sur tous les appareils de l'organisation. |
| `spaces_settings_admin_only` | Only an organisation admin can change the spaces. | Seul un admin de l'organisation peut changer les espaces. |

Translate into es, zh-TW, zh-CN, la, hi in the same plain style.

- [ ] **Step 4: Wire both settings screens**

Desktop: `DesktopSettingsNav.Spaces`, icon `Icons.Default.Apps`, nav item right after Association in the Full variant; the category collects `viewModel.enabledSpaces` and passes `cloakroomAvailable = isFirebaseBackend`, `canEdit = canEditInstitutionSettings`, `onChange = viewModel::setSpaceEnabled`. Android: same content inside an `ExpandableSettingsCategory` titled with `stringResource(Res.string.settings_category_spaces)`, expanded state kept in a plain `remember` (no new persisted preference).

- [ ] **Step 5: Verify**

Run, one at a time: `python3 scripts/check-i18n.py` (PASSED), `./gradlew :shared:compileKotlinDesktop`, `./gradlew :app:compileDebugKotlin`. Then `grep -n "—" ` on the 7 changed strings files' new lines returns nothing.

- [ ] **Step 6: Commit**

Message: `Spaces: admin settings page to turn spaces on or off`.

---

### Task 3: Welcome cards and leaving a space that turns off

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/WideWelcomeContent.kt` (`WideWelcomeContent`, `CompactWelcomeContent`)
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/AppRootContent.desktop.kt` (welcome wiring ~line 348, `DesktopWelcomeScreen` ~line 993, Billetterie exit)
- Modify: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/AppRootContent.kt` (welcome wiring ~line 468, `WelcomeScreen` ~line 2818, Billetterie exit)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/PosFlow.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/cloakroom/CloakroomFlow.kt`

**Interfaces:**
- Consumes: `viewModel.enabledSpaces`.
- Produces: `onTicketCheckSelected: (() -> Unit)?` and `onPosSelected: (() -> Unit)?` on `WideWelcomeContent`, `CompactWelcomeContent`, `DesktopWelcomeScreen` and Android `WelcomeScreen` (null = card hidden, like `onCloakroomSelected` today).

- [ ] **Step 1: Welcome content**

A card is shown only when its callback is non-null. Wide row max width = `380.dp * cardCount` (keeps 1140 for three and 760 for two); no row and no 36 dp spacer when `cardCount == 0`.

- [ ] **Step 2: Roots pass callbacks from the collected flow**

Both roots `collectAsState()` on `viewModel.enabledSpaces` and pass `null` for each space that is off (replaces the `viewModel.isCloakroomEnabled()` snapshot at the welcome call sites, so a synced change updates the open welcome screen).

- [ ] **Step 3: Leave a space that turns off**

- `PosFlow`: `LaunchedEffect(spaces.pos) { if (!spaces.pos) leavePos() }`. This covers the standalone POS, the Billetterie POS section and the Vestiaire POS section, through the normal `performPosFlowExit`.
- `CloakroomFlow`: `LaunchedEffect(spaces.cloakroom) { if (!spaces.cloakroom) onExit() }`.
- Roots: when `showTicketCheck && !spaces.ticketing`, run the same code as the Billetterie back-to-welcome action (desktop `DesktopBilleterieFlow` exit, Android ticket-check `onBack`).

- [ ] **Step 4: Verify**

Run, one at a time: `./gradlew :shared:compileKotlinDesktop`, `./gradlew :app:compileDebugKotlin`. Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

Message: `Spaces: welcome cards follow the settings, a space turned off sends the device back`.

---

### Task 4: Remove the POS (and other spaces) from everywhere else

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/BilleterieScreens.kt` (POS button ~line 249)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/WideBilleterieHomeScreen.kt` (POS actions ~lines 222, 268, 313)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/cloakroom/CloakroomFlow.kt` (`showPosButton = true` → POS state)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/DashboardScreen.kt` (`PosAccountingReportEntryCard`, `StatsGraphsPanel` call)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/StatsGraphsPanel.kt` and `StatsGraphCategoryLayout.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/AnnouncementsSettingsSection.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/SyncSettingsBindings.kt` and `SyncOnlinePage.kt`
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.desktop.kt` (Catalog sales items card ~line 573, credit buffer ~line 1201, announcements ~line 1140)
- Modify: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.kt` (sales items card ~line 4190, credit buffer ~line 3218, announcements)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/components/StatsGraphCategoryTest.kt`

**Interfaces:**
- Consumes: `viewModel.enabledSpaces`, `EnabledSpaces.any`.
- Produces:
  - `val StatsGraphCategory.isPos: Boolean` (true for `POS_SALES`, `POS_CREDITS`, `POS_MIX`, `POS_CUSTOMERS`)
  - `StatsGraphsPanel(..., showPos: Boolean = true, ...)`
  - `AnnouncementsSettingsContent(..., showNonAdminSend: Boolean = true, ...)`
  - `SyncSettingsBindings.ticketingSpaceEnabled: Boolean`

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun posCategoriesAreTheFourPosOnes() {
    assertEquals(
        setOf(StatsGraphCategory.POS_SALES, StatsGraphCategory.POS_CREDITS, StatsGraphCategory.POS_MIX, StatsGraphCategory.POS_CUSTOMERS),
        StatsGraphCategory.entries.filter { it.isPos }.toSet(),
    )
}
```

- [ ] **Step 2: Run it and see it fail**

Run: `./gradlew :shared:desktopTest --tests '*StatsGraphCategoryTest*'`. Expected: unresolved `isPos`.

- [ ] **Step 3: Implement the gates**

- Billetterie home (phone and wide): screens collect `viewModel.enabledSpaces` themselves and drop every POS action when `pos` is off; in the wide layouts the guest list action keeps its `weight(1f)` so it fills the slot.
- Vestiaire scan: `showPosButton = spaces.pos`.
- Dashboard: hide `PosAccountingReportEntryCard` (and its spacer) and pass `showPos = spaces.pos`; `StatsGraphsPanel` drops items whose `id.isPos` (the whole POS section and its table of contents entries) and skips the POS stats computation when `showPos` is false.
- Settings, both platforms: sales items management card and purchase credit buffer shown only when `pos`; announcements `showNonAdminSend = spaces.any`; `SyncOnlinePage` shows the « la Billetterie peut accepter ou refuser » row only when `b.ticketingSpaceEnabled`. The cloakroom management card already follows `isCloakroomEnabled()` (Task 2).

- [ ] **Step 4: Run the tests and both compiles**

Run, one at a time: `./gradlew :shared:desktopTest --tests '*StatsGraphCategoryTest*'` (PASS), `./gradlew :shared:compileKotlinDesktop`, `./gradlew :app:compileDebugKotlin`.

- [ ] **Step 5: Commit**

Message: `Spaces: a POS turned off leaves no button, report or setting behind`.

---

### Task 5: Full test suite and visual check

**Files:**
- Temporary only, never committed: an off-screen `ImageComposeScene` desktop test that writes PNGs to the scratchpad.

- [ ] **Step 1: Full desktop suite**

Run: `./gradlew :shared:desktopTest`. Expected: BUILD SUCCESSFUL, no failures (1479+ tests).

- [ ] **Step 2: Off-screen renders**

Render `WideWelcomeContent` with 3, 2, 1 and 0 cards, `CompactWelcomeContent` with 1 card, `WideBilleterieHomeScreen` landscape and `stackCounterBelowActions = true` with the POS off, and `SpacesSettingsContent` with `canEdit = false`. Look at each PNG against Review Focus 3, 4 and 5; delete the test file afterwards.

- [ ] **Step 3: Run the desktop app (isolated test session)**

`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`: in Admin, Réglages, Espaces, turn each space off and on, and check the welcome screen, the Billetterie home, the Vestiaire scan screen, the dashboard and the Catalogue page follow. Review Focus 1 (a change from another device while inside the POS) needs two devices: hand it to the owner as a manual check.

- [ ] **Step 4: Restore tracked dylibs if the run rewrote them**

Run: `/usr/bin/git status --short`; if `CameraAuthorizationEngine.dylib` or `LocalAuthenticationEngine.dylib` changed, `/usr/bin/git checkout -- <path>`.
