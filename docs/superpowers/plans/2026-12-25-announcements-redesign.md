# Announcements Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the approved Annonces mockup: bell with unread badge everywhere, Annonces panel/page, new send window, stacked received card, Settings > Annonces, on a multi-announcement store that old versions still understand.

**Architecture:** Pure logic in `data/announcements` (model, Firestore mapping, merge with the old venue fields, inbox rules, quick messages) tested in commonTest. A small `AnnouncementFeed` listens to `orgs/{org}/announcements` and writes plain documents. The view model merges feed + venue fields into one `AnnouncementInboxState`. One root host composable (`AnnouncementsRoot`) draws panel, send window, received cards and toast on desktop and Android.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform (desktop + Android), GitLive Firestore gateway, Compose resources strings (7 locales).

**Spec:** `docs/superpowers/specs/2026-12-25-announcements-redesign-design.md`

## Global Constraints

- No em dashes and no AI-sounding phrasing in any UI string; no subtitle that repeats its title.
- Strings in values, -es, -fr, -hi, -la, -zh-rCN, -zh-rTW; never write `\'` in strings.xml.
- Text styles: `LocalTextStyle.current + TextStyle(...)` or theme typography, never a raw `TextStyle(...)` (Nunito).
- Old app versions keep receiving: venue fields `announcementTitle/Message/SentAt/SenderDeviceId` are still written, with the same `sentAt` as the document.
- No Firestore rules change (the general member rule covers `announcements`).
- Quick message defaults (fr): Besoin de renfort, Salle pleine, On rouvre, On ferme, Dernière commande, Besoin de monnaie, Merci. At most 12, 40 characters each.
- "Garder les annonces" choices: 15, 30, 60, 120, 240 minutes (default 60, existing key).
- Builds: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`; never `gradlew --stop`; rerun on IR lowering errors.
- Commits: no Claude co-author line.

## Review Focus

1. Desktop GitLive returns numbers as Double or digit strings: `sentAt` read as `"1766700000000"` or `1.7667E12` must still parse (test in Task 1).
2. The same send seen twice (document + venue field) must show once; an old version's send to two venues must show once with both names (Task 1).
3. A venue renamed or removed after the send: followed-venue filter must not crash and "all venues" sends always reach (Task 2).
4. A sender clock a few minutes ahead (sentAt in the future) must still pop and list (Task 2).
5. Reception off: no badge, no card, list still readable (Task 2).

---

### Task 1: Announcement model, Firestore mapping and merge

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/data/announcements/Announcement.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/announcements/AnnouncementTest.kt`

**Interfaces:**
- Produces:
  - `enum class AnnouncementSpace { ADMIN, TICKETING, POS, CLOAKROOM }` with `companion fun fromCode(code: String?): AnnouncementSpace?`
  - `data class Announcement(id: String, orgId: String, title: String, message: String, sentAt: Long, senderDeviceId: String, senderSpace: AnnouncementSpace?, venueNames: List<String>, allVenues: Boolean)`
  - `object AnnouncementDocs { const val COLLECTION = "announcements"; fun idFor(deviceId: String, sentAt: Long): String; fun toMap(a: Announcement): Map<String, Any?>; fun fromMap(orgId: String, docId: String, data: Map<String, Any?>): Announcement? }`
  - `fun announcementsFromVenues(venues: List<VenueEntity>): List<Announcement>`
  - `fun mergeAnnouncements(documents: List<Announcement>, fromVenues: List<Announcement>): List<Announcement>` (newest first)

- [ ] **Step 1: Write the failing tests** `AnnouncementTest`:
  - `idJoinsDeviceAndTime`: `idFor("dev1", 42L) == "dev1-42"`.
  - `mapRoundTrip`: toMap then fromMap gives the same Announcement; map has `venueNames == "Grande salle\nClub"`, `senderSpace == "POS"`, `sentAt` is a Long.
  - `fromMapAcceptsStringAndDoubleTimes`: `sentAt = "1766700000000"` and `1.7667E12` parse; blank title gives null; missing sentAt gives null.
  - `venuesWithoutAnnouncementAreSkipped`: venue with `announcementSentAt = 0` or blank title and message gives nothing.
  - `documentAndVenueCopyFoldIntoOne`: one doc (space POS) + venue copy with same device and sentAt gives one item with senderSpace POS.
  - `oldVersionMultiVenueSendFolds`: two venues with same device/sentAt/title give one item, venueNames both, senderSpace null.
  - `mergeIsNewestFirst`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.announcements.AnnouncementTest"` → FAIL (unresolved).
- [ ] **Step 3: Implement.** `venueNames` stored joined by `\n`; `allVenues` Boolean (accept "true"); `lastModified = sentAt`. Venue copies: `id = idFor(senderDeviceId, sentAt)`, `orgId = venue.firebaseOrgId`, `venueNames = [venue.name]`.
- [ ] **Step 4: Run** same command → PASS.
- [ ] **Step 5: Commit** "Announcements: model, Firestore mapping and merge".

### Task 2: Inbox rules (tonight, unread, cards, read store)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/data/announcements/AnnouncementInbox.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/announcements/AnnouncementInboxTest.kt`

**Interfaces:**
- Consumes: `Announcement` (Task 1).
- Produces:
  - `data class AnnouncementItem(val announcement: Announcement, val mine: Boolean, val unread: Boolean)`
  - `data class AnnouncementInboxState(val tonight: List<AnnouncementItem> = emptyList(), val unreadCount: Int = 0, val cards: List<AnnouncementItem> = emptyList())`
  - `data class AnnouncementInboxRules(val deviceId: String, val receptionEnabled: Boolean, val followedVenueNames: Set<String>?, val keepMillis: Long, val dayStartMillis: Long, val readIds: Set<String>, val legacySeenByVenueName: Map<String, Long>)` (`followedVenueNames == null` means all venues)
  - `fun buildAnnouncementInbox(all: List<Announcement>, rules: AnnouncementInboxRules, now: Long): AnnouncementInboxState`
  - `fun serviceDayStartMillis(now: Long, zone: java.time.ZoneId, offsetHours: Int): Long`
  - `object AnnouncementReadIds { const val MAX_AGE_MS = 48h; fun decode(raw: Set<String>): Map<String, Long>; fun encode(map: Map<String, Long>): Set<String>; fun prune(map: Map<String, Long>, now: Long): Map<String, Long> }` (entries `"<sentAt>|<id>"`)

- [ ] **Step 1: Write the failing tests** `AnnouncementInboxTest`:
  - `tonightIsNewestFirstAndStartsAtServiceDay`: items before `dayStartMillis` left out.
  - `mineIsListedButNeverUnread`.
  - `unfollowedVenueIsHiddenButAllVenuesAlwaysReach`: followed {"Club"}: "Grande salle" send hidden, allVenues send shown, a send to an unknown renamed venue hidden, no crash.
  - `cardsAreUnreadInsideKeepWindowOldestFirst`: keep 60 min: 30 min old card shown, 90 min old not a card but still unread in tonight.
  - `futureSentAtStillCounts`: sentAt = now + 3 min is unread and a card.
  - `readIdsAndOldLastSeenCountAsRead`: id in readIds read; venue-field announcement with sentAt <= legacy seen of its venue read.
  - `receptionOffMeansNoBadgeNoCard`: unreadCount 0, cards empty, tonight not empty.
  - `serviceDayStartUsesOffset`: zone Europe/Zurich, offset 6, now 2026-12-25T03:00 → start 2026-12-24T06:00; now 2026-12-25T07:00 → 2026-12-25T06:00.
  - `readIdsPruneAfter48h` and `readIdsRoundTrip`.
- [ ] **Step 2: Run** `--tests "com.eventmanager.app.data.announcements.AnnouncementInboxTest"` → FAIL.
- [ ] **Step 3: Implement.** Visible in tonight: `sentAt >= dayStart && (mine || allVenues || followed == null || venueNames ∩ followed ≠ ∅)`. Unread: `!mine && receptionEnabled && id !in readIds && sentAt > max(legacySeen[name])`. Cards: unread tonight items with `now - sentAt <= keepMillis`, ascending.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** "Announcements: inbox rules".

### Task 3: Quick messages and settings keys

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/data/announcements/AnnouncementQuickMessages.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/InstitutionSettings.kt` (key `ANNOUNCEMENT_QUICK_MESSAGES = "announcement_quick_messages"`, in `ALL`)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/SettingsManager.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/announcements/AnnouncementQuickMessagesTest.kt`, `shared/src/commonTest/kotlin/com/eventmanager/app/data/sync/InstitutionSettingsKeysTest.kt`

**Interfaces:**
- Produces:
  - `object AnnouncementQuickMessages { const val MAX_COUNT = 12; const val MAX_LENGTH = 40; fun decode(raw: String): List<String>?; fun encode(list: List<String>): String; fun add(list: List<String>, text: String): List<String>; fun remove(list: List<String>, text: String): List<String> }` (`decode("")` = null = defaults; `encode(emptyList()) == "\n"`)
  - SettingsManager: `getAnnouncementQuickMessages(): List<String>?`, `setAnnouncementQuickMessages(list: List<String>)` (touches the institution key), `isAnnouncementsSoundEnabled()/setAnnouncementsSoundEnabled(Boolean)` (default true, local), `getAnnouncementReadIds(): Map<String, Long>`, `markAnnouncementRead(id: String, sentAt: Long)` (prunes with `AnnouncementReadIds.prune`), institution get/apply branches for the new key.
- [ ] **Step 1: Tests**: `blankIsDefaults` (null), `emptyListStaysEmpty` (`decode(encode(emptyList())) == emptyList()`), `addTrimsCutsAndSkipsDuplicates` ("  merci " added to ["Merci"] unchanged, line breaks become spaces, 50 chars cut to 40), `addStopsAtTwelve`, `removeDropsOne`; `InstitutionSettingsKeysTest` asserts the new key in `ALL`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** "Announcements: quick messages and settings".

### Task 4: Feed (Firestore listener + writes)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/data/announcements/AnnouncementFeed.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/FirebaseRemoteBackend.kt` (top-level `internal fun firebaseSyncOrgIds(settings: SettingsManager): List<String>` extracted from `configuredOrgIdsForSync`), `RemoteBackend.kt`, `SyncCoordinator.kt`, `SheetsRemoteBackend.kt` (`sendVenueAnnouncement(..., sentAt: Long = System.currentTimeMillis())`, Firebase uses it)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/announcements/AnnouncementFeedTest.kt`

**Interfaces:**
- Produces: `class AnnouncementFeed(private val gateway: FirestoreGateway, private val now: () -> Long = System::currentTimeMillis)`:
  - `val documents: StateFlow<List<Announcement>>`
  - `fun listen(orgIds: List<String>)` (restarts only when the set changes; empty stops)
  - `suspend fun publish(announcement: Announcement)` (setPlainDocument merge=false, then adds it to `documents` at once, then deletes docs of that org older than 24 h)
  - `fun stop()`
- [ ] **Step 1: Tests** with an org-aware fake gateway: `publishWritesPlainDocumentInItsOrg`, `snapshotsOfTwoOrgsAreCombined`, `publishShowsAtOnce`, `publishDeletesDocumentsOlderThanADay`, `listenSameOrgsTwiceKeepsListeners`, `publishFailureThrows`.
- [ ] **Step 2–4:** run FAIL, implement, run PASS.
- [ ] **Step 5: Commit** "Announcements: Firestore feed".

### Task 5: View model wiring

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt`
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/platform/AnnouncementFeedback.desktop.kt` (system beep)

**Interfaces:**
- Produces (VM):
  - `val announcementInbox: StateFlow<AnnouncementInboxState>`
  - `val announcementsPanelSpace: StateFlow<AnnouncementSpace?>` (null = closed); `fun openAnnouncements(space: AnnouncementSpace)`, `fun closeAnnouncements()`
  - `fun canSendAnnouncementsFrom(space: AnnouncementSpace): Boolean` (ADMIN true, others `announcementsBilleterieSendEnabled`)
  - `val showSendAnnouncementDialog` (kept), `openSendAnnouncementDialog()` (kept, uses panel space or ADMIN)
  - `sealed interface AnnouncementSendState { Idle; Sending; Sent(destination: List<String>, allVenues: Boolean); Failed }` and `val announcementSendState: StateFlow<AnnouncementSendState>`
  - `fun sendAnnouncement(targetVenueIds: List<Long>, allVenues: Boolean, title: String, message: String)`; `fun finishAnnouncementSend()` (closes window, Idle, raises toast)
  - `val announcementToast: StateFlow<AnnouncementSendState.Sent?>`, `fun clearAnnouncementToast()`
  - `fun acknowledgeAnnouncement(id: String)`, `fun markAnnouncementRead(id: String)`
  - `val announcementQuickMessages: StateFlow<List<String>?>`, `fun setAnnouncementQuickMessages(list: List<String>)`
  - `fun refreshAnnouncementSettings()` (after reception/sound/venues/keep change)
  - `checkForNewAnnouncements(venues)` keeps its name and calls the inbox refresh.
- Steps: replace `_pendingAnnouncements`/`dismissCurrentAnnouncement`; feed started next to `ensureVolunteerPortalService()` in the periodic loop (Firebase only, `firebaseSyncOrgIds`), 60 s tick for keep window and day change; feedback when a card id appears that this session did not show yet and sound is on. Compile desktop: `./gradlew :shared:compileKotlinDesktop` → BUILD SUCCESSFUL. Commit "Announcements: view model".

### Task 6: UI components

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/announcements/AnnouncementBell.kt` (`AnnouncementBell(unread: Int, onClick: () -> Unit, modifier, size: Dp = 40.dp, container: Color = adminFieldColor(), content: Color = onSurface, bordered: Boolean = true)`, `AnnouncementBadge(count: Int, modifier)`)
- Create: `.../announcements/AnnouncementTexts.kt` (`announcementSpaceLabel`, `announcementTargetLabel`, `announcementTime`, space icon)
- Create: `.../announcements/AnnouncementsPanel.kt` (`AnnouncementsPanel(items, unreadCount, canSend, onSend, onRead, onClose, asPage: Boolean)`)
- Create: `.../announcements/AnnouncementSendWindow.kt` (`AnnouncementSendWindow(venues: List<VenueEntity>, quickMessages: List<String>, state: AnnouncementSendState, onDismiss, onSend(ids, allVenues, title, message), onFinished)`)
- Create: `.../announcements/AnnouncementCards.kt` (`AnnouncementCards(cards: List<AnnouncementItem>, onAcknowledge: (String) -> Unit, compact: Boolean)`)
- Create: `.../announcements/AnnouncementsRoot.kt` (`AnnouncementsRoot(viewModel, hideCards: Boolean)`: panel + window + cards + toast)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/AnnouncementComponents.kt` (remove old dialog, popup and button)
- Strings: all 7 locales.
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/announcements/AnnouncementsRenderTest.kt` (panel wide and page, window edit/done/failed, one card and a stack, bell with badge; pictures to `ANNOUNCEMENTS_RENDER_DIR`, assert bytes > 10 000).
- Commit "Announcements: new panel, window and cards".

### Task 7: Bells in every space and hosts

**Files (modify):** `DashboardDesktopScreen.kt` (PillButton → bell), `DashboardScreen.kt` (common), `androidMain/.../AppRootContent.kt` (clock card trailing bell, old dashboard button removed, host `AnnouncementsRoot`), `desktopMain/.../AppRootContent.desktop.kt` (host), `WideBilleterieHomeScreen.kt`, `BilleterieScreens.kt` + `BilleteriePhoneHome.kt` (top bar bell, bottom pill removed), `BilleterieScannerUi.kt` + `.desktop.kt`, `PosScreen.kt` (rail bell), `CloakroomScanScreen.kt` (white bell), `billetterie/BilleterieHomeParts.kt` (`BilleterieBellCircle`, `BilleterieAnnouncePill` removed).
- Bell always shown (list readable); "Faire une annonce" inside the panel only when `canSendAnnouncementsFrom(space)`.
- Compile desktop and Android (`:shared:compileKotlinDesktop`, `:shared:compileDebugKotlinAndroid`). Commit "Announcements: bell in every space".

### Task 8: Settings > Annonces

**Files:** `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/AnnouncementsSettingsSection.kt` (rewrite on `SettingsBlock`/`SettingsSwitchRow`; new params `quickMessages: List<String>?`, `onQuickMessagesChange: ((List<String>) -> Unit)?`, `onChanged: () -> Unit`), hosts in `SettingsScreen.desktop.kt` and Android `SettingsScreen.kt`.
- Réception: Recevoir les annonces; under it Son et vibration, Lieux suivis pills (Tous + venues, Tous exclusive), Garder les annonces segmented (15 min, 30 min, 1 h, 2 h, 4 h). Envoi (admin only) with "Admin" StatusPill: send switch, quick message chips with remove, field + Ajouter.
- Render test case in Task 6's test file. Commit "Announcements: settings page".

### Task 9: Full verification

- `./gradlew :shared:desktopTest` all green; `:shared:compileDebugKotlinAndroid` green; render pictures looked at against the mockup boards.
