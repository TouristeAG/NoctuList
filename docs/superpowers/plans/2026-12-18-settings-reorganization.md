# Settings Reorganization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Group the admin settings into Association / Données / Appareil, with expandable categories on desktop and a home + pages + search layout on Android.

**Architecture:** A pure navigation model in `commonMain` describes groups, pages and children for a given variant, backend, platform and set of enabled spaces. The desktop sidebar and the Android home both render it. Both platform screens keep their single large composable and its local state; only what is displayed changes (one page at a time, selected by a `SettingsPageId`).

**Tech Stack:** Kotlin, Compose Multiplatform (desktop + Android), Compose resources (7 locales), kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-18-settings-reorganization-design.md`

## Global Constraints

- No setting is lost and no display condition changes (admin role, Firebase or Sheets, enabled spaces).
- Reduced variants (BilleterieBasic, PosBasic, CloakroomBasic, PhotoBoothBasic) keep their entries and rendering.
- New labels go in `shared/src/commonMain/composeResources/values*/strings.xml`, all 7 locales (default, es, fr, hi, la, zh-rCN, zh-rTW).
- UI copy: no em dashes, no subtitle that adds nothing.
- Animations: about 160 ms expand, about 180 ms page change, all snapped when `settingsManager.isPageAnimationsEnabled()` is false. No infinite animation.
- Never run `./gradlew --stop`. An IR lowering error means rerun the task.
- Use `/usr/bin/git`. No Claude attribution in commits.
- Work on branch `feature/settings-reorganization`.

## Review Focus

- Sheets backend: the Sync page has Connexion and Synchronisation, no Équipe, En ligne or Sauvegarde (Task 1 test).
- A page with one child or none is not expandable (Task 1 test).
- Search with accents and capitals: "equipe" finds Équipe, "RANGS" finds Noms des rangs (Task 1 test).
- A space switched off while its page is open (PhotoBooth): selection falls back to the first page instead of showing an empty page (Task 2 test for the fallback function).
- Short window: the grouped sidebar still scrolls with several categories expanded (Task 3, existing test adapted).

---

### Task 1: Navigation model

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/nav/SettingsNavModel.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/components/settings/nav/SettingsNavModelTest.kt`

**Interfaces (Produces):**

```kotlin
enum class SettingsGroupId { Association, Data, Device }
enum class SettingsPageId {
    Association, Spaces, Catalog, Email, PhotoBoothAdmin,
    Sync, Online, Maintenance,
    Appearance, Localization, ExternalReader, Announcements, About, Developer,
    Cloakroom, PhotoBooth,
}
enum class SettingsChildKind { SubPage, Anchor, Link }
enum class SettingsChildId(val kind: SettingsChildKind) {
    AssociationLogo(Anchor), AssociationRanks(Anchor), AssociationCurrency(Anchor),
    CatalogShiftTypes(Link), CatalogSalesItems(Link), CatalogVenues(Link), CatalogCloakroom(Link), CatalogGuestForms(Link),
    EmailVolunteers(Anchor), EmailGuests(Anchor), EmailSender(Anchor),
    SyncConnection(SubPage), SyncTeam(SubPage), SyncBackup(SubPage), SyncSheets(SubPage),
    OnlineSite(Anchor), OnlineFeatures(Anchor),
    MaintenanceVolunteers(Anchor), MaintenanceUpdates(Anchor), MaintenanceReset(Anchor),
    AppearanceTheme(Anchor), AppearanceAnimations(Anchor), AppearanceDisplay(Anchor),
    NfcSetup(Anchor), NfcAdvanced(Anchor),
}
data class SettingsNavPage(val id: SettingsPageId, val children: List<SettingsChildId>) {
    val expandable: Boolean get() = children.size >= 2
}
/** `id` is null for the single flat group of a reduced variant. */
data class SettingsNavGroup(val id: SettingsGroupId?, val pages: List<SettingsNavPage>)
data class SettingsNavInput(
    val variant: SettingsScreenVariant,
    val isFirebase: Boolean,
    val isDesktop: Boolean,
    val photoBoothEnabled: Boolean,
    val posEnabled: Boolean,
    val cloakroomEnabled: Boolean,
    val guestFormsEnabled: Boolean,
)
data class SettingsNavTarget(val page: SettingsPageId, val child: SettingsChildId? = null)
fun buildSettingsNav(input: SettingsNavInput): List<SettingsNavGroup>
/** First page when `current` is no longer in `groups`. */
fun resolveSettingsPage(groups: List<SettingsNavGroup>, current: SettingsPageId): SettingsPageId
/** Pages then children whose title contains `query`, ignoring case and diacritics. Blank query: empty list. */
fun searchSettingsNav(groups: List<SettingsNavGroup>, query: String, titleOf: (SettingsNavTarget) -> String): List<SettingsNavTarget>
```

Rules for `buildSettingsNav`, Full variant, in this order:

- Association: Association [Logo, Ranks, Currency], Spaces, Catalog [ShiftTypes, SalesItems if pos, Venues, Cloakroom if cloakroom, GuestForms if guestForms], Email [Volunteers, Guests, Sender], PhotoBoothAdmin if photoBooth.
- Data: Sync [Firebase: Connection, Team, Backup; Sheets: Connection, Sheets], Online (Firebase only) [Site, Features], Maintenance [Volunteers, Updates, Reset].
- Device: Appearance [Theme, Animations, Display], Localization, ExternalReader [Setup, Advanced on desktop; none on Android], Announcements, About, Developer.

Reduced variants return one group with `id = null` and no children, with exactly today's entries: CloakroomBasic → Cloakroom, ExternalReader, Announcements, Localization, About. PhotoBoothBasic → PhotoBooth, Localization, About. BilleterieBasic and PosBasic → Appearance, Email, ExternalReader, Announcements, Localization, About.

- [ ] **Step 1: Write the failing tests** in `SettingsNavModelTest`:
  - `fullFirebaseDesktopHasThreeGroupsInOrder`: group ids are `[Association, Data, Device]`; page ids per group match the lists above with all spaces on.
  - `sheetsBackendHasNoTeamOnlineOrBackup`: Sync children are `[SyncConnection, SyncSheets]`; no `Online` page.
  - `photoBoothPageFollowsTheSpace`: absent when `photoBoothEnabled = false`.
  - `catalogLinksFollowTheirConditions`: pos, cloakroom, guest forms off → `[CatalogShiftTypes, CatalogVenues]`.
  - `nfcHasNoChildrenOnAndroid`: `isDesktop = false` → ExternalReader children empty, `expandable == false`.
  - `reducedVariantsStayFlat`: for each reduced variant, one group with `id == null`, the page lists above, no children.
  - `resolveFallsBackToFirstPage`: `resolveSettingsPage(navWithoutPhotoBooth, PhotoBoothAdmin) == Association`; an existing page is returned unchanged.
  - `searchIgnoresCaseAndAccents`: with `titleOf` mapping `SyncTeam` to "Équipe" and `AssociationRanks` to "Noms des rangs", query "equipe" returns `[SettingsNavTarget(Sync, SyncTeam)]`, "RANGS" returns `[SettingsNavTarget(Association, AssociationRanks)]`, blank returns empty.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests '*SettingsNavModelTest*'`. Expected: FAIL, unresolved references.
- [ ] **Step 3: Implement** the file. Diacritics: fold with a small private map of Latin accented letters to their base letter (no `java.text.Normalizer`, this is `commonMain`).
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `Settings navigation model with groups, children and search`.

### Task 2: Labels, icons, anchors and shared nav pieces

**Files:**
- Modify: `shared/src/commonMain/composeResources/values*/strings.xml` (7 files)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/nav/SettingsNavLabels.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/nav/SettingsAnchors.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/nav/SettingsNavAnimation.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/components/settings/nav/SettingsNavLabelsTest.kt`

**Interfaces (Produces):**

```kotlin
@Composable fun settingsGroupTitle(id: SettingsGroupId): String
@Composable fun settingsPageTitle(id: SettingsPageId): String
@Composable fun settingsChildTitle(id: SettingsChildId): String
fun settingsPageIcon(id: SettingsPageId): ImageVector
fun settingsPageTitleRes(id: SettingsPageId): StringResource
fun settingsChildTitleRes(id: SettingsChildId): StringResource

/** Holds one BringIntoViewRequester per anchor of the page being shown. */
class SettingsAnchorRegistry {
    fun requester(id: SettingsChildId): BringIntoViewRequester
    suspend fun bringIntoView(id: SettingsChildId)
}
val LocalSettingsAnchors: ProvidableCompositionLocal<SettingsAnchorRegistry?>
/** Marks a block as the target of an anchor. No-op when no registry is provided. */
@Composable fun Modifier.settingsAnchor(id: SettingsChildId): Modifier
/** Small titled header that starts an anchored block inside a page. */
@Composable fun SettingsAnchorHeader(id: SettingsChildId, modifier: Modifier = Modifier)

const val SETTINGS_EXPAND_MS = 160
const val SETTINGS_PAGE_MS = 180
/** Children of a category: expandVertically + fadeIn, snapped when `animated` is false. */
@Composable fun SettingsExpand(visible: Boolean, animated: Boolean, content: @Composable () -> Unit)
/** 0f → 90f chevron rotation over SETTINGS_EXPAND_MS, snapped when `animated` is false. */
@Composable fun settingsChevronRotation(expanded: Boolean, animated: Boolean): Float
```

New string keys (French values; translate for the other 6 locales, English in default):

| Key | fr |
|---|---|
| `settings_nav_title` | Paramètres |
| `settings_group_association` | Association |
| `settings_group_data` | Données |
| `settings_group_device` | Appareil |
| `settings_nav_sync` | Synchronisation |
| `settings_nav_online` | En ligne |
| `settings_nav_catalog` | Catalogue |
| `settings_nav_email` | E-mails |
| `settings_nav_appearance` | Apparence |
| `settings_nav_localization` | Langue et dates |
| `settings_nav_about` | À propos |
| `settings_nav_developer` | Développeur |
| `settings_child_logo` | Logo |
| `settings_child_currency` | Devise et crédits |
| `settings_child_shift_types` | Types de shifts |
| `settings_child_sales_items` | Articles de vente |
| `settings_child_venues` | Lieux |
| `settings_child_guest_forms` | Formulaires guestlist |
| `settings_child_email_volunteers` | Bénévoles |
| `settings_child_email_guests` | Guests |
| `settings_child_email_sender` | Compte d'envoi |
| `settings_child_site` | Site public |
| `settings_child_features` | Fonctions |
| `settings_child_volunteers` | Bénévoles |
| `settings_child_updates` | Mises à jour |
| `settings_child_reset` | Réinitialisation |
| `settings_child_theme` | Thème |
| `settings_child_animations` | Animations |
| `settings_child_display` | Affichage |
| `settings_child_nfc_troubleshooting` | Dépannage |
| `settings_search_hint` | Rechercher un réglage |
| `settings_search_empty` | Aucun réglage ne correspond |

Reuse existing keys where the text already fits: `rank_names_title`, `sync_connection_page_title`, `sync_team_page_title`, `sync_backup_page_title`, `sync_sheets_page_title`, `settings_category_association`, `settings_category_spaces`, `settings_category_maintenance`, `settings_category_external_reader`, `settings_category_announcements`, `photobooth_mode`, `cloakroom_mode`, `cloakroom_management_title`, `desktop_nfc_setup_title`.

- [ ] **Step 1: Write the failing test** `everyPageAndChildHasALabelAndIcon`: for every `SettingsPageId` and `SettingsChildId`, `settingsPageTitleRes` / `settingsChildTitleRes` / `settingsPageIcon` return without throwing (exhaustive `when`).
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests '*SettingsNavLabelsTest*'`. Expected: FAIL.
- [ ] **Step 3: Add the strings** to all 7 files, then implement the three files. Icons: keep the ones used today per page; `Sync` → `Icons.Default.CloudSync`, `Online` → `Icons.Default.Public`.
- [ ] **Step 4: Run** the test, then `./gradlew :shared:compileKotlinDesktop`. Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `Settings nav labels, anchors and expand animation`.

### Task 3: Desktop sidebar with groups and expandable categories

**Files:**
- Create: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/DesktopSettingsSidebar.kt` (move `DesktopSettingsSidebar` out of `SettingsScreen.desktop.kt`)
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.desktop.kt`
- Modify: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/screens/DesktopSettingsSidebarScrollTest.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/screens/DesktopSettingsSidebarExpandTest.kt`

**Interfaces:**
- Consumes: everything from Tasks 1 and 2.
- Produces:

```kotlin
@Composable
internal fun DesktopSettingsSidebar(
    groups: List<SettingsNavGroup>,
    selected: SettingsNavTarget,
    expanded: Set<SettingsPageId>,
    onToggleExpanded: (SettingsPageId) -> Unit,
    onSelect: (SettingsNavTarget) -> Unit,
    animated: Boolean,
    scrollState: ScrollState = rememberScrollState(),
)
```

Behavior the screen wires:

- `DesktopSettingsNav` and `DesktopSettingsNavItem` are deleted. The screen holds `selected: SettingsNavTarget` (saveable per variant), `expanded: Set<SettingsPageId>`.
- Initial selection: first page of `buildSettingsNav(...)`; for a SubPage parent, its first child.
- `onSelect(target)`:
  - child of kind `Link` → call the matching `onNavigateTo…` callback, selection unchanged;
  - otherwise set `selected`; `expanded = setOf(target.page)` if that page is expandable, else empty; for an `Anchor` child, after the page is shown call `registry.bringIntoView(child)`; for a page without child, scroll the detail column to top.
- `onToggleExpanded` adds or removes the page without changing `selected`.
- Selection highlight: on the child row when `selected.child != null`, else on the page row.
- Row click on a SubPage parent selects its first child.
- Group title row only when `group.id != null`. Title text: `settings_nav_title`. The sidebar subtitle is dropped.
- The detail column provides `LocalSettingsAnchors` and is keyed on `selected.page` so each page starts at top.
- `DesktopSettingsCategory(section = …)` calls become checks on `selected.page` (and `selected.child` for the Sync sub-pages: `SyncConnection`, `SyncTeam`, `SyncBackup`, `SyncSheets`). Online is its own page.
- Detail header title: child title for a SubPage child, else the page title.
- `LaunchedEffect(groups)`: `selected = SettingsNavTarget(resolveSettingsPage(groups, selected.page))` when the page disappeared.
- The existing `openAssociationRequested` effect selects `SettingsNavTarget(Association, AssociationLogo)`.
- The NFC polling effect keys on `selected.page == ExternalReader`.

- [ ] **Step 1: Write the failing test** `DesktopSettingsSidebarExpandTest` with `ImageComposeScene` (same harness as the scroll test) and `animated = false`:
  - `childrenShowOnlyWhenExpanded`: with `expanded = emptySet()`, a `testTag("settings-child-SyncTeam")` node does not exist; with `expanded = setOf(Sync)` it exists. Give rows tags `settings-page-<id>`, `settings-child-<id>`, `settings-chevron-<id>`.
  - `chevronTogglesWithoutSelecting`: click on `settings-chevron-Association` calls `onToggleExpanded(Association)` and not `onSelect`.
  - `rowClickOnSubPageParentSelectsFirstChild`: click on `settings-page-Sync` calls `onSelect(SettingsNavTarget(Sync, SyncConnection))`.
  If `ImageComposeScene` cannot query tags in this project's test setup, use `runDesktopComposeUiTest` instead.
- [ ] **Step 2: Adapt** `DesktopSettingsSidebarScrollTest` to the new signature (Full Firebase desktop groups, `expanded` = all expandable pages) keeping both assertions.
- [ ] **Step 3: Run** `./gradlew :shared:desktopTest --tests '*DesktopSettingsSidebar*'`. Expected: FAIL to compile.
- [ ] **Step 4: Implement** the sidebar file and rewire the screen as listed. Children render inside `SettingsExpand`; chevron uses `settingsChevronRotation`. Child rows: 38 dp start padding, `bodySmall`, 8 dp vertical padding.
- [ ] **Step 5: Run** the two tests, then `./gradlew :shared:compileKotlinDesktop`. Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `Desktop settings sidebar with groups and expandable categories`.

### Task 4: Desktop pages tidied

**Files:**
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.desktop.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/SyncOnlinePage.kt` (anchors only)

Changes, each block starting with `SettingsAnchorHeader(id)` or carrying `Modifier.settingsAnchor(id)`:

- Association: Logo (`AssociationLogo`), rank names (`AssociationRanks`), new block `AssociationCurrency` holding the admin-only notice (when `!canEditInstitutionSettings`), `DesktopCurrencyPicker`, and `DesktopPurchaseCreditBufferSetting` (only when `enabledSpaces.pos`). In Full these leave Localization. In reduced variants Localization is unchanged.
- Email: anchors on the volunteer block, the guest block and the Gmail account block.
- Online: `OnlineSite` on the site block, `OnlineFeatures` on the features block.
- Maintenance: three headed blocks. Volunteers: view active, clean inactive. Updates: check, change sources. Reset: clear cache, factory reset, uninstall data.
- Appearance (Full): three headed blocks. Theme: `ThemeModePicker`, `ColorThemePicker`, `DesktopAdminNavLayoutPicker`. Animations: page animations toggle, `BackgroundAnimationSettingsSection`. Display: people counter, clock, statistics toggles. Reduced variants keep today's order.
- ExternalReader: `NfcSetup` and `NfcAdvanced` on the two `DesktopNfcExpandSection`; selecting the anchor also opens that section.
- About: unchanged (factory reset is already shown there only for BilleterieBasic and PosBasic).

- [ ] **Step 1: Make the changes.**
- [ ] **Step 2: Run** `./gradlew :shared:compileKotlinDesktop` then `./gradlew :shared:desktopTest`. Expected: BUILD SUCCESSFUL, no failures.
- [ ] **Step 3: Run the desktop app** with the isolated test session (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`) and check: groups, expand and collapse, each anchor scrolls to its block, Catalogue links open their screens, Devise is in Association and gone from Langue et dates, animations stop when « Animations de pages » is off.
- [ ] **Step 4: Commit** `Tidy Association, Maintenance and Appearance settings pages on desktop`.

### Task 5: Android home, pages and search

**Files:**
- Create: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/screens/AndroidSettingsHome.kt`
- Modify: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/screens/SettingsScreen.kt`

**Interfaces:**
- Consumes: Tasks 1 and 2.
- Produces:

```kotlin
@Composable
internal fun AndroidSettingsHome(
    groups: List<SettingsNavGroup>,
    localizationSummary: String,
    onOpen: (SettingsNavTarget) -> Unit,
    modifier: Modifier = Modifier,
)
@Composable
internal fun AndroidSettingsPageBar(
    page: SettingsNavPage,
    selectedChild: SettingsChildId?,
    onBack: () -> Unit,
    onChild: (SettingsChildId) -> Unit,
)
```

Behavior:

- Full variant only. State in `SettingsScreen`: `var openTarget by rememberSaveable { mutableStateOf<SettingsNavTarget?>(null) }` (null is home). Reduced variants keep the current code path.
- Home: title `settings_nav_title`, search field (`settings_search_hint`), one card per group with a small group title above it. Row: icon, page title, chevron. Secondary line only for expandable pages (children titles joined by ", ") and for Localization (`localizationSummary`, the current language name). With a non-blank query the groups are replaced by the `searchSettingsNav` results as rows ("Page" or "Page · Child"); no result shows `settings_search_empty`.
- Page: `AndroidSettingsPageBar` (back arrow + page title, then a horizontally scrollable chip row when `page.expandable` and the children are not `Link`). `BackHandler(enabled = openTarget != null) { openTarget = null }`.
- Chips: SubPage children act as tabs (selected chip filled, switches `openTarget.child`); Anchor children scroll with `registry.bringIntoView`. Opening a SubPage parent without child selects its first child.
- In Full, each `ExpandableSettingsCategory(...)` block is rendered through a new private `SettingsPageSlot(page: SettingsPageId, child: SettingsChildId? = null, …same params…)`: in Full it shows `content()` only when `openTarget` matches, with no card or title; in reduced variants it delegates to `ExpandableSettingsCategory`. Mapping of today's cards: Sync connection → (Sync, SyncConnection), Team → (Sync, SyncTeam), Online → Online, Backup → (Sync, SyncBackup), Sheets → (Sync, SyncSheets), Association, Spaces, PhotoBooth admin, Email, ExternalReader, Appearance, Announcements, Localization, Developer, Maintenance.
- Catalogue and À propos are pages of their own: move the management links and the app information block out of the Maintenance card into `Catalog` and `About` slots. Catalogue shows its links as rows.
- The former Animations card content moves into the Appearance page in Full.
- Same anchors and headed blocks as Task 4: Association (logo, ranks, currency + credit buffer moved from Localization), Email, Online, Maintenance, Appearance with app icon in Theme, seasonal animations in Animations, resolution scale in Display.
- Home ↔ page: `AnimatedContent` keyed on `openTarget?.page`, fade + 24 dp horizontal slide over `SETTINGS_PAGE_MS`, snapped when page animations are off. Each page has its own scroll state starting at top.
- `ExpandableSettingsCategory` (still used by reduced variants) wraps its content in `SettingsExpand` and rotates its chevron.
- The Full-variant header (title + subtitle) at the top of the old page is removed. The existing "open Association" request sets `openTarget = SettingsNavTarget(Association, AssociationLogo)`.
- Persisted `isCategory…Expanded` flags stay in use for reduced variants only.

- [ ] **Step 1: Implement** `AndroidSettingsHome.kt`.
- [ ] **Step 2: Rewire** `SettingsScreen.kt` as listed.
- [ ] **Step 3: Run** `./gradlew :app:compileDebugKotlin` (JDK 21). Expected: BUILD SUCCESSFUL.
- [ ] **Step 4: Run** `./gradlew :shared:desktopTest`. Expected: no failures.
- [ ] **Step 5: Commit** `Android settings as a grouped home with pages and search`.

### Task 6: Final checks

- [ ] **Step 1:** `./gradlew :shared:desktopTest`, `./gradlew :shared:compileKotlinDesktop`, `./gradlew :app:compileDebugKotlin`, one at a time. Expected: all green.
- [ ] **Step 2:** Grep the 7 `strings.xml` files: every new key is present in each.
- [ ] **Step 3:** Check on a phone or emulator: home, each page, chips, search with accents, system back, reduced variants unchanged.
