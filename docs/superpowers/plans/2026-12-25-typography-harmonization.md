# Typography and Header Harmonization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every screen uses one Nunito type scale from the theme and one page header with a plain back arrow.

**Architecture:** The scale lives in `ui/theme/Theme.kt` as the Material Typography (sizes, line heights, weights, tabular figures baked in). A new `ui/components/PageHeader.kt` is the only page header; `AdminPhoneHeader` delegates to it. Screens drop hand-written `fontSize`, `fontWeight` duplicates, `FontFamily.Monospace` and `TopAppBar`. A source guard test keeps it that way.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform (Material 3), desktop render tests with `ImageComposeScene`.

**Spec:** `docs/superpowers/specs/2026-12-25-typography-harmonization-design.md`

## Global Constraints

- Font: Nunito only (`rememberWideWelcomeFontFamily()`), except terminal command blocks (`CopyableTerminalBlock`, setup step commands in `setup/StepCard.kt`), PDFs, certificate, PhotoBooth overlay fonts, Android `PixelFont` easter egg, web portal/site.
- Scale (size/line sp, weight): displayLarge 64/72 Bold, displayMedium 48/56 Bold, displaySmall 34/40 Bold, headlineMedium 28/36 Bold, headlineSmall 24/32 Bold, titleLarge 22/28 Bold, titleMedium 17/24 SemiBold, titleSmall 15/20 SemiBold, bodyLarge 16/24 Normal, bodyMedium 14/20 Normal, bodySmall 13/18 Normal, labelLarge 14/20 SemiBold, labelMedium 13/16 SemiBold, labelSmall 12/16 Medium. headlineLarge = headlineMedium. Display and headline roles: `fontFeatureSettings = "tnum"`. Nothing below 12 sp.
- Back: `IconButton` 48 dp, `Icons.AutoMirrored.Filled.ArrowBack`, no background, far left, description `Res.string.back`.
- Header order of actions: space actions, keep-awake toggle, sync pill, settings gear last. No centred titles, no icon beside the title.
- Raw `TextStyle(...)` never in screens; start from a theme role.
- UI text: no em dashes, no AI-sounding phrasing; strings.xml never contains `\'`.
- Use `/usr/bin/git`. Never `gradlew --stop`. JAVA_HOME = Android Studio JBR. Commits carry no Claude co-author line.

## Review Focus

- Long titles on phone ("Vestiaire · Salle principale du sous-sol") must ellipsize on one line, not push the gear off screen: PageHeader render at 360 dp with a long title.
- Dark scenes (Cloakroom scan, PhotoBooth capture) must keep the arrow and title readable: PageHeader render with `contentColor = Color.White` on black.
- Big Billetterie numbers (clock, counter) must not grow or wrap after moving to display roles on a short wide window: compare Billetterie before/after renders.
- Screens that relied on bodySmall 12 sp in tight rows (tables in profiles, Guest-List rows) must not wrap or clip at 13 sp: compare GuestList and Volunteers renders.
- Text fields and buttons take labelLarge/bodyLarge from the theme, so baking weights must not make every input bold: TypographyScaleTest asserts bodyLarge is Normal.

---

### Task 1: Before pictures

**Files:** none changed. Output: `$SCRATCH/renders/before/`.

- [ ] **Step 1:** At commit 84439d7b1 (base), run `./gradlew :shared:desktopTest --tests '*RenderTest*'` (Billetterie, Pos, WelcomeHome, Dashboard, GuestList, Volunteers, ReportPages, AdminDialogs). Expected: BUILD SUCCESSFUL.
- [ ] **Step 2:** Copy every PNG under `shared/build/**renders*` to `$SCRATCH/renders/before/`, keeping the sub-folder names.

### Task 2: Type scale in the theme

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/theme/Theme.kt` (replace `withFontFamily` by `noctuTypography(family: FontFamily): Typography`)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/theme/Type.kt` (remove the unused default `Typography` value, keep the file for `noctuTypography`)
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/theme/TypographyScaleTest.kt`

**Interfaces:** Produces `fun noctuTypography(family: FontFamily): Typography` (in Type.kt).

- [ ] **Step 1: Failing test** `TypographyScaleTest.scaleMatchesSpec`: for `noctuTypography(FontFamily.Default)` assert each role's `fontSize`, `lineHeight`, `fontWeight` equal the Global Constraints table; `displayLarge..headlineSmall` have `fontFeatureSettings == "tnum"`; `bodyLarge.fontWeight == FontWeight.Normal`; every role `fontSize >= 12.sp`; every role's `fontFamily` is the passed family.
- [ ] **Step 2:** Run `./gradlew :shared:desktopTest --tests '*TypographyScaleTest*'`. Expected: FAIL (unresolved `noctuTypography`).
- [ ] **Step 3:** Implement `noctuTypography` in Type.kt; Theme.kt uses `remember(nunito) { noctuTypography(nunito) }`.
- [ ] **Step 4:** Rerun. Expected: PASS.
- [ ] **Step 5:** Commit "Nunito type scale in the theme".

### Task 3: One page header

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/PageHeader.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/admin/AdminSurfaces.kt` (`AdminPhoneHeader` calls `PageHeader(compact = true, band = true, ...)`; `AdminPageTitle` uses `PageTitleText`)
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/PageHeaderRenderTest.kt`

**Interfaces:** Produces
```kotlin
@Composable fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    compact: Boolean = false,          // phone: titleLarge; wide: headlineMedium
    large: Boolean = false,            // PhotoBooth: 56 dp touch targets
    band: Boolean = false,             // opaque surface band (admin phone pages)
    contentColor: Color = Color.Unspecified, // Unspecified = onSurface
    titleTrailing: (@Composable RowScope.() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
)
@Composable fun PageTitleText(text: String, compact: Boolean, modifier: Modifier = Modifier, color: Color = Color.Unspecified)
@Composable fun PageBackButton(onClick: () -> Unit, large: Boolean = false, tint: Color = Color.Unspecified)
```
Padding: start 4 dp when back shown else 16 dp (compact) / 24 dp (wide); top 10, bottom 12 (compact) or 16 (wide); row min height 48 (56 large). Keeps `LocalInAdminPhoneHeader` behaviour for `below`.

- [ ] **Step 1: Failing render test** `PageHeaderRenderTest` with pictures: `phone_back_long_title` (360x120, title "Vestiaire · Salle principale du sous-sol", gear action; assert the gear lies inside 360 dp, by recording its bounds with `Modifier.onGloballyPositioned` inside the rendered scene), `wide_no_back` (1200x120), `dark_white` (360x120, black background, `contentColor = Color.White`), `large_booth` (800x140). Pictures go to `build/page-header-renders`.
- [ ] **Step 2:** Run `--tests '*PageHeaderRenderTest*'`. Expected: FAIL (unresolved `PageHeader`).
- [ ] **Step 3:** Implement PageHeader.kt; switch `AdminPhoneHeader`/`AdminPageTitle` onto it without changing their signatures.
- [ ] **Step 4:** Rerun; open the 4 PNGs and check the arrow, title ellipsis, white contrast. Expected: PASS.
- [ ] **Step 5:** Commit "One page header".

### Task 4: Render sheet for the owner (checkpoint)

**Files:** Modify `BilleterieHomeParts.kt` (`BilleterieHomeTitle` → `PageHeader`, home sizes onto roles), `PosScreen.kt` (`PosTopBar` → `PageHeader`), `cloakroom/CloakroomScanScreen.kt` (`CloakroomTopBar` → `PageHeader(contentColor = Color.White)`), `desktopMain/.../SettingsScreen.desktop.kt` (`DesktopSettingsDetailHeader` → `PageHeader`, no icon tile).

- [ ] **Step 1:** Make those four changes (they are part of Tasks 5-7 anyway; done first so the sheet shows real screens).
- [ ] **Step 2:** Run all render tests; copy PNGs to `$SCRATCH/renders/after/`.
- [ ] **Step 3:** Build `$SCRATCH/renders/sheet.png` (python3 + Pillow, or ImageMagick `montage`): rows Billetterie wide home, POS, Welcome, Guest-List admin, Volunteers, left before / right after, captions "Avant" / "Après".
- [ ] **Step 4:** Commit "Header and scale on Billetterie, POS, Vestiaire, Settings". Send the sheet to the owner. **Stop until the owner approves the scale.**

### Task 5: Billetterie

**Files:** `screens/billetterie/*.kt`, `screens/BilleterieScreens.kt` (3 `TopAppBar` → `PageHeader`), `utils/ScreenSizeUtils.kt` (its 23 font sizes become role picks or are deleted if unused).

- [ ] **Step 1:** Replace every `fontSize =` by a theme role per the spec mapping (11-13 → bodySmall/labelMedium, 14 → bodyMedium/labelLarge, 15 → titleSmall, 16 → bodyLarge, 17-18 → titleMedium, 20-22 → titleLarge, 24-26 → headlineSmall, 28 → headlineMedium, 32-36 → displaySmall, 40-56 → displayMedium, 58+ → displayLarge). Tablet-only enlargements stay in `BilleterieDoorKit.kt` as `style.copy(fontSize = ...)`. Drop `fontWeight` equal to the role's.
- [ ] **Step 2:** Run `--tests '*BilletterieRenderTest*'`; compare with before; clock and counter do not wrap. Expected: PASS.
- [ ] **Step 3:** Commit "Billetterie on the type scale".

### Task 6: POS, Cloakroom, PhotoBooth

**Files:** `PosScreen.kt`, `cloakroom/*.kt` (`CloakroomInventoryScreen`, `CloakroomSettingsScreen`, `CloakroomVenuePicker` `TopAppBar` → `PageHeader`), `CloakroomManagementScreen.kt`, `photobooth/PhotoBoothComponents.kt` (`BoothTopBar` → `PageHeader(large = true)`), `photobooth/PhotoBoothSettingsScreen.kt`, `photobooth/PhotoBoothShareScreen.kt`, `photobooth/admin/*.kt`.

- [ ] **Step 1:** Headers onto `PageHeader`, hand-written sizes onto roles. Keep `PhotoBoothShareScreen` `sizeSp` and `PhotoBoothComponents` `family` (user-picked overlay fonts).
- [ ] **Step 2:** Run `--tests '*PosRenderTest*'`. Expected: PASS. Compile desktop.
- [ ] **Step 3:** Commit "POS, Vestiaire and PhotoBooth on the shared header".

### Task 7: Everything else, and the guard

**Files:** Settings (desktop + `androidMain/.../SettingsScreen.kt` `PagedAnchorHeader`), `AdminAuthScreen.kt`, `AdminSetupScreen.kt`, `SetupWizardScreen.kt`, `onboarding/OnboardingScreen.kt`, `components/reportpage/ReportPageKit.kt`, `components/profile/ProfileLayout.kt`, `desktop/DesktopAdminShell.kt`, `WelcomeHome.kt`, `components/StatsGraphsPanel.kt`, `benefits/BenefitsComponents.kt`, remaining `fontSize` files, all `FontFamily.Monospace` outside the allowlist.
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/theme/TypographyGuardTest.kt`

- [ ] **Step 1: Failing guard** `TypographyGuardTest`: walks `shared/src/*Main/kotlin/**/ui/**/*.kt`; fails listing files that contain `fontSize =` / `fontSize=` outside the allowlist {`theme/Type.kt`, `billetterie/BilleterieDoorKit.kt`, `PhotoBoothShareScreen.kt`, `photobooth/PhotoBoothOverlayFactory.kt`, `photobooth/PhotoBoothCountdownOverlay.kt`, `guestlistpdf/`, `certificate/`, `richdoc/`, `ResolutionScaleSlider.kt`}; `FontFamily.Monospace` outside {`CopyableTerminalBlock.kt`, `setup/StepCard.kt`}; `TopAppBar(` anywhere; raw `TextStyle(` not preceded by `LocalTextStyle.current +` outside {`theme/`, `guestlistpdf/`, `certificate/`, `richdoc/`}. Run: expected FAIL listing the remaining files.
- [ ] **Step 2:** Migrate files until the guard passes. Back arrows on these screens use `PageBackButton`/`PageHeader`. Monospace fields (keys, IDs) become Nunito with `fontFeatureSettings = "tnum"` via the role.
- [ ] **Step 3:** Run `--tests '*TypographyGuardTest*'` and `--tests '*RenderTest*'`. Expected: PASS.
- [ ] **Step 4:** Commit "Whole app on the type scale and shared header".

### Task 8: Verify

- [ ] **Step 1:** `./gradlew :shared:desktopTest` and `./gradlew :app:compileDebugKotlin` (Android). Expected: BUILD SUCCESSFUL.
- [ ] **Step 2:** Final render sheet (before/after, all render tests); open and look at every picture.
- [ ] **Step 3:** Run the desktop app via the isolated test session (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`), screenshot each space (welcome, Billetterie, POS, Vestiaire, PhotoBooth, admin pages, Settings).
- [ ] **Step 4:** Whole-branch review on the most capable model; fix; commit.
