# Entries record, Billetterie redesign, Android dashboard

Spec: owner requests of 2026-12-28 (summarised here; there is no other spec file).
Mockups: Design canvas https://claude.ai/artifact/AfFDooi4FeTA68wpjjw2RF (boards: phone dashboard Today and Statistics, tablet dashboard, phone Billetterie home, temporary guest entry sheet, volunteer unique entry sheet, the three steps). Implementers cannot open it: the boards are described below.

Worktree: `/Users/leonardomondada/Documents/DEV/NoctuList PC Edition/.claude/worktrees/entries-billetterie`, branch `feature/entries-billetterie` (from local main 12421b817). Work and commit only there.

## Global Constraints

- Git: always `/usr/bin/git` (plain `git` is broken here). Commit on `feature/entries-billetterie` only. Plain commit messages: NEVER add `Co-Authored-By` or any Claude / "Generated with" line. Never commit `guides/`, `.DS_Store`, or the rewritten `shared/src/desktopMain/resources/*.dylib` files (restore them with `/usr/bin/git checkout -- shared/src/desktopMain/resources/` before committing).
- Build: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, add `-Pkotlin.compiler.execution.strategy=in-process`. NEVER run `./gradlew --stop` (daemons are shared with other sessions). "Backend Internal error ... IR lowering" usually means rerun once; "should not be called" means an `expect` with no `actual`. Compile both `:shared:compileKotlinDesktop` and `:shared:compileDebugKotlinAndroid` before reporting DONE.
- Desktop tests write the real app prefs unless `noctulist.prefsNode` is set; shared/build.gradle.kts already sets it for Test tasks. Do not remove that.
- UI copy: French first, then every locale folder (`values`, `values-es`, `values-fr`, `values-hi`, `values-la`, `values-zh-rCN`, `values-zh-rTW` under shared/src/commonMain/composeResources). No em dash (—) anywhere in user text. Never write `\'` in strings.xml (use a typographic apostrophe or the existing escaping style of that file). Short plain sentences, no AI-sounding phrasing, inclusive forms as the app already writes them (entré·e, ami·e·s).
- People are always shown by full name (`Volunteer.fullName` / `Guest.fullName` or the existing `billeterieName` helpers that already include the last name), never first name alone, except in existing questions that already use `billeterieFirstName`.
- Motion: every animation follows the app Animations setting (`adminMotionOn()` / `LocalAdminMotion` / `ProvideAdminMotion`); with motion off, states change without animation.
- Look: use the existing admin kit (`components/admin/*`: AdminShapes, adminCardColor, adminBorderColor, positiveColor, SuccessCheck, adminPress, adminEntrance, popOn, dialogEnter) and Billetterie kit (`billeterieHomeCard`, `BilleterieDestinationCard`, `HomeSize`). Nunito typography from MaterialTheme. Never use `SharedTransitionLayout`.
- Firebase only: the entries record exists only for Firebase orgs. Google Sheets orgs keep working exactly as today, with no entry record and no new UI that needs it (hide it).
- Old app versions must keep working: keep writing `Guest.temporaryEntryValidatedAt/By` and `Job.benefitFutureEntriesRemaining` exactly as today; the new record is added on top.
- Owner decisions (binding):
  1. Every entry is recorded: scan (QR, NFC card, portal QR), Guest List fiche, name search; all person types (volunteer free entry, volunteer unique entry, volunteer +1 friends, permanent guest, guest added through a volunteer benefit, temporary guest).
  2. A person already entered tonight who is scanned again: let in (green screen as today) with the line "Déjà entré·e à HH:MM", and record this pass too (flag it as a repeat).
  3. Each entry keeps the person id AND a copy of the full name.
  4. The people counter stays manual and is NOT changed by entries.
  5. Entries are kept forever (no purge).
- Do not dispatch subagents.

## Task 1: Entries record (data, rules, recording hooks)

Model `EntryRecord` (commonMain data/models): `id: String` (client-made NanoId, made once per user action so an offline retry never duplicates), `orgId`, `day: String` ("yyyy-MM-dd", the effective night using the date-change offset and GuestListDefaultZoneId, same rule the Guest List uses for "today"), `at: Long` (millis), `kind` enum VOLUNTEER, PERMANENT_GUEST, VOLUNTEER_GUEST (a Guest with isVolunteerBenefit), TEMPORARY_GUEST, FRIEND, `personId` (volunteer or guest NanoId; for FRIEND the holder's id), `personName` (full name copy), `people: Int` (>= 1, holder plus companions), `reason` enum FREE_ENTRY, UNIQUE_ENTRY, GUEST_LIST, TEMPORARY, PLUS_ONE, `via` enum QR, NFC, PORTAL_QR, SEARCH, GUEST_LIST, `venueName`, `jobId: String?` (unique entry or +1 job), `deviceId`, `byEmail`, `repeat: Boolean`.

Firestore: `orgs/{orgId}/entries/{entryId}`. Rules in `firebase/firestore.rules` AND `shared/src/commonMain/composeResources/files/firestore.rules` (keep them identical; also `firebase/tests/firestore.rules` if it mirrors them, and any Kotlin constant holding the rules version): bump NOCTULIST_RULES_VERSION 28 -> 29; read: isMember; create: isMember with type checks (people int 1..50, personId/day/kind/reason/via strings, at number); update: false; delete: isOrgAdmin. Make sure the catch-all `orgs/{orgId}/{document=**}` write rule cannot be used to update entries (add 'entries' to its exclusion list like 'transfers'). Add rules tests if `firebase/tests` has a runner pattern for transfers.

Data flow: follow how `transfers` are written and listened to (FirestoreChangeApplier / remote backend / sync coordinator). Keep a live StateFlow of the entries of the current and previous effective night in the ViewModel (`entriesTonight`), and a suspend loader for a date range for statistics (`loadEntries(fromDay, toDay)`), cached per range. Firestore offline persistence is relied on for writes made offline.

ViewModel API: `recordEntry(...)` (no-op for Sheets orgs) and `lastEntryTonight(personId): EntryRecord?`.

Hooks (each records exactly once per user action, never on recomposition or a re-shown verdict):
- Scanner verdict FreeEntry and GuestFound (granted at once): record when the verdict is produced, with via from the actual scan source (camera QR, NFC card, portal QR: find where the scanner knows it). If `lastEntryTonight` exists, the verdict shows "Déjà entré·e à HH:MM" (time format from settings) and the record has repeat = true.
- Temporary guest validation (`validateTemporaryGuestEntry`): record TEMPORARY after the guest is saved; skip if it was already validated (idempotent path).
- Unique entry use (the function around EventManagerViewModel.kt:6950 that decrements benefitFutureEntriesRemaining): record UNIQUE_ENTRY with people = 1 + invites (or the number of extra people chosen) and jobId.
- +1 friend entries on a free-entry volunteer (onConfirmFriend path): record FRIEND / PLUS_ONE.
- Guest List fiche (BilleterieDoorGuestList): granted people (permanent guest, volunteer free entry, volunteer-benefit guest) get a new `EntryConfirmControl` "Marquer comme entré·e" (new string) that records with via GUEST_LIST. Fiches opened from the name search record via SEARCH.
- `DoorRowData.entered` and the Guest List "entré·e·s" figures use the entries record for every type (temporary guests also keep their own field).

Tests (commonTest): day key with offset, Firestore map round trip, repeat detection, no record for Sheets orgs. Keep tests free of real prefs.

## Task 2: Entry confirmation (the sheet turns into a check)

Root cause first: on touch screens the swipe stays at 100 % with its old text and nothing says it worked. Find why (likely the fiche keeps a stale Guest/Job so `isConfirmed` never flips, or the control is re-armed) and fix it.

New shared composable (e.g. `EntrySuccessCover`) that covers the whole fiche container: the phone bottom sheet of the Guest List fiche, the fiche panel on tablet/desktop, and the scanner verdict card. Sequence (about 1.6 s, a tap skips): green (positiveColor, or SwipeDoneOnDark on the dark verdict) grows as a circle from the swipe thumb / button, a white disc pops (spring), the check is drawn, then the title ("Entrée validée", or "N entrées validées" when several people) and "Full Name · HH:MM" rise in. Then it fades back to the fiche, which now shows a green banner "Entré·e à HH:MM" (from the entry record, via FicheState) instead of the swipe. Motion off: show the cover without animation for the same time. Haptic on confirm (already in SlideToConfirmButton).

Volunteer unique entries: keep "Combien de personnes entrent, X compris·e ?" with the stepper before the swipe; the swipe text becomes "Glisser pour faire entrer N" when N > 1. After the cover: banner "Entrée à HH:MM avec N ami·e·s" (or without friends), the remaining unique entries, and a button "+ Faire entrer un·e ami·e" that uses one more entry each time (records it, a small SuccessCheck pops on a new line "Ami·e de Full Name · HH:MM"); hidden when no entry is left.

Desktop uses the button form of EntryConfirmControl; the cover is the same.

## Task 3: Billetterie homes (phone, tablet, desktop)

Phone home (BilleteriePhoneHome.kt), top to bottom: header and clock as today; name search; card "Ce soir" with "N / M entré·e·s" (N from entries tonight counted in people, M = tonight list) and a bar split into three colours with three figures "x / y" for Permanent·e·s, Bénévoles, Temporaires; Guest List and Caisse cards about 150 dp high with 54 dp icon tiles, 22 sp titles and a subtitle ("N sur la liste", "POS"); the counter in the tablet/desktop form (title Compteur, venue picker under it, Priorité top right, big number, two wide − / + buttons, "Appui long : ±10", hold-to-reset bar) instead of the phone one-line form; "Listes temporaires d'aujourd'hui" (BilleterieTonightListsCard data); "Accès spéciaux d'aujourd'hui" as chips "Name · n"; "Dernières entrées": last 3 entries (dot colour by kind, full name, "+n" companions, time) with "Tout voir" opening a sheet with all of tonight's entries, newest first. Scanner button stays pinned at the bottom; content scrolls above it.

Tablet (WideBilleterieHomeScreen) and desktop (DesktopBilleterieHomeScreen): replace the old figures by the same "Ce soir" card and add the "Dernières entrées" panel, in their existing grid; the lists and accesses cards count entered people from the entries record.

Firebase only: on Sheets orgs hide "Dernières entrées" and keep the old figures.

## Task 4: Android admin dashboard from the desktop one

Android still shows the old commonMain `DashboardScreen.kt`. Move the desktop dashboard (`shared/src/desktopMain/kotlin/com/eventmanager/app/ui/screens/dashboard/*`: DashboardDesktopScreen, DashboardToday, DashboardStatistics, DashboardZoom, DashboardCounter, DashboardData, DashboardMotion) to commonMain so desktop, Android tablet and Android phone share it; desktop-only parts (file export, PDF windows, anything JVM-only) go behind expect/actual or callbacks. Desktop must look and behave exactly as today.

Phone (< 600 dp): top bar with menu, "Tableau de bord", round PDF and announcements buttons; the Aujourd'hui / Statistiques switch full width; then one column: day header (big clock, date, "Prochain jour à"), review chips (Comptes à valider n, Demandes Guest-List n...), counter, Guest-List du jour (total, bar by type, three figures, temporary lists of the next 7 days), Crédits consommés (7 days, small bars, Espèces et carte, Nombre d'achats), Bénévoles (ring, actif·ve·s sur n, three tiles), Shifts des 7 derniers jours (rows, Ouvrir + Ajouter), 7 prochains jours. Statistiques on phone: section switch (Bénévoles / POS / Guest-List, plus Entrées from Task 5), period chips in a horizontal scroll, "Aller à" anchors, one chart card per row, a tap opens the chart full screen with the period on top (DashboardZoom as a full-screen sheet). Tablet: the desktop two-column layout when wide enough, else the phone column. Respect the existing rules: never call POS figures "ventes" (use "crédits consommés" / "achats"), no "Clients qui reviennent". Delete the old DashboardScreen only if nothing else uses its pieces (LogoutCard etc.).

## Task 5: Entries statistics

New section "Entrées" in Statistiques (desktop, tablet, phone), using `loadEntries` over the selected period, with the same chart components, cards, enlarge and export as the other sections:
- Entrées par soirée: people per night, stacked by kind (Bénévoles, Permanent·e·s, Temporaires, Ami·e·s).
- Heures d'arrivée: people by hour from 18h to 6h (same axis rule as the POS peak hours chart).
- Moyen d'entrée: share by via (QR, carte NFC, QR du portail, Guest List, recherche).
- Habitué·e·s: top 10 people by nights with an entry in the period (full names), with their count.
- Taux de présence: entered / expected on the Guest List per night (line).
Empty state when the period has no entry (Firebase orgs only; Sheets orgs do not show the section). Add the section to the "Aller à" anchors / table of contents. Add DashboardRenderTest-style coverage if that test pattern allows.
