# NoctuSpace: clean style for the public pages

Date: 2026-12-20. Branch `feature/portal-clean-style`.
Mockup: https://claude.ai/artifact/3jETeUHQ9cZiS84d9MhmXe (owner approved, with the sign-in fixed to one left-aligned block).

## Why

The owner finds the site visually heavy and not controlled: every section is a card with a coloured icon badge, many tinted backgrounds, heavy weights, a peach primary in dark mode. He wants something clean and almost minimalist (Apple, Tesla), easy on the eyes, while keeping the animated topographic background, which is what makes his apps recognisable.

## Rules

- The topographic background stays on every page, unchanged in behaviour. Content sits on it in calm, slightly translucent blocks (`rgba(255,255,255,0.84)` by day, `rgba(17,24,34,0.84)` by night). No `backdrop-filter` (it made the pages lag), no shadows, no icon badges, no coloured section backgrounds.
- One action colour: the logo orange, darkened to `#D33D1B` so white text passes 4.5:1, on the main button of a screen only. Everything else is ink and grey. Credits stay green.
- One typeface, Inter (local files in `/fonts`), two weights in practice (400, 600). Big numbers for what matters (balance, shift count, date), quiet secondary text.
- Light ground `#F4F7FB`, dark ground `#0A1018` (the site's own), text `#14181F` / `#EEF2F7`, secondary `#5E6875` / `#95A1AF`.
- Radius: 22 to 24 px for blocks, pill buttons, 12 px for fields and segmented controls.
- No new explanatory copy (owner rule). No em dashes in copy.

## No feature is removed

The owner's condition: every feature stays reachable. Some move behind a second click. Mapping for the volunteer and guest pages (`renderDashboard`, `renderGuest`):

| Today | New place |
|---|---|
| Personal info tile (photo, name, e-mail, phone, birth date, gender) | "Mes informations" row in the account list, opens the existing account window, which shows and edits them. Pending, stale and rejected profile notices stay on the home page, above that list. |
| "Mon QR" button | Main orange button of the benefits block. |
| "M'envoyer mon QR code" and its states (pending, sent, rejected, cooldown, not allowed) | Row in the account list; its state lines stay right under it. |
| Benefits ("En ce moment", until date, free entry, companions, bar discount, guest list, reserve entries with their hint) | The benefits block, same content and rules, restyled. |
| Wallet: balance and the last five transfers | Block with the balance and the last three; "Historique" opens a window with all published transfers. |
| Upcoming shifts with gains | Block with the next shift; "Tout voir" opens a window with every upcoming shift and its gains when there is more than one. |
| Shift history: total, last shift, list, "n more" note | Block with the two numbers; "Historique" opens a window with the list and the note. |
| Account window: info form, photo, password, Google link, certificate, data export, signed-in-as | Unchanged content, restyled. Certificate also gets its own row in the account list when available. |
| Sign out | Row in the account list, and in the account window. |
| Profile switch (Bénévole, Invité, groups) | Segmented control. |
| Managed lists, guest lists, reviews, add, edit, remove, calendar, invite dialogs | Same blocks and windows, restyled. |
| Language and theme buttons | Stay in the top bar, quieter. |
| Sign-in, reset, verify, pending, Google wait, disabled, offline views | Same views, restyled; sign-in as in the mockup. |

## Scope

- `theme.css`: tokens and base components (cards, buttons, fields, notices, top bar) for every public page, so the guest form, signup, photo and PhotoBooth pages follow.
- `portal.css`, `portal.html`, `portal.js`: portal layout, home blocks, windows.
- Check each page in both themes: portal (volunteer, guest, groups, guest list), signup, guest form, photo, PhotoBooth.

## Plan

1. Tokens and base components in `theme.css`; bump its `?v=` on every page.
2. Sign-in and the other account views (`portal.html`, `portal.css`).
3. Volunteer home: new block order and second-click windows (`portal.js`), styles.
4. Guest, groups and guest-list pages: restyle the existing blocks.
5. Account window, QR window and sheets.
6. Check every page in light and dark, phone and desktop, then the other public pages.

## Left to the builder

Exact spacing, the order of rows in the account list, how many items the home blocks show before "Tout voir".

## Round 2 (2026-12-20): mockup alignment and motion

Owner feedback: the first build drifted from the mockup, the sign-in looked tiny on a computer, and the interface needed animations that feel rewarding, the way Apple works its buttons.

Mockup alignment:
- Top bar on the home: NoctuSpace mark, hairline, association name; round avatar button (initials or photo) opens "My account". The sign-out pill is gone; sign out is in the account list and in "My account".
- Greeting with the profile switch beside it (below it on phones); page width 1240px.
- Benefits: quiet label with the end date, benefits written large, entries in reserve as a line with its hint, then the orange QR button.
- Next shift: month over day, hairline, shift. Numbers large without boxes. Balance large with a quiet currency.
- Wide screens: left column (benefits, account list), then a grid of cards.
- Sign-in: grouped fields, a switch for "stay signed in", Google as a full button, forgot link below. From 900px wide: large logo and title on the left, form on the right.

Motion (all off under prefers-reduced-motion):
- Buttons give under the finger and spring back; a light passes over the main button on hover.
- Home blocks rise in one after the other, once per profile shown.
- The profile switch thumb glides; the balance and shift count count up, and again when they change.
- Windows grow in with a spring and shrink away (slide up on phones); the QR code pops in.
- Wrong sign-in shakes the fields; the sign-in logo and form arrive in sequence.

## Round 3 (2026-12-20): layout pass

Owner feedback: the layout was odd and the work rushed. `portal.css` was rewritten in one piece (the volunteer space part), replacing three layers of overrides.

- Home grid: 1, 2 or 3 equal columns picked by portal.js (760px and 1100px). Each column stacks its blocks, so there are no holes: benefits and account list, then shifts, then wallet.
- The association shows once: in the top bar on wide screens, above the greeting on phones. "Updated ..." moved to a quiet line at the bottom of the page.
- Guests: a list takes the full width and its guests sit in a grid of blocks; details are plain label and value pairs; a guest's code is a quiet button. Guest-list rows put status and actions on the right.
- Tick chips are pills everywhere; selected ones are filled with ink.
- Sign-in from 900px: large logo on the left, the title and form in one block on the right. Phone unchanged from the mockup.
- Button motion lives in theme.css, so every public page has it.
