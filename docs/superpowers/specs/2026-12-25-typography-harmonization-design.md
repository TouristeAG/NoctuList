# Typography and header harmonization (2026-12-25)

## Intent

The owner finds that text varies too much in size, font and weight across the app, and that
basic things like the back button and the page title sit differently from one space to the
next. Goal: one font (Nunito), one small type scale used by every screen, one page header.

## Current state

- Nunito is already the theme font (Theme.kt wraps Material Typography with
  `rememberWideWelcomeFontFamily()`), but sizes and weights are still Material defaults.
- About 230 hand-written `fontSize = N.sp` in 40 files (Billetterie boards, WelcomeHome,
  StatsGraphsPanel, ScreenSizeUtils, Benefits...), ranging over 25 distinct sizes from 11 to 84 sp.
- About 60 `FontFamily.Monospace` uses (keys, IDs, setup steps, terminal blocks).
- At least six header styles: admin pages (`AdminPhoneHeader` / `AdminPageTitle`, plain arrow,
  title left), Billetterie (round back button, 28 sp title), POS (arrow left, title centred with
  an icon), Cloakroom ("Vestiaire · lieu", white), PhotoBooth (72 dp bar, 56 dp buttons), desktop
  Settings detail (icon tile + headlineSmall), plus Setup/Auth/Onboarding/Cloakroom settings with
  Material `TopAppBar`.

## Decisions (owner)

- Nunito everywhere.
- Back button: the **plain arrow without a round background** (admin style), everywhere.
- Approach B: named text roles + one shared header, applied to every screen, on one branch.
- First deliverable: a render sheet (before / after of 3-4 real screens) so the owner validates
  the scale before the full migration.

## Approaches considered

- A. Only tune the theme: cheap, but the 230 hand-written sizes stay, so the problem stays.
- B. (chosen) Roles in the theme + one header component, migrate every screen.
- C. Same as B, one space at a time with an owner review each time: slower; the render sheet
  gives the same early check.

## Design

### Type scale (Theme.kt, Material roles, all Nunito)

Weights are baked into the roles so call sites stop adding `fontWeight` by hand.

| Role | Material slot | Size / line | Weight | Used for |
|---|---|---|---|---|
| Clock | displayLarge | 64 / 72 | Bold | Billetterie / POS clock |
| Big number | displayMedium | 48 / 56 | Bold | counters, totals |
| Figure | displaySmall | 34 / 40 | Bold | stat figures |
| Page title (wide) | headlineMedium | 28 / 36 | Bold | title of a full page on desktop / tablet |
| Small figure | headlineSmall | 24 / 32 | Bold | figures inside cards |
| Page title (phone), dialog title | titleLarge | 22 / 28 | Bold | |
| Section / card title | titleMedium | 17 / 24 | SemiBold | |
| Strong label | titleSmall | 15 / 20 | SemiBold | row names, list titles |
| Body | bodyLarge | 16 / 24 | Normal | main text |
| Secondary text | bodyMedium | 14 / 20 | Normal | subtitles, descriptions |
| Caption | bodySmall | 13 / 18 | Normal | hints, timestamps |
| Button / chip | labelLarge | 14 / 20 | SemiBold | |
| Small label | labelMedium | 13 / 16 | SemiBold | pills, tags |
| Tiny label | labelSmall | 12 / 16 | Medium | badges only |

Display and headline roles use tabular figures (`fontFeatureSettings = "tnum"`). Nothing below
12 sp. Letter spacing 0 except labels (Material default kept).

Hand-written sizes map to the nearest role. A screen may still scale a role for a genuinely
different device (e.g. the clock on a tablet board) with `style.copy(fontSize = ...)` only inside
the shared kit, never ad hoc in screens. Raw `TextStyle(...)` is banned in screens: always start
from a theme role (raw TextStyle loses Nunito).

### Font family

- `FontFamily.Monospace` goes away everywhere, replaced by Nunito (tabular figures where it shows
  numbers or codes), **except** blocks the user copies into a terminal
  (`CopyableTerminalBlock`, setup step commands), where fixed width helps reading.
- Out of scope, keep their own fonts: generated PDFs (guest list PDF, POS report), the volunteer
  certificate, the PhotoBooth overlay text the user picks, the Android easter egg pixel font, the
  web portal / site.

### One page header

New `PageHeader` in `ui/components/` (the admin kit's `AdminPhoneHeader` becomes a thin wrapper
or is replaced by it, so admin pages do not change look):

```
[←]  Page title                         [actions…]
     optional subtitle
     optional controls below (search, filters)
```

- Back: `IconButton` 48 dp with `Icons.AutoMirrored.Filled.ArrowBack`, no background, always at
  the far left, content description "Retour".
- Title: start-aligned, page-title role (headlineMedium wide, titleLarge phone or when a back
  arrow is present on phone), one line, ellipsis.
- Actions at the end, in one order everywhere: space-specific actions, keep-awake toggle, sync
  pill, settings gear last.
- `contentColor` parameter for dark scenes (Cloakroom scan on its dark background).
- `large = true` for PhotoBooth: 56 dp touch targets, same placement.
- No centred titles, no icon next to the title: POS loses its icon, and the desktop Settings
  detail loses its icon tile (my call: the side list already shows the icon).

The welcome home keeps its layout; its hand-written sizes move to the roles (hero text on the
display roles), so it may shift by a sp or two (my call). Changing the role sizes also moves
screens already on the theme slightly (titleMedium 16 to 17, bodySmall 12 to 13, weights baked
in); the render sheet shows that.

Screens to move onto it: Billetterie (home boards, scanner, door Guest List, settings), POS,
Cloakroom (scan, inventory, settings, venue picker), PhotoBooth (capture, share, settings,
admin pages), desktop and Android Settings detail headers, AdminAuth, AdminSetup, SetupWizard,
Onboarding, report pages, profile layout. Material `TopAppBar` uses are replaced.

### Other placement rules

- Page content starts at the same inset as the title (16 dp phone, 24 dp wide).
- Section labels use the section role, never a custom size.

## Verification

- Render sheet before migration (owner check): Billetterie wide home, POS, Cloakroom scan,
  a desktop Settings page, an admin page, before / after, via the desktop render test pattern
  (ImageComposeScene, animations off, 90 s deadline).
- After migration: desktop and Android compile, existing render tests pass, a grep shows no
  `fontSize =` left in screens (kit files only) and no `FontFamily.Monospace` outside terminal
  blocks, then the desktop app is run and each space looked at.

## Left to the builder

Exact mapping of each hand-written size to a role, the internal split of the header (wide vs
phone padding), and which kit-level size overrides the Billetterie boards really need.
