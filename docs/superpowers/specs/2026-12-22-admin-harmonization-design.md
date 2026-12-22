# Admin pages harmonization (2026-12-22)

Owner request: once the Guest-List, Dashboard and Bénévoles redesigns are merged, go over every admin page and make them consistent: same elements, same animations, better everyday use (e.g. swipe the week strip), more contrast with the animated background, and nothing hidden under the phone's floating QR scanner button and sync pill.

Reference look: the Shifts page (translucent cards over the animated background, pill controls, Material 3 theme colours only).

Scope: Dashboard (desktop new page, Android classic page only for bottom clearance), Guest-List, Bénévoles + profiles, Shifts, Avantages, Intégration, Paramètres, and the Android/desktop admin shells. Billetterie, POS, Vestiaire and PhotoBooth spaces are out of scope.

Rule kept from earlier owner decisions: no new copy, no subtitles, no feature removed, Android Dashboard stays the classic page.

## 1. One admin kit: `ui/components/admin/`

Everything below lives once, in commonMain, and the pages import it. The per-page copies are deleted (Shifts' `ShiftsMotion.kt` helpers move here; Benefits' copies are removed).

### Motion
- `LocalAdminMotion` (Boolean): the only "page animations" local. `ProvideAdminMotion(settings)` reads `isPageAnimationsEnabled()` once with `AppAppearanceState.refreshNonce`. `LocalShiftsMotion` and `LocalBenefitsMotion` become `= LocalAdminMotion` aliases or are replaced.
- One easing `AdminEasing = CubicBezier(0.2, 0, 0, 1)`; `adminTween(ms = 260)`, `adminSpring(stiffness)` (damping 0.88). Off = `snap()`.
- Transitions: `fadeThrough`, `pushPop`, `barEnter`/`barExit` (the Shifts ones).
- List entrance: one `Modifier.adminEntrance(index, key)`: 30 ms stagger capped at 12 items, rise 16 dp, spring(0.85, 380), frame clock only (never `delay()`, it deadlocks render tests), replays when its key changes (filter, day). Used by Guest-List, Bénévoles, Benefits, Dashboard, profiles.
- Numbers: one `RollingNumber` for counts that change (chips, badges) and one `CountUp` (900 ms, AdminEasing) for headline figures.
- Every `animate*AsState`, `AnimatedVisibility`, `animateContentSize` in admin pages passes the kit specs, so turning animations off really stops them.

### Surfaces (contrast)
- `GlassCard`: `surface` at **0.95** (was 0.85 to 0.94 depending on page), border 1 dp `outlineVariant` at 0.6 in light, `outline` at 0.35 in dark (in dark `outlineVariant == surfaceVariant`, borders were invisible).
- Radius tokens: `AdminShapes.panel = 22`, `row = 16`, `tile = 12`, pills = 50 %.
- Row card (phone lists): one `AdminRowCard`: radius 16, GlassCard colours, min height 60, padding 14 x 10, gap 12, list spacing 8.
- Phone header band: one `AdminPhoneHeader` pinned on a `surface` 0.95 band (as on Shifts), title `headlineMedium` Bold, optional back arrow, trailing actions, then optional switch / filters / week strip. Guest-List, Bénévoles, Benefits, Settings home adopt it: no more title, search and chips floating on the background.
- Wide page title: `headlineMedium` Bold, `onSurface`, always.
- Text drawn straight on the background is only allowed for page titles and section labels, in `onSurface`. Empty states and "back to today" go inside a card or the header band.
- Secondary text: `onSurfaceVariant` at full alpha. No alpha below 0.8 on any text that carries information; "zero" figures and dashes may use `onSurfaceVariant` 0.7. Smallest text `labelSmall` only for chips.

### Controls
- `MainSwitch` (Shifts) is the one segmented control; Benefits' `PillTabs` goes.
- `AdminFilterPill`: 40 dp, pill, selected `primary`/`onPrimary`, unselected `surface` 0.95 + `outlineVariant` border, optional count with `RollingNumber` (alpha 0.85), press scale 0.96. Replaces Guest-List `FilterPill`, Bénévoles `FilterChip`, Benefits `FilterChipPill` and the Material `FilterChip`s on Shifts.
- `PillSearchField`: 40 dp wide / 44 dp phone, fill `surface` 0.95 + `outlineVariant` border (the faint `onSurface` 0.06 fill disappeared on the background), focus border `primary`.
- `PillPicker` and the Guest-List view button: same fill and border as the search field.
- `AdminAddButton`: one split button (44 dp, 50 % outer corners, 2 dp gap, `KeyboardArrowDown`) for Guest-List and Bénévoles; plain variant for Shifts.
- `RankChip` and `RankDot` share one palette `rankColors(rank)` (container, onContainer, accent). Stats charts use the same accents. No hardcoded rank colours.
- `AdminAvatar` = `ProfilePhotoAvatar` with initials fallback; Guest-List's `NameAvatar` goes so volunteers show their photo there too.
- `positiveColor()`: one green pair tuned for light and dark (theme roles cannot be trusted to be green across the 9 themes), used for "entered", credits up, transfers in. Replaces `primary` (Guest-List), `tertiary` (guest profile) and the hardcoded greens of the profile tabs.
- `AdminEmptyState` (text in a GlassCard, padding 24, centred) everywhere.
- `AdminSectionLabel` (`labelLarge` SemiBold `onSurfaceVariant`) and `AdminCardTitle` (`titleMedium` SemiBold).

## 2. Bottom clearance

- `LocalAdminBottomInset: Dp`. Android shell provides 64 dp on phones and tablets (scanner button reaches 56 dp + margin), desktop provides 80 dp (QR FAB 16 + 56 + 8). Pages add it to the bottom `contentPadding` of every scrolling list and column, and FABs sit at `bottom = inset + 8 dp` or move into the header.
- `HideAdminFloatingButtons()`: a composable a page calls while it shows its own docked bottom bar (Shifts night quick add and selection bar, Shifts person screen button, Guest-List bulk bar, Bénévoles selection). The Android shell hides the scanner and sync pill with a short fade while any caller is present. The quick add on Shifts already has its own scan button, so nothing is lost.
- Remove `navigationBarsPadding()` inside the admin Scaffold (it doubles the inset).
- FABs: Shifts home and Bénévoles phone "Ajouter" become a header action (same as Guest-List) so the bottom-right stays the sync pill's.

## 3. Gestures and usability

- `Modifier.swipeToPage(onPrevious, onNext)`: horizontal fling on week strips and month calendars (Shifts phone WeekStrip and wide MiniCalendar, Guest-List week strip, Shifts month bars where relevant). Consumes the drag so the shell's tab swipe does not also fire. Week changes slide in the swipe direction (no more plain cross-fade).
- Back gesture: clears selection, then search, then leaves the sub-screen, on every phone page (only Shifts did it).
- Shell tab swipe threshold in dp (100 px today is ~35 dp on the Pixel).
- Phone bottom nav labels 12 sp (were 10 sp).
- Sync pill: text colour paired with its container.

## 4. Per page

- Shifts: kit adoption, header action instead of FAB, volunteer list bottom padding, docked bars hide the floating buttons, swipe on week strip and mini calendar, M3 FilterChips -> AdminFilterPill.
- Guest-List: kit adoption, AdminPhoneHeader, AdminAvatar, back handler, swipe on week strip, RailCard/PendingCard -> GlassCard.
- Bénévoles + profiles: kit adoption, header add action, AccessPill readable (no line-through), entrance from kit (no `delay()`), ProfileLayout reads motion from the local.
- Benefits: kit adoption (drop copies), AdminPhoneHeader, bottom inset, mutedColor raised, RankDot palette.
- Dashboard (desktop): kit motion (drop Glide easing and `riseIn`), bottom inset for the QR FAB, rank chart palette.
- Settings and Intégration: bottom inset (Intégration's own clearance constants switch to the local), Intégration follows the animations setting.

## 5. Checks

- Both compiles, desktop tests, the existing render tests (Shifts, Benefits, GuestList, Volunteers, Dashboard) re-run and pictures looked at in light, dark, phone, wide.
- Debug APK sent to the owner's Pixel by Taildrop at the end.
