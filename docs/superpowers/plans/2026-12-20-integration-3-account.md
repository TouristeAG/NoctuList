# Intégration, Part 3: the NoctuList Account Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** From a card of the Intégration board, an admin creates the person's NoctuList account: by hand in the existing add-volunteer window, already filled in, or by sending the account-creation form with the answers the admin chose to prefill. An account created by any volunteer form (from a card or from the Volunteers screen) waits for an admin's validation; a refusal removes what the form created. The card says where the account stands, and a card whose e-mail or phone belongs to a volunteer says so.

**Architecture:** The form document `volunteerSignupForms/{formId}` stays the single source of truth for a pending account: the app adds three fields at creation (`prefill`, `onboardingPersonId`, `reviewRequired`), the public page answers with the distinct status `REVIEW` when asked, and an admin turns it into `SUBMITTED` (the unchanged processing then creates the volunteer) or `REFUSED` (never processed, only cleaned). Each of those two moves is one transaction on the form (`claimDocument` with a status precondition), so two admins acting at once cannot both win. The card only stores `noctulist { state, formId, volunteerId, at, uid }`; what it shows is derived from the form document by one pure function, the same on every device. The app asks for validation only once it has checked that the published site and rules can honour it. The server gains the refusal clean-up (with the only irreversible step of this part: deleting a login account, under conditions checked against Google's own clocks) and writes the card when it creates the volunteer.

**Tech Stack:** Kotlin Multiplatform (`commonMain` is JVM only), Compose Multiplatform 1.7.3, GitLive Firestore, kotlin.test; static site in `webform/` (plain ES modules); TypeScript on Node 22 with `firebase-functions` 7 and `firebase-admin` 14, `node --test`, the Firebase emulators (auth, firestore, storage, functions).

**Spec:** `docs/superpowers/specs/2026-12-18-integration-design.md`, section « Partie 3 : le compte NoctuList », with « Décidé avec le propriétaire », « À éviter », « Comment retenir un compte en attente de validation », « Données » (`noctulist`, the four institution keys), « Règles Firestore », « Textes », « Tests », « Mise en ligne », « Mes choix, à vérifier ». Parts 1 and 2 are built (plans next to this one). Part 4 (Google Workspace) is not in this plan: the fiche's block « Comptes » only gets its NoctuList row.

**Look:** the approved mockup is `.superpowers/brainstorm/5503-1797607606/content/integration-v1.html` in the parent checkout (`/Users/leonardomondada/Documents/DEV/NoctuList PC Edition/`, read only). Its tab « Comptes » shows the send window and the review window, its tab « Fiche » the block « Comptes », its tab « Réglages » the blocks « Comptes » and « Données ». Open it before Tasks 7 to 10. The owner asked for interfaces that are really good-looking, in the app's style, with settings that are tidy, in the right place and understood without help.

## Global Constraints

- **Rules go from 26 to 27** (Task 11): `firebase/firestore.rules`, its byte-identical copy `shared/src/commonMain/composeResources/files/firestore.rules` (`cmp` must print nothing) and `NOCTULIST_FIRESTORE_RULES_VERSION`. No Storage rule changes. Nothing publishes them: no `firebase deploy`, no rules publishing, no hosting or functions deploy, no call to a real Google API or Firebase project from a test, no push. What the owner does is the last section.
- **Form document**, verbatim, `orgs/{orgId}/volunteerSignupForms/{formId}`. Written by the app at creation, for volunteer forms only (a `GUEST` form never gets any of them): `reviewRequired: true` (the key is absent when validation is not asked), `prefill` (a map with any of `firstName`, `lastName`, `email`, `phone`, `dateOfBirth`, `gender`; absent when nothing is prefilled), `onboardingPersonId` (absent for a form made on the Volunteers screen). Written later: `reviewedAt` (validation), `refusedAt` (refusal), both in milliseconds. Statuses: `OPEN`, `SUBMITTED`, `REVIEW`, `REFUSED`, `CANCELLED`, and the existing claim status `PROCESSING`.
- **A `REFUSED` or `REVIEW` form never passes through `PROCESSING`.** Devices take over a stale `PROCESSING` claim as a submitted answer; a refused form that had been claimed would become a volunteer.
- **Card**, verbatim: `noctulist: { state, formId, volunteerId, at, uid }` on `onboardingPeople/{personId}`. Stored `state` is one of `NONE`, `FORM_SENT`, `ACTIVE`, `REFUSED` (`TO_REVIEW` is read but never written: it is derived). The key is absent while the state is `NONE` and nothing else is set, so the cards and vectors of Parts 1 and 2 keep their shape.
- **Institution keys**, verbatim, all in `FIREBASE_ONLY_KEYS`: `onboarding_prefill_enabled` (default `true`), `onboarding_prefill_fields` (default `FIRST_NAME,LAST_NAME,EMAIL,PHONE`), `onboarding_duplicates_enabled` (default `true`), `volunteer_signup_review_enabled` (default `true`).
- **Who may do what** is enforced in the rules and in the view-model function, never only by hiding a button. Creating a form: any team device, as today. Creating a form from a card, « Créer à la main », « Lier à ce profil », cancelling a form: the admin area, on a device whose account is `admin` or `member`. Validating and refusing: the admin area of the app, roles `admin` and `member` under the rules. Prefill defaults, the duplicates switch and the validation switch: the organisation admin. The public page: one write, the answer. The server: everything, through the Admin SDK.
- **Validation is asked only when it can be honoured**: the setting is on, the published site carries the marker `noctulist-signup-page 2` and the published rules are 27 (Task 4). Otherwise the form is created as today, without `reviewRequired`, and every window that creates a link says so.
- Guest forms keep their behaviour everywhere: no validation, no prefill, same texts except the end screen (Task 12).
- Personal data: a prefilled value lives only in the form document (never in a link, a log, a setting or a local list). `prefill` is emptied when the form is validated, refused or cancelled, and goes with the document when it expires. The link is `…/s/{orgId}/{formId}` and nothing else.
- A password is never stored or logged anywhere after it is sent. This part touches no password: the person types it on the public page, which hands it to Firebase Auth.
- Logs, on devices and on the server, carry ids, counts and codes only: never a name, an e-mail, a phone, a prefilled value, a link or a token. The existing line `Portal: registered volunteer ${created.name}…` is fixed in Task 5.
- Every write goes through `FirestoreGateway` (refused while `RequiredUpdateLock` is engaged). The UI disables its actions when the lock is engaged or the server is unreachable, with the reason readable, as in Parts 1 and 2.
- The Intégration data is for admins only: nothing of this part appears outside the admin area of the app. No e-mail is sent without a click of an admin, and none at validation or refusal.
- No new library, app side, site side or server side.
- Tests are pure and offline: `FakeGateway` (`portal/PortalServiceFakes.kt`), fakes for the site fetch and the mail, the emulators for rules and functions. Every rule of this plan is written test first.
- UI: match the mockup with Material 3 theme roles and `SettingsKit`. Layout rules learned in Parts 1 and 2, binding: text gets the weight and buttons keep their size; under the compact width (600 dp) a button goes under a long text; nothing important sits behind a two-line ellipsis on a phone; the reason an action is unavailable stays readable; a one-line status text ends without a period, a sentence of two or more ends with one; one name for one thing across all strings (« formulaire », « compte », « fiche », « bénévole », « lien »).
- Copy: French is the reference and is given in the tasks, verbatim. Short sentences, "tu", no em dash, no AI-sounding phrasing, a subtitle only when it adds information. Every new app string in the 7 Compose locales (`values`, `-fr`, `-es`, `-zh-rTW`, `-zh-rCN`, `-la`, `-hi`), translated in the same register; `python3 scripts/check-i18n.py` must pass. Web strings in the 5 languages of `portal-i18n.js` (`en`, `fr`, `es`, `de`, `it`). No plural resources: a count that changes the sentence gets a `_one` and a `_many` key.
- `webform/` exists twice: Gradle's `syncWebFormResources` copies it into `shared/src/commonMain/composeResources/files/webform/`. After any change under `webform/` (and after `npm run build` in `webform/functions`), run one Gradle compile and commit both copies. Changed scripts get a new `?v=` tag where they are imported (`review-1`), as the site already does.
- Gradle: prefix `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, one task per call, never `./gradlew --stop`. An "IR lowering" error means rerun the task. After any Gradle run: `/usr/bin/git checkout -- shared/src/desktopMain/resources/*.dylib`. Before reporting a task: `./gradlew :shared:desktopTest` (whole suite, no failure other than `FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode…`, already failing on `main`), and when UI, strings, `androidMain` or `desktopMain` were touched also `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm` and `python3 scripts/check-i18n.py`.
- Git: use `/usr/bin/git`, on the branch and worktree named in the dispatch (cut from the tip of `feature/integration-forms`). Commit with explicit paths. Never commit `.DS_Store`, `.claude/`, `guides/`, `.superpowers/` or the dylibs. Never `git stash`. No Co-Authored-By or attribution lines. Implementers dispatch no subagent.

## Plan Decisions

The spec left these open, or the code forced them. Each is decided here, with why and what it costs if wrong.

1. **The personal password is already in the form.** Step 1 of `signup.js` asks for the e-mail and a password typed twice (strength meter, `createUserWithEmailAndPassword`). Nothing is planned for it. Cost if wrong: none, the owner's request is already met.
2. **The login account is created by the public page at step 1, before anything is submitted**, and this plan keeps that. « Le compte peut déjà être créé de manière temporaire » is therefore literal: during the wait the person owns a login with no profile behind it. Cost if wrong: making the server create the account at validation would need the password kept somewhere, which the spec forbids.
3. **The app learns that the site can handle validation by reading the page**: `signup.html` gets the comment `<!-- noctulist-signup-page 2 -->` and the app fetches `{site}/signup.html` and looks for it, exactly as the PhotoBooth does with `noctulist-photobooth-page 1`. The rules are probed with a write of `volunteerSignupForms/rulesProbe`, refused by rules 27 and accepted by older ones (then removed). A ready answer is remembered per organisation and rules version on the device. Why: the app has no other knowledge of the deployed site, and the server's version does not matter here (every path works without it). Cost if wrong: a site served from a host the device cannot reach is never seen as ready, and validation stays off for links made on that device.
4. **When the app cannot tell (site unreachable, offline, timeout), the form is created without validation**, and the window says « Ce compte sera actif sans validation ». Why: asking for validation on a site or rules that cannot honour it blocks the person at the last step of the form, which is worse than an unvalidated account (today's behaviour). Cost if wrong: an account slips past validation on a bad connection; the admin sees it in the window before sharing the link.
5. **Prefill needs the new site only, validation needs the new site and rules 27.** With an old site the prefill switch is disabled with its reason. Why: an old page ignores `prefill`, so writing it would only store personal data for nothing.
6. **A refused form is never claimed.** Device and server clean a `REFUSED` document directly and idempotently (photo, card, document). Why: see Global Constraints; this is the one way a refused person could get an access.
7. **A login account is deleted on refusal only when all of this holds**, checked by the server after re-reading the form: the form is `REFUSED`, a volunteer form with `reviewRequired`; the account has the password provider only; its e-mail equals the form's; its creation time is not earlier than the form document's own Firestore creation time (`snapshot.createTime`, Google's clock on both sides, not the device's `createdAt`); no volunteer and no guest of any organisation of the project carries its uid; no portal page exists for it in any organisation; no other form of any organisation names it. One failed read, more than 200 organisations, or one condition not met: the account stays. Why: it is the only irreversible action of this part. Cost if wrong: a login without any access is left behind, which the spec already accepts.
8. **Rules 27 also guard `REFUSED`, and fence the admin's write.** A form in `REVIEW` can only be changed by `admin` or `member`, only into `SUBMITTED` or `REFUSED`, and only through the keys `status`, `reviewedAt`, `refusedAt`, `prefill`, `lastModified`; `REVIEW` and `REFUSED` can never be written by a member on a form that is not in `REVIEW`; a `REFUSED` form can only be deleted, by `admin` or `member`. The spec only asked for the role check. Why: without it a door device could mark any form refused with a uid of its choice, and the server would consider deleting that account.
9. **The card's state is derived, and a seventh display state exists.** `accountState()` returns `NONE`, `FORM_SENT`, `LINK_EXPIRED`, `TO_REVIEW`, `CREATING`, `ACTIVE`, `REFUSED`. `CREATING` (« Compte en création ») covers the seconds to minutes between a validation and the volunteer's creation; the spec's five labels had no word for it. Cost if wrong: one more label to translate.
10. **The device or server that creates the volunteer writes the card, and an admin device repairs what was missed.** An old device, an old server or a device of role `door` cannot write the card. Any device with the board open then finds the volunteer by the account's uid (written on the card at validation) or, failing that, by the card's e-mail among volunteers that have an account, and sets `ACTIVE`. Cost if wrong: a person who registered with another e-mail than the card's, through an old device, stays « Formulaire envoyé » until the link's 7 days pass; « Lier à ce profil » or « Créer à la main » remain.
11. **« Envoyer le formulaire » is one window in two steps**: choose the prefill, then « Créer le lien », then the link with copy, QR code and e-mail. The mockup showed everything at once. Why: the prefill is part of the document the link points to; this is the « relecture avant envoi » the owner asked for, and nothing is stored before the admin confirms.
12. **Correcting a value in the send window changes the prefill only**, not the card. The card is corrected in the fiche.
13. **Dates and genders are prefilled only when certain.** A date is read day first (`12.03.2002`, `12/03/2002`), month first only when the second number is above 12, ISO as is; anything else is shown but not sent. A gender is prefilled only when its whole text is one of a short list (Task 2). The person can change everything on the form.
14. **Duplicates: e-mail compared trimmed and lower-cased; phones compared on digits**, without a leading `00` and without one leading `0`, equal or one ending with the other when the shorter has at least 8 digits (`+41 79 555 01 42` matches `079 555 01 42`). Cost if wrong: a false « Déjà bénévole » banner; linking asks for confirmation.
15. **« Comptes à valider » on the Volunteers screen lists every volunteer form in `REVIEW`**, those sent from a card included (marked « Intégration »). Why: when the space is turned off or the card is archived or deleted, the request must stay reachable.
16. **A form in `REVIEW` waits without limit.** No automatic refusal, no reminder. The count is on the Volunteers screen and on the cards.
17. **Sending a new form, « Créer à la main » and « Lier à ce profil » cancel the card's open form** (status `CANCELLED`, by transaction, only when it is still `OPEN`; then deleted). A form already answered is never cancelled: the action is refused and the window says the answer arrived.
18. **Any device removes an expired `OPEN` form that carries `prefill`**, not only the device that created it, so prefilled values do not outlive the link when that device is switched off.
19. **The mail that sends the form is plain text, in the app's language, sent by the device's Gmail when it is signed in (`GmailAuth`), otherwise by the site's relay** (`SiteMailRelay`, the link then waits in `mailOutbox` until sent, as QR mails do). Its text is in Task 8.
20. **Names in the texts.** The public page says « Noctuspace » (its manifest's name). In the app the switch sits in the page titled « Fonctions en ligne », under « Plateforme bénévole »: those are the existing names for what the spec calls « En ligne » and « NoctuSpace », and they are not renamed here.
21. **`SERVER_VERSION` becomes `1.1.0`** for the record; the app does not gate anything on it.
22. **The Part 1 rules probe is left as it is.** It answers "26 or newer"; after the bump each device asks once more and stores 27.
23. **NoctuSpace's text for a signed-in person without a profile is reworded once for everyone** (the page cannot read the form, so it cannot know a validation is pending).

## Review Focus

There is no Compose UI test harness; on-screen behaviour is checked in Task 14. These five would hurt a real person; each is pinned by the test named.

1. A permanent guest registers as a volunteer with the login they already have, and the request is refused: their login must survive. (Task 13, `anAccountThatExistedBeforeTheFormIsKept`, `anAccountLinkedToAGuestIsKept`.)
2. A refused person gets an access anyway, because a device took the refused form for a stale claim. (Task 5, `aRefusedFormIsNeverProcessed`; Task 13, `aRefusedFormNeverBecomesAVolunteer`.)
3. Someone fills the whole form and cannot send it, because the app asked for validation before the site or the rules could handle it. (Task 4, `reviewIsAskedOnlyWhenSiteAndRulesAreReady`; Task 11, `thePageMustAnswerReviewExactlyWhenAsked`.)
4. Two admins open the same request, one validates while the other refuses: one outcome, never an account that is both. (Task 5, `validateAndRefuseAtOnceOneWins`.)
5. A device that is not up to date, or a door device, activates an account that waits for validation. (Task 5, `aFormInReviewIsNotProcessed`; Task 11, `aDoorDeviceCannotValidateRefuseOrDeleteAPendingForm`.)

## Mixed versions

| Pair | What happens |
|---|---|
| New app, old site | No marker: no `reviewRequired`, no `prefill`. Accounts are created as today; the windows say why. |
| New app, new site, rules 26 or older | The probe is accepted: no `reviewRequired`. Prefill works. |
| Old app, new site, rules 27 | Its forms carry no `reviewRequired`: created as today. It ignores `REVIEW`, `REFUSED` and `CANCELLED` (it only reads `SUBMITTED` and stale `PROCESSING`), and its clean-up only deletes `OPEN` forms. |
| New app, new site, rules 27, old server | `REVIEW` is ignored by the old server. A validated form is processed by it without writing the card (decision 10 repairs). `REFUSED` is ignored by it: a device cleans after 2 minutes and the login stays, as without a server. |
| New app, new site, rules 27, no server | Devices process validated forms after their usual 2 minutes and clean refused ones after 2 minutes. |
| Rules 27, old site, a form with `reviewRequired` | Cannot be created by the app (decision 3). If the site is rolled back afterwards, the old page's answer is refused and the person sees the page's closed-link message: the owner section says to publish site and rules together. |

## File Structure

New, app: `onboarding/OnboardingAccountLogic.kt` (card account, derived state, duplicates), `onboarding/OnboardingPrefill.kt`, `onboarding/OnboardingAccountActions.kt`, `portal/SignupFormView.kt`, `portal/SignupReviewReadiness.kt`, `email/SignupFormMail.kt`, `ui/screens/onboarding/OnboardingAccountBlock.kt`, `OnboardingSendFormDialog.kt`, `ui/components/SignupReviewDialog.kt`, `ui/components/settings/OnboardingAccountsBlock.kt`. New, tests: one test file per logic file, `firebase/tests/rules/signup-review.test.mjs`, `firebase/tests/site-unit/signup.test.mjs`, `firebase/tests/functions/signup-review.test.mjs`, `webform/functions/test/signup-review.test.mjs`. New, server: `webform/functions/src/signupReview.ts`. Everything else is a modification of a file named in its task.

---

### Task 1: The account on the card

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingModels.kt`, `OnboardingCodec.kt`, `OnboardingService.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingAccountLogic.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/SignupFormView.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/PortalDocuments.kt` (status constants)
- Modify: `webform/functions/test/onboarding-cases.json` (array `accountPatches`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingAccountLogicTest.kt`, `OnboardingCodecTest.kt`, `OnboardingServiceTest.kt`; `shared/src/commonTest/kotlin/com/eventmanager/app/portal/SignupFormViewTest.kt`; `shared/src/desktopTest/kotlin/com/eventmanager/app/onboarding/SharedOnboardingCasesTest.kt`

**Interfaces:**
- Consumes: `OnboardingPerson`, `personFromMap`, `personToMap`, `tombstoneMap`, the service's private `patch`, `firestoreMillis`, `firestoreMillisOf`.
- Produces:

```kotlin
// OnboardingModels.kt
enum class OnboardingAccountState { NONE, FORM_SENT, TO_REVIEW, ACTIVE, REFUSED }
data class OnboardingAccount(val state: OnboardingAccountState = OnboardingAccountState.NONE, val formId: String = "",
    val volunteerId: String = "", val at: Long = 0L, val uid: String = "")
// OnboardingPerson gains, last: val account: OnboardingAccount = OnboardingAccount()

// VolunteerSignupForm.Companion gains
const val STATUS_REVIEW = "REVIEW"; const val STATUS_REFUSED = "REFUSED"; const val STATUS_CANCELLED = "CANCELLED"
const val RULES_PROBE = "rulesProbe"

// portal/SignupFormView.kt
/** One document of volunteerSignupForms as the admin screens read it. Never logged. */
data class SignupFormView(val formId: String, val status: String, val guest: Boolean, val createdAt: Long, val expiresAtMillis: Long,
    val submittedAt: Long, val reviewedAt: Long, val refusedAt: Long, val reviewRequired: Boolean, val onboardingPersonId: String,
    val prefill: Map<String, String>, val uid: String, val email: String, val firstName: String, val lastName: String,
    val phone: String, val dateOfBirth: String, val gender: String, val photoPath: String)
fun signupFormViewFromMap(formId: String, map: Map<String, Any?>): SignupFormView?   // null for the id rulesProbe and for a map without status
fun reviewQueue(forms: List<SignupFormView>): List<SignupFormView>                   // volunteer forms in REVIEW, oldest submittedAt first

// OnboardingAccountLogic.kt
enum class AccountDisplay { NONE, FORM_SENT, LINK_EXPIRED, TO_REVIEW, CREATING, ACTIVE, REFUSED }
fun accountState(account: OnboardingAccount, form: SignupFormView?, formsLoaded: Boolean, now: Long): AccountDisplay
fun accountPatch(account: OnboardingAccount, now: Long): Map<String, Any?>   // { noctulist: {state, formId, volunteerId, at, uid}, lastModified }
fun activePatch(formId: String, volunteerId: String, now: Long): Map<String, Any?>
fun refusedPatch(formId: String, now: Long): Map<String, Any?>

// OnboardingService
suspend fun setAccount(id: String, account: OnboardingAccount): Boolean
```

- Rules the tests pin:
  - Codec: `noctulist` is read leniently (a missing map, an unknown state or a non-map give the default account); it is written by `personToMap` only when the account differs from the default; `tombstoneMap` never carries it. Text values are cut to 64 characters.
  - `accountState`: stored `ACTIVE` is `ACTIVE` whatever the form. Stored `NONE` is `NONE`. Stored `REFUSED` is `REFUSED`. Stored `FORM_SENT` or `TO_REVIEW`: with the form present, `OPEN` and `now < expiresAtMillis` is `FORM_SENT`, `OPEN` and expired is `LINK_EXPIRED`, `REVIEW` is `TO_REVIEW`, `SUBMITTED` and `PROCESSING` are `CREATING`, `REFUSED` is `REFUSED`, `CANCELLED` is `LINK_EXPIRED`; with the forms loaded and the form absent, `LINK_EXPIRED` once `now >= account.at + VolunteerSignupForm.VALIDITY_MILLIS`, `FORM_SENT` before; with the forms not loaded, `FORM_SENT` (stored `TO_REVIEW`: `TO_REVIEW`).
  - `setAccount` goes through `patch` (an unknown card is refused) with `accountPatch`; all five keys are written each time, so a merge never leaves a stale `volunteerId`.
  - `signupFormViewFromMap`: `guest` is `holderType == "GUEST"`; `prefill` keeps string values of the six known keys only; `reviewRequired` is true for the boolean `true` only.

- [ ] **Step 1: Add to `onboarding-cases.json`** the array `accountPatches`: `{ "kind": "ACTIVE", "formId": "form-1", "volunteerId": "vol-1", "now": 1766000100000, "patch": { "noctulist": { "state": "ACTIVE", "formId": "form-1", "volunteerId": "vol-1", "at": 1766000100000, "uid": "" }, "lastModified": 1766000100000 } }` and the same for `REFUSED` with an empty `volunteerId`. The server reproduces them in Task 13.
- [ ] **Step 2: Write the failing tests.**
  - `OnboardingCodecTest`: `aCardWithoutAccountKeepsItsOldShape` (`personToMap` of a default account has no `noctulist` key; the shared case `people` still matches); `anAccountRoundTrips`; `aDamagedAccountIsNone`; `aTombstoneForgetsTheAccount`.
  - `OnboardingAccountLogicTest`: `anOpenFormIsFormSent`; `anOpenFormPastItsDateIsExpired`; `aFormInReviewIsToReview`; `aValidatedFormIsCreatingUntilItIsGone`; `anActiveCardStaysActiveWhateverTheFormSays`; `aFormRemovedBeforeItsDateStaysFormSent`; `aFormRemovedAfterSevenDaysIsExpired`; `aRefusedFormShowsRefusedBeforeTheCardSaysSo`; `aCancelledFormIsExpired`; `nothingIsGuessedBeforeTheFormsAreLoaded`; `twoDevicesWithTheSameDocumentsShowTheSameState` (the function has no other input than its four arguments: call it twice).
  - `SignupFormViewTest`: `aRulesProbeIsNotAForm`; `aGuestFormIsMarked`; `prefillKeepsKnownKeysOnly`; `theQueueHoldsVolunteerFormsInReviewOldestFirst` (a guest form in `REVIEW` and a volunteer form in `SUBMITTED` are left out).
  - `SharedOnboardingCasesTest.accountPatchesMatchTheSharedCases`.
  - `OnboardingServiceTest`: `settingTheAccountWritesAllFiveKeys`; `anUnknownCardGetsNoAccount`.
- [ ] **Step 3: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*" --tests "com.eventmanager.app.portal.SignupFormViewTest"`; expected: compilation fails.
- [ ] **Step 4: Implement.**
- [ ] **Step 5: Run** the same command; expected: pass. Restore the dylibs.
- [ ] **Step 6: Commit** `Intégration: the account on the card and its state read from the form`.

---

### Task 2: Prefill and duplicates

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingPrefill.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingAccountLogic.kt` (duplicates)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingPrefillTest.kt`, `OnboardingAccountLogicTest.kt`

**Interfaces:**
- Consumes: `valueOf(person, fields, target)` and `fold` of `OnboardingBoardLogic.kt`; `PortalInputValidator.cleanName`, `cleanPhone`, `cleanEmail` (`portal/PortalDocuments.kt`); `Gender`, `Volunteer`.
- Produces:

```kotlin
// OnboardingPrefill.kt
enum class PrefillField(val key: String) { FIRST_NAME("firstName"), LAST_NAME("lastName"), EMAIL("email"), PHONE("phone"), BIRTH_DATE("dateOfBirth"), GENDER("gender") }
val DEFAULT_PREFILL_FIELDS: Set<PrefillField>                       // FIRST_NAME, LAST_NAME, EMAIL, PHONE
fun prefillFieldsFromSetting(raw: String): Set<PrefillField>        // comma separated names; unknown names dropped; blank gives the default
fun prefillFieldsToSetting(fields: Set<PrefillField>): String       // enum order; "NONE" for an empty set
data class PrefillRow(val field: PrefillField, val shown: String, val value: String?, val checked: Boolean)   // value: what the form would receive, null when not usable
fun prefillRows(person: OnboardingPerson, fields: List<OnboardingField>, defaults: Set<PrefillField>): List<PrefillRow>
fun prefillValue(field: PrefillField, text: String): String?        // the cleaned value, null when it cannot be prefilled
fun prefillMap(rows: List<PrefillRow>): Map<String, String>         // checked rows with a value
fun recogniseGender(text: String): Gender?
fun birthDateIso(text: String): String?
data class VolunteerDraft(val firstName: String, val lastName: String, val email: String, val phone: String, val dateOfBirthIso: String, val gender: Gender?)
fun volunteerDraft(person: OnboardingPerson, fields: List<OnboardingField>): VolunteerDraft

// OnboardingAccountLogic.kt
enum class DuplicateReason { EMAIL, PHONE, BOTH }
data class VolunteerMatch(val volunteer: Volunteer, val reason: DuplicateReason)
fun emailKey(text: String): String
fun phoneKey(text: String): String
fun phonesMatch(a: String, b: String): Boolean
fun volunteerMatches(person: OnboardingPerson, fields: List<OnboardingField>, volunteers: List<Volunteer>, orgId: String): List<VolunteerMatch>   // e-mail matches first, 3 at most
```

- Rules:
  - First and last name come from `FIRST_NAME` and `LAST_NAME`; when both are blank, `FULL_NAME` is cut at its first space (spec). Values go through the portal's own cleaners, so what is prefilled is what the page and the rules accept.
  - `birthDateIso`: `yyyy-MM-dd` as is; `d.M.yyyy`, `d/M/yyyy`, `d-M-yyyy` day first, month first only when the second number is above 12; a two-digit year, a year outside 1900 to the current one, or anything else is `null`.
  - `recogniseGender`: the folded whole text equals one of: `FEMALE` `femme`, `f`, `feminin`, `female`, `woman`, `madame`, `mme`, `mujer`, `femenino`, `frau`, `weiblich`, `donna`, `femmina`, `女`; `MALE` `homme`, `h`, `m`, `masculin`, `male`, `man`, `monsieur`, `mr`, `hombre`, `masculino`, `mann`, `mannlich`, `uomo`, `maschio`, `男`; `NON_BINARY` `non binaire`, `nonbinaire`, `non binary`, `nonbinary`, `no binario`, `nb`, `divers`, `非二元`; `OTHER` `autre`, `other`, `otro`, `otra`, `andere`, `altro`. Nothing gives `PREFER_NOT_TO_DISCLOSE`. A text with anything more (« Femme cis », « F / H ») is `null`.
  - `prefillRows`: always six rows in enum order. `shown` is the card's text. `checked` is `field in defaults && value != null`.
  - `emailKey`: trimmed, lower-cased. `phoneKey`: digits only, without a leading `00`, then without one leading `0`. `phonesMatch`: both keys non-empty, and equal or the longer ends with the shorter when the shorter has at least 8 digits.
  - `volunteerMatches`: volunteers of this organisation (`firebaseOrgId` blank or equal to `orgId`) whose `emailKey` equals the card's non-blank e-mail key, or whose phone matches the card's.

- [ ] **Step 1: Write the failing tests.**
  - `OnboardingPrefillTest`: `theDefaultSettingIsTheFourContactFields`; `anEmptyChoiceIsKept` (`NONE` round trips to an empty set); `aFullNameIsCutAtItsFirstSpace`; `aSwissDateIsReadDayFirst` (`12.03.2002` gives `2002-03-12`); `aMonthFirstDateIsRecognisedOnlyWhenItCannotBeADay` (`03/25/2002` gives `2002-03-25`, `03/12/2002` gives `2002-12-03`); `aDateWithoutAFullYearIsNotPrefilled`; `aPlainGenderIsRecognised` (« Femme », « homme », « F », « Non-binaire »); `aGenderWithMoreWordsIsNotGuessed`; `anInvalidPhoneIsShownButNotSent` (the row has `shown`, `value == null`, `checked == false`); `onlyCheckedRowsWithAValueAreSent`; `anEmailIsLowerCasedLikeThePage`; `aDraftCarriesWhatTheCardKnows`.
  - `OnboardingAccountLogicTest`: `sameEmailInAnotherCaseIsADuplicate`; `anInternationalAndANationalNumberMatch` (`+41 79 555 01 42`, `079 555 01 42`, `0041795550142`); `shortNumbersNeverMatchByTheirEnd` (`5550142` against `+41795550142` is false); `aBlankEmailMatchesNobody`; `aVolunteerOfAnotherOrganisationIsNotADuplicate`; `emailMatchesComeFirstAndThreeAtMost`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`; expected: compilation fails.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** the same command; expected: pass. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: prefill values and duplicate matching`.

---

### Task 3: The four settings

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/InstitutionSettings.kt`, `SettingsManager.kt` (as `onboarding_server_check` is wired: constant, `ALL`, `FIREBASE_ONLY_KEYS`, getter and setter, `rowValue`, `applyInstitutionSettingFromRemote`)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt` (next to `onboardingServerCheck`, L1490)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/sync/SettingsManagerSpacesTest.kt`

**Interfaces:**
- Produces:

```kotlin
// InstitutionSettingsKeys
const val ONBOARDING_PREFILL_ENABLED = "onboarding_prefill_enabled"; const val ONBOARDING_PREFILL_FIELDS = "onboarding_prefill_fields"
const val ONBOARDING_DUPLICATES_ENABLED = "onboarding_duplicates_enabled"; const val VOLUNTEER_SIGNUP_REVIEW_ENABLED = "volunteer_signup_review_enabled"
// SettingsManager
fun isOnboardingPrefillEnabled(): Boolean; fun setOnboardingPrefillEnabled(enabled: Boolean)
fun getOnboardingPrefillFields(): String; fun setOnboardingPrefillFields(raw: String)      // stored as given, 120 characters at most
fun isOnboardingDuplicatesEnabled(): Boolean; fun setOnboardingDuplicatesEnabled(enabled: Boolean)
fun isVolunteerSignupReviewEnabled(): Boolean; fun setVolunteerSignupReviewEnabled(enabled: Boolean)
fun getSignupReviewReadyVersion(orgId: String): Int; fun setSignupReviewReadyVersion(orgId: String, version: Int)   // device-local, as getOnboardingRulesReadyVersion
// EventManagerViewModel
val onboardingPrefillEnabled: StateFlow<Boolean>; val onboardingPrefillFields: StateFlow<Set<PrefillField>>
val onboardingDuplicatesEnabled: StateFlow<Boolean>; val volunteerSignupReviewEnabled: StateFlow<Boolean>
fun setOnboardingPrefillEnabled(enabled: Boolean); fun setOnboardingPrefillFields(fields: Set<PrefillField>)
fun setOnboardingDuplicatesEnabled(enabled: Boolean); fun setVolunteerSignupReviewEnabled(enabled: Boolean)
```

- Rules: the three `onboarding_*` setters follow `setOnboardingServerCheck` exactly (service present, lock, reachability, `isOnboardingOrgAdmin`). `setVolunteerSignupReviewEnabled` follows `setVolunteerPortalAutoAccess` (L3857), the guard of the page « Fonctions en ligne ». All four flows are refreshed where `publishOnboardingSettings` and the portal settings refresh already run, so a change made on another device shows.

- [ ] **Step 1: Write the failing tests**: for each key, the assertions `SettingsManagerSpacesTest` makes for `onboarding_server_check` (default, in `ALL`, in `FIREBASE_ONLY_KEYS`, round trip through `rowValue` and `applyInstitutionSettingFromRemote`), named `thePrefillSwitchIsOnByDefaultAndSynced`, `thePrefillFieldsAreSyncedAsText`, `theDuplicatesSwitchIsOnByDefaultAndSynced`, `theReviewSwitchIsOnByDefaultAndSynced`; and `theReviewReadinessIsRememberedPerOrganisation`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.sync.SettingsManagerSpacesTest"`; fails to compile. Implement; pass. Restore the dylibs.
- [ ] **Step 3: Commit** `Intégration: settings for prefill, duplicates and account validation`.

---

### Task 4: Forms that ask for validation, and when

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/SignupReviewReadiness.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/PortalDocuments.kt` (`VolunteerSignupForm`), `VolunteerPortalService.kt` (region « Registration links »)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/SignupReviewReadinessTest.kt`, `VolunteerPortalServiceTest.kt`

**Interfaces:**
- Consumes: `photoBoothFetchText` and the shape of `PhotoBoothShareReadiness`; `OnboardingRulesProbe` for the "refused and readable means published" pattern; `isFirestorePermissionDenied`; Task 1's `SignupFormView`.
- Produces:

```kotlin
// SignupReviewReadiness.kt
enum class ReviewReadiness { READY, SITE_OUTDATED, RULES_OUTDATED, UNKNOWN }
class SignupReviewReadiness(private val gateway: FirestoreGateway, private val siteBase: () -> String,
    private val readyVersion: (orgId: String) -> Int, private val saveReadyVersion: (orgId: String, version: Int) -> Unit,
    private val fetchText: suspend (url: String) -> String? = ::photoBoothFetchText,
    private val serverReachable: () -> Boolean = gateway::isServerReachable, private val timeoutMs: Long = 10_000L) {
    suspend fun siteKnowsReview(): Boolean?          // true: marker found; false: page answered without it, or no site address; null: no answer
    suspend fun check(orgId: String): ReviewReadiness
    companion object { const val SITE_MARKER = "noctulist-signup-page 2"; const val PAGE = "/signup.html" }
}
fun reviewRequiredFor(settingOn: Boolean, readiness: ReviewReadiness): Boolean     // settingOn && readiness == READY

// PortalDocuments.kt: VolunteerSignupForm gains (all defaulted, so the device-local list of older versions still decodes)
val reviewRequired: Boolean = false, val onboardingPersonId: String = ""
fun toFirestoreMap(associationName: String, prefill: Map<String, String> = emptyMap()): Map<String, Any?>

// VolunteerPortalService
data class SignupFormOptions(val reviewRequired: Boolean = false, val prefill: Map<String, String> = emptyMap(), val onboardingPersonId: String = "")
val signupForms: StateFlow<List<SignupFormView>>
val signupFormsLoaded: StateFlow<Boolean>
suspend fun createSignupForm(holderType: PortalHolderKind = PortalHolderKind.VOLUNTEER, venueName: String = "", options: SignupFormOptions = SignupFormOptions()): VolunteerSignupForm?
/** OPEN to CANCELLED in one transaction, prefill emptied, then the document is deleted. False when the form is no longer OPEN. */
suspend fun cancelSignupForm(formId: String): Boolean
// SignupFormState gains ToReview and Refused
```

- Rules:
  - `check`: `READY` at once when the remembered version equals `NOCTULIST_FIRESTORE_RULES_VERSION`. Otherwise, in this order: a blank organisation, an unavailable gateway, an unreachable server or an engaged lock is `UNKNOWN`; `siteKnowsReview()` null is `UNKNOWN`, false is `SITE_OUTDATED`; then the probe: `setPlainDocument(org, "volunteerSignupForms", "rulesProbe", { probe: true, status: "PROBE" }, merge = false)` under the timeout. Accepted: the probe is deleted and the answer is `RULES_OUTDATED`. Refused with a permission error: `READY` only when `readDocumentFromServerOrThrow` of that same path succeeds (a signed-out account is refused too), and then remembered; any other error or a timeout is `UNKNOWN`. Only `READY` is remembered. Nothing is logged.
  - `toFirestoreMap` writes `reviewRequired` only when true, `onboardingPersonId` only when non-blank, `prefill` only when non-empty; for a `GUEST` form none of the three, whatever the options. Its other keys are unchanged.
  - The listener that feeds `latestSignupDocs` also feeds `signupForms` (`signupFormViewFromMap`, the probe left out) and sets `signupFormsLoaded`; `stop()` resets both.
  - `cancelSignupForm`: `claimDocument` with `claimable = status == OPEN` and the fields `status: CANCELLED`, `prefill: {}`, `lastModified`; then delete, then the local pending list forgets it. A form in any other status is left alone and the answer is false.
  - `signupFormState`: a document in `REVIEW` is `ToReview`, in `REFUSED` is `Refused`, in `CANCELLED` is `Expired` (never `Completed`, whose text says a volunteer was added).

- [ ] **Step 1: Write the failing tests.**
  - `SignupReviewReadinessTest`: `reviewIsAskedOnlyWhenSiteAndRulesAreReady` (marker found and probe refused and path readable: `READY`, and `reviewRequiredFor(true, READY)` is the only true case over the four states and both setting values); `anOldPageIsSiteOutdatedAndNothingIsProbed`; `aSiteThatDoesNotAnswerIsUnknown`; `oldRulesTakeTheProbeAndItIsRemoved`; `aRefusalFromASignedOutAccountProvesNothing` (probe refused, read refused: `UNKNOWN`, nothing remembered); `offlineNothingIsWritten`; `aReadyAnswerIsRememberedPerOrganisationAndVersion` (a second check fetches nothing; another organisation checks again; a stored older version checks again).
  - `VolunteerPortalServiceTest`: `aPlainFormKeepsItsOldShape` (no option: the written keys are exactly today's nine); `aFormFromACardCarriesItsThreeFields`; `aGuestFormNeverCarriesThem`; `theFormsFlowLeavesTheProbeOut`; `cancellingAnOpenFormEmptiesItsPrefillAndDeletesIt`; `anAnsweredFormIsNotCancelled` (status `REVIEW`: false, document untouched); `aFormInReviewIsReportedToReview`; `aRefusedFormIsNeverReportedCompleted`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.portal.*"`; expected: compilation fails.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** the same command; expected: pass. Restore the dylibs.
- [ ] **Step 5: Commit** `Comptes: forms can ask for validation once site and rules allow it`.

---

### Task 5: Validate, refuse and process on a device

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/VolunteerPortalService.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/VolunteerPortalServiceTest.kt`

**Interfaces:**
- Consumes: Tasks 1 and 4; `claimDocument`, `processSignup`, `finishSignup`, `cleanupExpiredForms`, `isFreshForServer`, `DEVICE_GRACE_MS`; `activePatch`, `refusedPatch`; `OnboardingPaths.PEOPLE`.
- Produces:

```kotlin
enum class ReviewOutcome { DONE, ALREADY_HANDLED, FAILED }
/** REVIEW to SUBMITTED (accept) or REFUSED, in one transaction. Never touches a form in another status. */
suspend fun reviewSignupForm(formId: String, accept: Boolean): ReviewOutcome
/** JPEG bytes of the photo a form in REVIEW carries, or null. */
suspend fun signupPhoto(form: SignupFormView): ByteArray?
```

- Rules:
  - `reviewSignupForm`: `claimDocument` with `claimable = status == REVIEW && holderType != GUEST`. Accept writes `status: SUBMITTED`, `reviewedAt: now`, `prefill: {}`, `lastModified: now`; refuse writes `status: REFUSED`, `refusedAt: now`, `prefill: {}`, `lastModified: now`. A null answer is `ALREADY_HANDLED`, an exception is `FAILED`. After a successful accept, when the form has an `onboardingPersonId`, the card gets `uid` (best effort, see below). After a successful refuse, the card gets `refusedPatch` (best effort). Nothing else is written: the processing and the clean-up do the rest, on this device or another, or on the server.
  - Card writes from this service use `claimDocument(orgId, "onboardingPeople", personId, claimable = status is ACTIVE or ARCHIVED, claimFields = patch)`: a missing card, a tombstone or a refused read write nothing and never stop what follows.
  - `processSignups` and `processSignup`: a form in `REVIEW`, `REFUSED` or `CANCELLED` is never retryable and never claimable. The server's grace is counted from `reviewedAt` when present, else `submittedAt`. For a volunteer form with an `onboardingPersonId`, the card gets `activePatch(formId, volunteerId, now)` before `finishSignup`, in the three branches (already linked, linked by e-mail, created).
  - Refused clean-up, on the snapshot and on the 2 minute tick: a `REFUSED` document whose `refusedAt` is older than `DEVICE_GRACE_MS` (or missing): the card gets `refusedPatch` when the form names one, the photo of the form is deleted, then the document. A refusal of the delete (a device of role `door`) is swallowed.
  - `cleanupExpiredForms` additionally deletes, whoever created them, every `CANCELLED` document and every `OPEN` document past its date that carries a non-empty `prefill`.
  - The two `println` that print a name or call a person by name are replaced by lines with the form id only.

- [ ] **Step 1: Write the failing tests** (`VolunteerPortalServiceTest`, on `FakeGateway` and the existing fake host):
  - `aFormInReviewIsNotProcessed`: a `REVIEW` document with a valid answer, older than the grace: after `processSignups` and one retry tick no volunteer exists and the document is unchanged.
  - `validatingMakesItSubmittedWithItsDateAndNoPrefill`; `aValidatedFormBecomesAVolunteerAndTheCardIsActive` (the card document holds `noctulist.state == "ACTIVE"` and the new volunteer's id before the form is deleted: assert on the order of `writes`).
  - `aValidatedFormWaitsTwoMinutesForTheServerFromItsValidation` (`submittedAt` three days old, `reviewedAt` one minute old: not processed yet).
  - `validatingAFormWhoseEmailIsAVolunteerLinksInsteadOfCreating`.
  - `refusingMakesItRefusedAndMarksTheCard`; `aRefusedFormIsNeverProcessed` (a `REFUSED` document, and a `REFUSED` one that also carries an old `processingAt`: no volunteer, ever); `aRefusedFormIsCleanedAfterTwoMinutes` (photo path in the host's deleted list, document deleted, nothing before the grace).
  - `validateAndRefuseAtOnceOneWins`: two services on one `FakeGateway`; one accepts, the other refuses, without a snapshot in between: one answer is `DONE`, the other `ALREADY_HANDLED`, and the document holds the winner's status only.
  - `aGuestFormCannotBeReviewed`; `aFormThatIsNotInReviewCannotBeReviewed` (`OPEN`, `SUBMITTED`, `REFUSED`: `ALREADY_HANDLED`, untouched).
  - `aCardThatIsGoneDoesNotStopTheAccount` (the card path in `deniedPaths`: the volunteer exists and the form is deleted); `aTombstoneGetsNoAccount`.
  - `anExpiredPrefilledFormIsRemovedByAnyDevice`; `anExpiredPlainFormOfAnotherDeviceIsLeft`; `aCancelledFormIsRemoved`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.portal.VolunteerPortalServiceTest"`; expected: fails.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.portal.*"`; expected: pass, guest tests included. Restore the dylibs.
- [ ] **Step 5: Commit** `Comptes: validation and refusal of an account on a device`.

---

### Task 6: The card's account actions

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingAccountActions.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/email/SignupFormMail.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingAccountActionsTest.kt`, `shared/src/commonTest/kotlin/com/eventmanager/app/email/SignupFormMailTest.kt`

**Interfaces:**
- Consumes: Tasks 1 to 5; `OnboardingAdminActions` as the model of a guarded action class; `GmailAuth` and `createGmailAuth`, `SiteMailRelay`, `MimeEmailBuilder`; `addVolunteerWithPortalAccess`, `volunteerPortalHost.createVolunteer`, `volunteers`, `isVolunteerSignupLinkAvailable`, `volunteerSignupUrl`.
- Produces:

```kotlin
// OnboardingAccountActions.kt
/** What the actions need from the portal service; VolunteerPortalService implements it. */
interface SignupFormsPort {
    val signupForms: StateFlow<List<SignupFormView>>; val signupFormsLoaded: StateFlow<Boolean>
    suspend fun createSignupForm(holderType: PortalHolderKind, venueName: String, options: SignupFormOptions): VolunteerSignupForm?
    suspend fun cancelSignupForm(formId: String): Boolean
}
sealed interface SendFormResult { data class Sent(val form: VolunteerSignupForm, val reviewRequired: Boolean) : SendFormResult
    data class Failed(val code: String) : SendFormResult }      // UNAVAILABLE, ANSWERED, NOT_CREATED, CARD_NOT_SAVED
class OnboardingAccountActions(private val service: OnboardingService, private val forms: SignupFormsPort, private val canWrite: () -> Boolean,
    private val readiness: suspend () -> ReviewReadiness, private val reviewSetting: () -> Boolean, private val now: () -> Long = System::currentTimeMillis) {
    suspend fun sendForm(personId: String, prefill: Map<String, String>): SendFormResult
    suspend fun cancelForm(personId: String): Boolean
    suspend fun markCreatedByHand(personId: String, volunteerId: String): Boolean
    suspend fun linkToVolunteer(personId: String, volunteerId: String): Boolean
    /** Sets ACTIVE on cards whose form is gone and whose volunteer exists. How many were repaired. */
    suspend fun reconcile(volunteers: List<Volunteer>): Int
}

// SignupFormMail.kt
data class SignupMailTexts(val subject: String, val greetingNamed: String, val greeting: String, val body: String, val validity: String, val closing: String)
object SignupFormMail { fun plainText(texts: SignupMailTexts, firstName: String, association: String, link: String, validUntil: String): String
    fun subject(texts: SignupMailTexts, association: String): String }
enum class FormMailResult { SENT, FAILED, UNAVAILABLE }

// EventManagerViewModel
val signupForms: StateFlow<List<SignupFormView>>; val signupFormsLoaded: StateFlow<Boolean>
val signupReviewReadiness: StateFlow<ReviewReadiness?>        // null until checked; checked when the admin area opens, when a link window opens, and on demand
fun refreshSignupReviewReadiness()
suspend fun sendOnboardingForm(personId: String, prefill: Map<String, String>): SendFormResult
suspend fun cancelOnboardingForm(personId: String): Boolean
suspend fun createVolunteerFromCard(personId: String, volunteer: Volunteer, photo: ByteArray?, createPortalAccess: Boolean): Pair<Boolean, PortalGrantResult?>   // first: the card was updated
suspend fun linkOnboardingPerson(personId: String, volunteerId: String): Boolean
suspend fun reviewSignupForm(formId: String, accept: Boolean): ReviewOutcome
suspend fun signupPhoto(form: SignupFormView): ByteArray?
fun canSendFormMail(): Boolean
suspend fun sendSignupFormMail(to: String, firstName: String, form: VolunteerSignupForm, texts: SignupMailTexts): FormMailResult
```

- Rules:
  - `sendForm`, in this order: refused with `UNAVAILABLE` unless `canWrite()` and the card is known and not `ACTIVE`; the card's current form, when it exists and is not `OPEN` (it was answered), refuses with `ANSWERED`; the form is created with `reviewRequired = reviewRequiredFor(reviewSetting(), readiness())`, the prefill (empty when the site is outdated or the prefill switch is off: the view model passes an empty map) and the card's id (`NOT_CREATED` on failure); the card gets `FORM_SENT`, the new `formId` and `at = now` (on failure the new form is cancelled and the answer is `CARD_NOT_SAVED`); last, the previous `OPEN` form of the card is cancelled.
  - `cancelForm`: cancels the card's `OPEN` form, then sets the card to `NONE` with empty ids. When the form is no longer `OPEN` nothing is written and the answer is false.
  - `markCreatedByHand` and `linkToVolunteer`: `ACTIVE`, the volunteer's id, `at = now`, then the card's `OPEN` form, if any, is cancelled. Refused for a card whose form is in `REVIEW` or `SUBMITTED` (the request must be validated or refused first).
  - `reconcile`: only when `canWrite()`, the forms are loaded and the server is reachable. For each card with stored `FORM_SENT` or `TO_REVIEW` whose form is absent: the volunteer whose `portalUid` equals the card's non-blank `uid`, else the volunteer of this organisation with a non-blank `portalUid` whose `emailKey` equals the card's; found, the card becomes `ACTIVE` with that id.
  - View model: every function above first checks that the admin area is open and on screen (`_adminPanelActive`, `adminAreaOnScreen`), that the lock is not engaged and that the server is reachable; `reviewSignupForm` needs the portal service and nothing of the board (it also serves the Volunteers screen). `createVolunteerFromCard` uses `addVolunteerWithPortalAccess` when `createPortalAccess`, else the host's `createVolunteer`; the card is marked only after the volunteer is saved. The action object is rebuilt with the service; `reconcile` runs, debounced by 2 seconds, whenever the cards, the forms or the volunteers change while the board service is live. `createVolunteerSignupForm()` (Volunteers screen) now passes `reviewRequired` the same way, after a readiness check.
  - Mail: by `createGmailAuth(platformContext)` when `isSignedIn`, else by `SiteMailRelay` with a MIME message from `MimeEmailBuilder` (no attachment); neither available is `UNAVAILABLE`. The text is plain; the link is on its own line. Nothing of it is logged.

- [ ] **Step 1: Write the failing tests.**
  - `OnboardingAccountActionsTest` (service on `FakeGateway`, a fake `SignupFormsPort` that records its calls): `sendingCreatesTheFormThenMarksTheCard`; `validationIsAskedOnlyWhenReady` (readiness `UNKNOWN`, `SITE_OUTDATED`, `RULES_OUTDATED` and a setting that is off each create a form without it); `aCardThatCannotBeSavedLeavesNoFormBehind`; `sendingAgainCancelsTheOldLink`; `aFormAlreadyAnsweredIsNeverReplaced`; `nothingIsSentWhileWritingIsOff`; `cancellingPutsTheCardBackToNone`; `creatingByHandMarksTheCardAndCancelsTheOpenForm`; `aPendingRequestBlocksLinkingAndCreatingByHand`; `aCardWhoseFormIsGoneFindsItsVolunteerByUid`; `aCardWhoseFormIsGoneFindsItsVolunteerByEmail` (the volunteer has a `portalUid`; one without is not taken); `nothingIsRepairedBeforeTheFormsAreLoaded`; `anActiveCardIsNeverTouchedByTheRepair`.
  - `SignupFormMailTest`: `theMailNamesTheAssociationAndCarriesTheLinkOnItsOwnLine`; `withoutAFirstNameTheGreetingIsPlain`; `aLineBreakInANameCannotAddAHeader`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingAccountActionsTest" --tests "com.eventmanager.app.email.SignupFormMailTest"`; expected: compilation fails.
- [ ] **Step 3: Implement** the two files, make `VolunteerPortalService` implement the port, wire the view model.
- [ ] **Step 4: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*" --tests "com.eventmanager.app.portal.*"`, then `./gradlew :shared:compileDebugKotlinAndroid` and `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: send, cancel, create by hand and link from a card`.

---

### Task 7: The block « Comptes » of the fiche, the card's label, « Déjà bénévole »

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingAccountBlock.kt`
- Modify: `ui/screens/onboarding/OnboardingPersonSheet.kt` (a section between « Suivi » and « Autres réponses »), `OnboardingCard.kt` (the label), `OnboardingScreen.kt` (passing forms and volunteers down)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/VolunteerScreen.kt` (`AddVolunteerDialog` takes initial values)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingAccountLogic.kt`
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingAccountLogicTest.kt`

**Interfaces:**
- Consumes: Tasks 1, 2 and 6; `Section`, `Block`, `RowDivider` of the sheet (make them `internal`); `StatusPill`, `PillTone`; `PortalGrantResultDialog`; `rememberOnboardingReadOnlyReason`.
- Produces:

```kotlin
// OnboardingAccountLogic.kt
enum class AccountAction { SEND_FORM, CREATE_BY_HAND, SHOW_LINK, CANCEL_FORM, REVIEW }
fun accountActions(display: AccountDisplay): List<AccountAction>
// AddVolunteerDialog gains: initial: VolunteerDraft? = null
@Composable internal fun OnboardingAccountBlock(viewModel: EventManagerViewModel, service: OnboardingService, person: OnboardingPerson,
    fields: List<OnboardingField>, compact: Boolean, enabled: Boolean, onSendForm: () -> Unit, onShowLink: () -> Unit, onReview: (SignupFormView) -> Unit)
```

- `accountActions`: `NONE` send and by hand; `FORM_SENT` show link, cancel, by hand; `LINK_EXPIRED` and `REFUSED` send and by hand; `TO_REVIEW` review; `CREATING` and `ACTIVE` none.
- The section « Comptes » (title `onboarding_accounts`), every state:
  - **Banner « Déjà bénévole »**, first, when `onboarding_duplicates_enabled` and the display is not `ACTIVE`, `TO_REVIEW` or `CREATING`: one row per match (three at most), `tertiaryContainer` background: the title `onboarding_duplicate_title` with the volunteer's name, the reason line, the button `onboarding_duplicate_link`. The button asks `onboarding_duplicate_confirm` first.
  - **Row NoctuList** (icon `Badge`, title `onboarding_account_noctulist`), its line by state: `NONE` `onboarding_account_none`; `FORM_SENT` `onboarding_account_sent` (date sent, date of the end of validity); `LINK_EXPIRED` `onboarding_account_expired`; `TO_REVIEW` `onboarding_account_to_review`; `CREATING` `onboarding_account_creating`; `ACTIVE` `onboarding_account_active` with the date, and `onboarding_account_profile` with the volunteer's name when that volunteer is in memory; `REFUSED` `onboarding_account_refused` with the date. Buttons from `accountActions`: the first is tonal with its icon (`Send`, `Link`, `FactCheck`), the others are text buttons; « Annuler le formulaire » asks `onboarding_account_cancel_confirm`.
  - **Unavailable**: when `isVolunteerSignupLinkAvailable()` is false, « Envoyer le formulaire » is disabled and the line `onboarding_account_form_unavailable` is shown under the row; « Créer à la main » stays. With `enabled == false` (lock, offline) every button is disabled; the sheet's existing read-only line gives the reason.
  - **Layout**: wide (the block is at least 420 dp wide): text on the left with weight 1, buttons on the right, wrapped in a `FlowRow` aligned to the end. Compact: buttons under the text, the tonal one first, each at its natural size. No line is cut: the status line wraps.
  - **« Créer à la main »** opens `AddVolunteerDialog` with `initial = volunteerDraft(person, fields)` (the date in the dialog's display format through `ValidationUtils.convertDateToDisplayFormat`, an unrecognised one left blank) and the same portal options as the Volunteers screen; on confirm, `createVolunteerFromCard`; a one-time password is shown with `PortalGrantResultDialog`; when the volunteer was saved but the card was not, the line `onboarding_account_card_not_saved` is shown in the block.
- **The card's label** (board): a `StatusPill` under the name for every display but `NONE`: `FORM_SENT` `onboarding_badge_form_sent` neutral; `LINK_EXPIRED` `onboarding_badge_expired` warning; `TO_REVIEW` `onboarding_badge_to_review` warning; `CREATING` `onboarding_badge_creating` neutral; `ACTIVE` `onboarding_badge_active` ok; `REFUSED` `onboarding_badge_refused` error. One line, never ellipsised (the labels are short in every locale: check the longest in the render).

Strings (French): `onboarding_accounts` « Comptes », `onboarding_account_noctulist` « NoctuList », `onboarding_account_none` « Pas encore de compte », `onboarding_account_send_form` « Envoyer le formulaire », `onboarding_account_by_hand` « Créer à la main », `onboarding_account_show_link` « Voir le lien », `onboarding_account_cancel_form` « Annuler le formulaire », `onboarding_account_cancel_confirm` « Annuler ce formulaire ? Le lien ne marchera plus. », `onboarding_account_review` « Relire », `onboarding_account_sent` « Formulaire envoyé le %1$s. Le lien marche jusqu'au %2$s. », `onboarding_account_expired` « Le lien a expiré sans réponse », `onboarding_account_to_review` « Formulaire rempli le %1$s. Le compte attend ta validation. », `onboarding_account_creating` « Compte validé. Le profil se crée. », `onboarding_account_active` « Compte actif depuis le %1$s », `onboarding_account_profile` « Profil : %1$s », `onboarding_account_refused` « Demande refusée le %1$s », `onboarding_account_form_unavailable` « L'envoi du formulaire demande la plateforme bénévole et le site publié. », `onboarding_account_card_not_saved` « Le bénévole est créé, mais la fiche n'a pas pu être mise à jour. Lie-la à son profil. », `onboarding_duplicate_title` « Déjà bénévole : %1$s », `onboarding_duplicate_email` « Même e-mail », `onboarding_duplicate_phone` « Même téléphone », `onboarding_duplicate_both` « Même e-mail et même téléphone », `onboarding_duplicate_link` « Lier à ce profil », `onboarding_duplicate_confirm` « Lier cette fiche au profil de %1$s ? Aucun compte n'est créé. », `onboarding_duplicate_confirm_button` « Lier », `onboarding_badge_form_sent` « Formulaire envoyé », `onboarding_badge_expired` « Lien expiré », `onboarding_badge_to_review` « À valider », `onboarding_badge_creating` « Compte en création », `onboarding_badge_active` « Compte actif », `onboarding_badge_refused` « Refusé ».

- [ ] **Step 1: Write the failing tests** (`OnboardingAccountLogicTest`): `aCardWithoutAccountOffersTheFormAndTheHand`; `aSentFormOffersItsLinkAndItsCancellation`; `anExpiredOrRefusedCardOffersToSendAgain`; `aPendingRequestOnlyOffersToReview`; `anActiveCardOffersNothing`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingAccountLogicTest"`; fails; implement `accountActions`; pass.
- [ ] **Step 3: Build** the block, the label and the dialog's initial values, next to the mockup's « Fiche » tab.
- [ ] **Step 4: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: accounts block on the fiche, state on the card, already-a-volunteer banner`.

---

### Task 8: The window « Envoyer le formulaire »

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingSendFormDialog.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingPrefill.kt`, `ui/screens/onboarding/OnboardingPersonSheet.kt` (opening it)
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingPrefillTest.kt`

**Interfaces:**
- Consumes: Tasks 2, 4 and 6; `QRCodeUtils.generateQrImageBitmap`, `CopyableUrlBox`; the sheet's `InlineEditor` (make it `internal`).
- Produces:

```kotlin
// OnboardingPrefill.kt
enum class ReviewNotice { WILL_WAIT, OFF, SITE_OUTDATED, RULES_OUTDATED, UNKNOWN }
fun reviewNotice(settingOn: Boolean, readiness: ReviewReadiness?): ReviewNotice     // setting off is OFF; null is UNKNOWN
fun withCorrection(rows: List<PrefillRow>, field: PrefillField, text: String): List<PrefillRow>   // shown = text, value recomputed, checked when usable
@Composable internal fun OnboardingSendFormDialog(viewModel: EventManagerViewModel, person: OnboardingPerson, fields: List<OnboardingField>,
    existing: SignupFormView?, compact: Boolean, onDismiss: () -> Unit)
```

- The window, following the mockup's middle window. Wide: a dialog 520 dp wide; compact: full screen with a top bar and a close button. Label `onboarding_send_label`, title `onboarding_account_send_form`, line `onboarding_send_intro_named` (the first name) or `onboarding_send_intro`.
  - **Step 1, the choice** (no `existing` form that is `OPEN` and in date):
    - Switch row `onboarding_send_prefill`, on when `onboarding_prefill_enabled`. When the site is outdated the switch is off and disabled with the line `onboarding_send_prefill_old_site`.
    - Six rows, shown while the switch is on: a checkbox, the label (`onboarding_prefill_first_name` and so on), the value, an edit icon button. A row without a usable value has its checkbox off and disabled and shows `onboarding_send_no_answer` (nothing on the card) or the card's text followed by the line `onboarding_send_not_usable`. The edit icon opens the inline editor in place; saving applies `withCorrection`. On a phone the value wraps under the label; nothing is ellipsised.
    - The validation line, always visible above the buttons, by `reviewNotice`: `WILL_WAIT` `onboarding_send_review_on`; `OFF` nothing; `SITE_OUTDATED` `onboarding_send_review_old_site`; `RULES_OUTDATED` `onboarding_send_review_old_rules` (with the number 27); `UNKNOWN` `onboarding_send_review_unknown` and a text button `onboarding_send_review_retry` that calls `refreshSignupReviewReadiness()`. While the readiness is being checked the primary button shows progress.
    - Buttons: `cancel`, and the primary `onboarding_send_create` (icon `Link`). It calls `sendOnboardingForm(person.id, prefillMap(rows))` (an empty map when the switch is off). Failures under the buttons, in the `error` colour: `NOT_CREATED` and `CARD_NOT_SAVED` `onboarding_send_failed`; `ANSWERED` `onboarding_send_answered`; `UNAVAILABLE` the read-only reason.
  - **Step 2, the link** (after a creation, or when the window opens on a form in date):
    - The line `onboarding_send_valid_until` with the date, and `onboarding_send_review_on` or `onboarding_send_review_off_short` according to the form's own `reviewRequired`.
    - The link in `CopyableUrlBox`, and a button `onboarding_send_qr` that shows the QR code (200 dp) under it; on a wide window the QR code is shown at once.
    - « Envoyer par e-mail »: a filled button `onboarding_send_mail` with the card's address on the line under it. States: no address on the card (disabled, `onboarding_send_mail_no_address`); no way to send from this device (disabled, `onboarding_send_mail_unavailable`); sending (progress in the button); sent (`onboarding_send_mail_sent` with the address, the button becomes a text button `onboarding_send_mail_again`); failed (`onboarding_send_mail_failed`, the button stays). The mail goes to the card's address, not to a corrected prefill value.
    - Buttons: `close`. Leaving the window never cancels the form.
  - The window keeps working if the fiche behind it changes; if the card disappears (deleted on another device) it closes.

Strings (French): `onboarding_send_label` « Compte NoctuList, par formulaire », `onboarding_send_intro_named` « %1$s complète son profil et choisit son mot de passe. », `onboarding_send_intro` « La personne complète son profil et choisit son mot de passe. », `onboarding_send_prefill` « Préremplir avec ses réponses », `onboarding_send_prefill_old_site` « Le site publié ne sait pas encore préremplir. Republie-le. », `onboarding_prefill_first_name` « Prénom », `onboarding_prefill_last_name` « Nom », `onboarding_prefill_email` « E-mail », `onboarding_prefill_phone` « Téléphone », `onboarding_prefill_birth_date` « Date de naissance », `onboarding_prefill_gender` « Genre », `onboarding_send_no_answer` « Pas de réponse », `onboarding_send_not_usable` « Valeur non reconnue. Corrige-la pour la préremplir. », `onboarding_send_review_on` « Le compte attendra ta validation. », `onboarding_send_review_off_short` « Le compte sera actif sans validation. », `onboarding_send_review_old_site` « Le compte sera actif sans validation : le site publié est trop ancien. », `onboarding_send_review_old_rules` « Le compte sera actif sans validation : les règles Firestore publiées sont trop anciennes (version %1$d attendue). », `onboarding_send_review_unknown` « Le compte sera actif sans validation : le site n'a pas pu être vérifié. », `onboarding_send_review_retry` « Vérifier à nouveau », `onboarding_send_create` « Créer le lien », `onboarding_send_failed` « Le lien n'a pas pu être créé. Vérifie la connexion. », `onboarding_send_answered` « La personne vient de répondre. Ferme cette fenêtre et relis sa demande. », `onboarding_send_valid_until` « Le lien marche jusqu'au %1$s et ne sert qu'une fois. », `onboarding_send_qr` « Code QR », `onboarding_send_mail` « Envoyer par e-mail », `onboarding_send_mail_no_address` « Pas d'adresse e-mail sur la fiche », `onboarding_send_mail_unavailable` « Cet appareil ne peut pas envoyer d'e-mail. Copie le lien. », `onboarding_send_mail_sent` « E-mail envoyé à %1$s », `onboarding_send_mail_again` « Renvoyer », `onboarding_send_mail_failed` « L'e-mail n'est pas parti. Copie le lien ou réessaie. ». The mail: `signup_mail_subject` « %1$s : crée ton compte bénévole », `signup_mail_greeting_named` « Bonjour %1$s, », `signup_mail_greeting` « Bonjour, », `signup_mail_body` « Voici le lien pour créer ton compte bénévole chez %1$s : », `signup_mail_validity` « Il marche jusqu'au %1$s et ne sert qu'une fois. », `signup_mail_closing` « À bientôt, ».

- [ ] **Step 1: Write the failing tests** (`OnboardingPrefillTest`): `theNoticeSaysWhyValidationIsOff` (the five cases); `aCorrectedValueBecomesUsableAndChecked`; `aCorrectionThatIsStillWrongStaysUnchecked`; `correctingOneRowLeavesTheOthers`.
- [ ] **Step 2: Run** the onboarding tests; fails; implement the two functions; pass.
- [ ] **Step 3: Build the window**, next to the mockup. Open it from the block's « Envoyer le formulaire » and « Voir le lien ».
- [ ] **Step 4: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: window to send the account form, with chosen prefill`.

---

### Task 9: The review window and « Comptes à valider »

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/SignupReviewDialog.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/SignupFormView.kt`
- Modify: `ui/screens/VolunteerScreen.kt` (the row), `ui/components/VolunteerPortalUi.kt` (`SignupLinkDialog`), `ui/screens/onboarding/OnboardingPersonSheet.kt` and `OnboardingScreen.kt` (opening the window from the fiche and from the card's label)
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/SignupFormViewTest.kt`

**Interfaces:**
- Consumes: Tasks 1, 5 and 6; `emailKey`; `Volunteer`; `StatusPill`.
- Produces:

```kotlin
// SignupFormView.kt
enum class ReviewField { NAME, EMAIL, PHONE, BIRTH_DATE, GENDER }
data class ReviewRow(val field: ReviewField, val value: String, val changed: Boolean)
fun reviewRows(form: SignupFormView): List<ReviewRow>          // changed: the prefill had that value and the answer differs
sealed interface ExistingProfile { data class WillLink(val name: String) : ExistingProfile; data class WillDuplicate(val name: String) : ExistingProfile }
fun existingProfile(form: SignupFormView, volunteers: List<Volunteer>, orgId: String): ExistingProfile?
// SignupReviewDialog.kt
@Composable fun SignupReviewDialog(viewModel: EventManagerViewModel, form: SignupFormView, compact: Boolean, onDismiss: () -> Unit)
@Composable fun SignupReviewListDialog(viewModel: EventManagerViewModel, compact: Boolean, onDismiss: () -> Unit)
@Composable fun SignupReviewRow(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier)
```

- Rules:
  - `reviewRows`: `NAME` is first and last name joined, changed when either differs from its prefill; a field is `changed` only when the prefill held a value for it; comparison is on the cleaned values (`emailKey` for the e-mail, `phoneKey` for the phone). `BIRTH_DATE` is shown in the app's date format, `GENDER` with the app's gender names.
  - `existingProfile` mirrors the processing: a volunteer of the organisation with the form's e-mail and no `portalUid` is `WillLink`; one with the form's e-mail and another `portalUid` is `WillDuplicate`; the volunteer who already has this `uid` is `WillLink`.
- **The review window**, following the mockup's right window. Label `signup_review_label`, title `signup_review_title` with the first name, line `signup_review_intro`.
  - The rows of `reviewRows`, each with the mark `signup_review_changed` (the first name in it) on the right when changed; on a phone the mark goes under the value.
  - A row `signup_review_photo`: `signup_review_photo_added` with a 56 dp round thumbnail loaded through `signupPhoto` (a spinner while loading, the initials when it cannot be read), or `signup_review_photo_none`. The mockup's « Confirmé » pill is not built (spec).
  - The notice, when `existingProfile` is not null, in a tinted box above the buttons: `WillLink` `signup_review_will_link`, `WillDuplicate` `signup_review_will_duplicate` (warning tone).
  - Buttons: `signup_review_refuse` (text, `error` colour) and `signup_review_validate` (filled, icon `Check`). Compact: stacked, « Valider » first, full width. « Refuser et supprimer » opens a confirmation: title `signup_review_refuse_title`, body `signup_review_refuse_body`, buttons `signup_review_refuse` and `cancel`.
  - While an action runs both buttons are disabled and the pressed one shows progress. Outcomes: `DONE` after a validation shows `signup_review_validated` and a `close` button; after a refusal `signup_review_refused`; `ALREADY_HANDLED` `signup_review_already`; `FAILED` `signup_review_failed`, the buttons come back.
  - The window follows the form: when it leaves `REVIEW` on another device while the window is open, the buttons go and `signup_review_already` is shown.
  - Read-only: with the lock engaged or the server unreachable both buttons are disabled and the app's usual reason line is shown above them (the strings `OnboardingScreen` already uses for `OFFLINE` and `UPDATE`).
- **« Comptes à valider »**: `SignupReviewRow` at the top of the Volunteers screen, above the search field, only when `reviewQueue(forms)` is not empty: a full-width tonal row with the icon `FactCheck`, the title `signup_review_row`, a count pill and a chevron. It opens `SignupReviewListDialog`: title `signup_review_row`, one row per form (name, e-mail on a second line, « remplie le … », and a small pill `signup_review_from_onboarding` when the form names a card); a row opens the review window. An empty list (the last one was just handled) shows `signup_review_list_empty`. The fiche's « Relire » and a tap on the card's « À valider » label open the review window of that card's form directly.
- **`SignupLinkDialog`** (Volunteers screen): under the title, the line `signup_link_review_on` or the reason line of Task 8 when validation is not asked; the state `ToReview` shows `signup_link_to_review` with a check icon instead of the spinner and stops polling; the state `Refused` shows `signup_review_refused`.

Strings (French): `signup_review_label` « Validation », `signup_review_title` « %1$s a rempli le formulaire », `signup_review_intro` « Son compte est provisoire jusqu'à ta validation. », `signup_review_name` « Nom », `signup_review_changed` « Modifié par %1$s », `signup_review_photo` « Photo », `signup_review_photo_added` « Ajoutée », `signup_review_photo_none` « Aucune », `signup_review_will_link` « Un bénévole existe déjà avec cet e-mail : %1$s. Valider reliera le compte à ce profil. », `signup_review_will_duplicate` « %1$s a déjà un compte avec cet e-mail. Valider créera un second profil. », `signup_review_validate` « Valider », `signup_review_refuse` « Refuser et supprimer », `signup_review_refuse_title` « Refuser cette demande ? », `signup_review_refuse_body` « Le formulaire et la photo sont supprimés. Le compte de connexion créé par ce formulaire aussi, quand le site a son serveur. C'est définitif. », `signup_review_validated` « Compte validé. Le profil arrive dans les bénévoles. », `signup_review_refused` « Demande refusée », `signup_review_already` « Déjà traitée sur un autre appareil », `signup_review_failed` « L'action n'a pas abouti. Vérifie la connexion. », `signup_review_row` « Comptes à valider », `signup_review_filled_on` « Remplie le %1$s », `signup_review_from_onboarding` « Intégration », `signup_review_list_empty` « Plus aucun compte à valider », `signup_link_review_on` « Le compte attendra ta validation. », `signup_link_to_review` « Inscription reçue. Elle attend ta validation. ».

- [ ] **Step 1: Write the failing tests** (`SignupFormViewTest`): `aValueTheSameAsItsPrefillIsNotMarked`; `aPhoneTypedDifferentlyButEqualIsNotMarked`; `aChangedPhoneIsMarked`; `aFormWithoutPrefillMarksNothing`; `aVolunteerWithThisEmailAndNoAccountWillBeLinked`; `aVolunteerWithThisEmailAndAnotherAccountWillBeDuplicated`; `nobodyWithThisEmailGivesNoNotice`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.portal.SignupFormViewTest"`; fails; implement; pass.
- [ ] **Step 3: Build** the two windows, the row and the link dialog's new state, next to the mockup.
- [ ] **Step 4: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.portal.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Commit** `Comptes: review window and the list of accounts to validate`.

---

### Task 10: The settings

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/OnboardingAccountsBlock.kt`
- Modify: `ui/components/settings/OnboardingSettingsContent.kt` (the block between « Cases de suivi » and « Données »; one row in `DataBlock`), `SyncOnlinePage.kt` (`PortalOptions`, after `portal_auto_access_title`), `SyncSettingsBindings.kt`
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingPrefillTest.kt`

**Interfaces:**
- Consumes: Task 3's flows and setters; `reviewNotice`; `requestSettingsPage(SettingsPageId.Online)`; `SettingsBlock`, `SettingsRow`, `SettingsSwitchRow`, `SettingsDivider`, `HelpContent`.
- Produces:

```kotlin
// OnboardingPrefill.kt
fun prefillSummary(fields: Set<PrefillField>, names: (PrefillField) -> String, none: String): String   // names joined by ", ", the first capitalised, the others lower-cased
// SyncSettingsBindings gains
val signupReviewEnabled: Boolean; val onSignupReviewEnabledChange: (Boolean) -> Unit; val signupReviewNotice: ReviewNotice
// OnboardingAccountsBlock.kt
@Composable internal fun OnboardingAccountsBlock(viewModel: EventManagerViewModel, canEdit: Boolean, enabled: Boolean, compact: Boolean)
```

- **« Fonctions en ligne », under « Plateforme bénévole »**: a `SettingsSwitchRow` titled `signup_review_setting` with the subtitle `signup_review_setting_hint`, enabled like its neighbours. When the switch is on and the notice is not `WILL_WAIT`, a line under the row in `onSurfaceVariant` (`error` for the two outdated cases): `signup_review_setting_old_site`, `signup_review_setting_old_rules` (with 27), `signup_review_setting_unknown`. The readiness is asked when the page opens.
- **Intégration, block « Comptes »** (title `onboarding_accounts`, a help icon whose text is `onboarding_accounts_help`):
  - Row `onboarding_accounts_prefill`, subtitle `prefillSummary(...)` (`onboarding_accounts_prefill_none` for an empty choice), a text button `onboarding_accounts_choose` and the switch. « Choisir » opens a small dialog with six checkboxes (the names of Task 8) and `save` and `cancel`. Compact: the button goes under the text, the switch stays on the title's line.
  - Row `signup_review_setting`, read only here: its value is `onboarding_accounts_review_on`, `onboarding_accounts_review_off` or `onboarding_accounts_review_waiting` (on, but not ready), and a text button `onboarding_accounts_open_online` that calls `requestSettingsPage(SettingsPageId.Online)`.
  - Without `canEdit` the block is disabled and ends with the existing line `onboarding_settings_admin_only`; the shortcut stays usable.
- **Block « Données »**: first row, a switch `onboarding_duplicates_setting` with the subtitle `onboarding_duplicates_setting_hint`, above « Supprimer les archives ».
- Android and desktop both show these through the shared composables; check both settings screens.

Strings (French): `signup_review_setting` « Valider les comptes avant de les activer », `signup_review_setting_hint` « Un compte refusé est supprimé », `signup_review_setting_old_site` « Pas encore actif : le site publié est trop ancien. Republie-le. », `signup_review_setting_old_rules` « Pas encore actif : les règles Firestore publiées sont trop anciennes (version %1$d attendue). », `signup_review_setting_unknown` « Le site n'a pas pu être vérifié. En attendant, les comptes sont actifs sans validation. », `onboarding_accounts_help` « Le formulaire de création de compte s'envoie depuis une fiche. Tu choisis ici ce qui est prérempli par défaut. La validation des comptes se règle dans les fonctions en ligne, parce qu'elle vaut aussi pour les formulaires créés depuis l'écran Bénévoles. », `onboarding_accounts_prefill` « Préremplir le formulaire NoctuList », `onboarding_accounts_prefill_none` « Aucun champ choisi », `onboarding_accounts_choose` « Choisir », `onboarding_accounts_review_on` « Activé », `onboarding_accounts_review_off` « Désactivé », `onboarding_accounts_review_waiting` « Activé, en attente du site ou des règles », `onboarding_accounts_open_online` « Ouvrir les fonctions en ligne », `onboarding_duplicates_setting` « Signaler les personnes déjà bénévoles », `onboarding_duplicates_setting_hint` « Par e-mail ou téléphone identique ».

- [ ] **Step 1: Write the failing tests** (`OnboardingPrefillTest`): `theSummaryNamesTheChosenFieldsInOrder` (« Prénom, nom, e-mail, téléphone »); `anEmptyChoiceHasItsOwnLine`.
- [ ] **Step 2: Run**; fails; implement `prefillSummary`; pass.
- [ ] **Step 3: Build** the three places, next to the mockup's « Réglages » tab.
- [ ] **Step 4: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: account settings, and the validation switch in the online functions`.

---

### Task 11: Rules 27

**Files:**
- Modify: `firebase/firestore.rules`, `shared/src/commonMain/composeResources/files/firestore.rules` (identical copy)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/FirestorePermissionErrors.kt` (`NOCTULIST_FIRESTORE_RULES_VERSION = 27`)
- Test: `firebase/tests/rules/signup-review.test.mjs` (new, modelled on `portal.test.mjs` and `onboarding.test.mjs`: accounts `adm`, `mem`, `door1`, a portal account, an anonymous visitor)

**Rules, exactly:**
- Header: `NOCTULIST_RULES_VERSION = 27`.
- `validSignupSubmission`: `d.status == 'SUBMITTED'` becomes `d.status == (signupWantsReview() ? 'REVIEW' : 'SUBMITTED')`, with `signupWantsReview()` = not a guest form and `resource.data.get('reviewRequired', false) == true`. The lists of keys the page may change are untouched: they contain none of `prefill`, `reviewRequired`, `onboardingPersonId`, `reviewedAt`, `refusedAt`.
- The `get` and `update` of the form's own match are otherwise unchanged: a visitor reads one form by its id while it is `OPEN` and in date, and nothing else.
- General rule `orgs/{orgId}/{document=**}`, write: one more condition, `document[0] != 'volunteerSignupForms' || signupMemberWrite(orgId, document[1])`, where, with `guarded = ['REVIEW', 'REFUSED']`:
  - the id `rulesProbe` is refused to everyone, for every write;
  - create: the new status is not in `guarded`;
  - delete: the existing status is not in `guarded`, or the account is `admin` or `member`;
  - update of a form in `REVIEW`: `admin` or `member`, the new status is `SUBMITTED` or `REFUSED`, and the changed keys are within `status`, `reviewedAt`, `refusedAt`, `prefill`, `lastModified`;
  - update of a form in `REFUSED`: refused;
  - any other update: the new status is not in `guarded`.
- The general read rule is unchanged (members read the forms, old devices need it).

- [ ] **Step 1: Write the failing tests** (`signup-review.test.mjs`):
  - `thePageMustAnswerReviewExactlyWhenAsked`: on a form with `reviewRequired: true` the portal account's answer with `REVIEW` succeeds and with `SUBMITTED` fails; on a form without it `SUBMITTED` succeeds and `REVIEW` fails; on a guest form carrying `reviewRequired: true` only `SUBMITTED` succeeds.
  - `thePageCannotTouchWhatTheAppWrote`: an otherwise valid answer that also changes `prefill`, or `reviewRequired`, or `onboardingPersonId`, or adds `reviewedAt`, fails (four assertions).
  - `aVisitorReadsOneOpenFormAndNoOther`: `get` of the open form succeeds (its `prefill` included), `get` of a form in `REVIEW` fails, a list fails.
  - `anAdminAndAMemberValidateAndRefuse`: `REVIEW` to `SUBMITTED` with `reviewedAt` and an empty `prefill`, and `REVIEW` to `REFUSED` with `refusedAt`, each for `adm` and `mem`.
  - `aDoorDeviceCannotValidateRefuseOrDeleteAPendingForm`: `door1` fails the two updates and the delete of a form in `REVIEW`, and the delete of a form in `REFUSED`.
  - `aReviewCannotRewriteTheAnswer`: `mem` moving `REVIEW` to `REFUSED` while also changing `submittedUid`, or `email`, or `createdAt`, fails.
  - `nobodyMarksAnOpenFormRefusedOrInReview`: `mem` and `door1` updating an `OPEN` form to `REFUSED` or to `REVIEW` fail; creating a form directly in `REVIEW` or `REFUSED` fails.
  - `aRefusedFormCanOnlyBeDeletedByAnAdminOrAMember`: an update of it by `adm` fails, the delete by `mem` succeeds.
  - `theOldFlowsStillWork`: `door1` creates an `OPEN` form, claims a `SUBMITTED` one (`PROCESSING`), deletes it, deletes an expired `OPEN` one; `mem` cancels an `OPEN` form (`CANCELLED`) and deletes it.
  - `theProbeIsRefusedToEveryoneAndReadable`: `adm`, `mem` and `door1` fail to set `volunteerSignupForms/rulesProbe`; `mem` gets it (missing) without error.
- [ ] **Step 2: Run** `npm run test:rules` in `firebase/tests` (`npm ci` first if `node_modules` is missing); expected: the new tests fail.
- [ ] **Step 3: Change the rules**, copy the file over its twin, check with `cmp`, bump the constant.
- [ ] **Step 4: Run** `npm run test:rules` (all rule suites pass), then `./gradlew :shared:desktopTest --tests "com.eventmanager.app.data.remote.FirestoreCodecAndRulesShapeTest" --tests "com.eventmanager.app.onboarding.*" --tests "com.eventmanager.app.photobooth.*"`. Restore the dylibs.
- [ ] **Step 5: Commit** `Rules 27: a form waiting for validation, validated and refused by admins only`.

---

### Task 12: The public page

**Files:**
- Modify: `webform/signup.html` (the marker, the end screen's title id, `?v=` tags), `webform/signup.js`, `webform/portal-common.js`, `webform/portal-i18n.js`, `webform/portal.js` and `portal.html` only for their `?v=` tags; the bundled copies (by Gradle)
- Test: `firebase/tests/site-unit/signup.test.mjs` (new)

**Interfaces:**
- Produces, in `portal-common.js`:

```js
export function signupPrefill(formData)    // { email, firstName, lastName, phone, dateOfBirth, gender }, each "" unless prefill holds a valid value; {} for a guest form
export function signupStatus(formData)     // "REVIEW" when reviewRequired === true and the form is not a guest form, else "SUBMITTED"
export function signupDoneKeys(formData)   // { title, body, button } i18n keys of the end screen
```

- Rules:
  - `signup.html`: line 2 is `<!-- noctulist-signup-page 2 -->`, as `photobooth.html` carries its own marker.
  - `signupPrefill` validates with the page's own `EMAIL_RE`, `cleanName`, `cleanPhone`, `DATE_RE` and `GENDERS`; an invalid or non-string value is dropped; the e-mail is lower-cased.
  - `signup.js`: after the form is loaded and found open, each field that is still empty gets its prefilled value (the e-mail at step 1, the others at step 2). Everything stays editable. The answer is written with `status: signupStatus(formData)`. Nothing of `prefill` is written back, logged or put in the address.
  - End screen, `signupDoneKeys`: a volunteer form without validation `doneTitle`, `doneBody`, `openPortal`; with validation `doneTitleReview`, `doneBodyReview`, `openPortal`; a guest form `doneTitle`, `doneBodyGuest`, `openPortalGuest`. The verification e-mail is sent as today in the three cases.
  - Texts, French (the other four languages in the same register, « Noctuspace » untranslated):
    - `doneBody` « Ton compte est prêt. Nous avons envoyé un e-mail de confirmation à {email} : ouvre-le, puis retrouve ton profil sur Noctuspace. »
    - `openPortal` « Ouvrir Noctuspace »
    - `doneTitleReview` « Demande envoyée »
    - `doneBodyReview` « Nous avons envoyé un e-mail de confirmation à {email} : ouvre-le pour confirmer ton adresse. L'équipe valide ensuite ton compte, puis ton profil t'attend sur Noctuspace. »
    - `doneBodyGuest` « Ton compte est prêt. Nous avons envoyé un e-mail de confirmation à {email} : ouvre-le, puis connecte-toi à Noctuspace. »
    - `openPortalGuest` « Ouvrir Noctuspace »
    - `pendingBody` (NoctuSpace, signed in without a profile) « Ton compte fonctionne. Il est en train d'être relié à ta fiche, souvent en quelques secondes. Si ton inscription attend la validation de l'équipe, ton espace s'ouvrira dès qu'elle sera faite. »
  - `?v=` tags of `signup.js`, `portal-i18n.js` and `portal-common.js` become `review-1` wherever they are imported; `portal-sw.js` is kept in step if it lists one of them (`portal-sw.test.mjs` says).

- [ ] **Step 1: Write the failing tests** (`signup.test.mjs`, importing `../site/portal-common.js` and `../site/portal-i18n.js`): `aFormWithoutPrefillFillsNothing`; `validValuesAreFilled`; `anInvalidDateOrGenderIsDropped`; `aPrefillThatIsNotAMapIsIgnored`; `aGuestFormIsNeverPrefilled`; `theAnswerIsReviewOnlyWhenAsked`; `aGuestFormIsAlwaysSubmitted`; `theEndScreenHasItsThreeVariants`; `everyNewTextExistsInTheFiveLanguages` (the keys above are non-empty in `en`, `fr`, `es`, `de`, `it`, and both `doneBody` and `doneBodyReview` contain `Noctuspace` and `{email}`).
- [ ] **Step 2: Run** `npm run test:site` in `firebase/tests`; expected: fails.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `npm run test:site` and `npm run test:rules` in `firebase/tests`; then `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.*"` so the bundled copy is refreshed and its tests pass; `/usr/bin/git status` shows the same files changed under `webform/` and under the bundled copy. Restore the dylibs.
- [ ] **Step 5: Check by hand** with `npm run preview` in `firebase/tests` (emulators only): a seeded form with `prefill` and `reviewRequired` opens filled in, is answered, ends on « Demande envoyée », and its document is in `REVIEW`.
- [ ] **Step 6: Commit** `Formulaire de compte: prefilled fields, waiting for validation, Noctuspace named at the end`.

---

### Task 13: The server

**Files:**
- Create: `webform/functions/src/signupReview.ts`
- Modify: `webform/functions/src/signup.ts`, `index.ts` (the trigger passes the accounts seam; re-exports), `common.ts` (`SERVER_VERSION = "1.1.0"`)
- Modify: both copies of `lib/index.js` (built)
- Test: `webform/functions/test/signup-review.test.mjs` (pure, reads `onboarding-cases.json`), `firebase/tests/functions/signup-review.test.mjs` (emulators, auth included)

**Interfaces:**
- Consumes: `claim`, `millisOf`, `stringOf` of `common.ts`; `parseSignup`; `signupPhotoPath`; the vectors of Task 1.
- Produces:

```ts
// signupReview.ts
export interface AccountInfo { email: string; createdAt: number; providers: string[] }
export interface AccountAdmin { get(uid: string): Promise<AccountInfo | null>; remove(uid: string): Promise<void> }
export function adminAccounts(): AccountAdmin;                       // firebase-admin/auth; a missing user is null, removing a missing user succeeds
export function activePatch(formId: string, volunteerId: string, now: number): Record<string, unknown>;
export function refusedPatch(formId: string, now: number): Record<string, unknown>;
/** Merges [patch] into the card when it exists with status ACTIVE or ARCHIVED. Never creates, never throws. */
export async function noteCard(db: Firestore, orgId: string, personId: unknown, patch: Record<string, unknown>): Promise<boolean>;
export interface RefusedFacts { status: string; guest: boolean; reviewRequired: boolean; formCreatedAt: number; formEmail: string; uid: string;
  account: AccountInfo | null; linked: boolean; otherForm: boolean; unsure: boolean }
export type AccountVerdict = "DELETE" | "KEEP_NOT_REFUSED" | "KEEP_NO_ACCOUNT" | "KEEP_PROVIDER" | "KEEP_EMAIL" | "KEEP_OLDER" | "KEEP_LINKED" | "KEEP_OTHER_FORM" | "KEEP_UNSURE";
export function refusedAccountVerdict(f: RefusedFacts): AccountVerdict;
export async function refusedFacts(db: Firestore, accounts: AccountAdmin, orgId: string, formId: string): Promise<RefusedFacts>;
export async function onRefusedForm(db: Firestore, bucket: PhotoBucket, accounts: AccountAdmin, orgId: string, formId: string): Promise<AccountVerdict>;
// signup.ts
export async function onSignupDocument(db: Firestore, bucket: PhotoBucket, orgId: string, formId: string, current: Data | undefined, accounts?: AccountAdmin): Promise<void>;
```

- Rules:
  - `onSignupDocument`: a document in `REFUSED` goes to `onRefusedForm`, before the portal switch is read (a refusal is cleaned even when the portal was turned off since). `REVIEW` and `CANCELLED` are ignored like every status that is not `SUBMITTED`. For a volunteer form, after the volunteer is created or linked (and in the already-linked case), `noteCard(…, claimed.onboardingPersonId, activePatch(formId, volunteerId, now))` runs before `finish`; `create` and `link` return the volunteer's id for that.
  - `noteCard`: an id that is not a string of 1 to 64 characters of `A-Za-z0-9_-` is ignored; a transaction reads the card and updates it only when its `status` is `ACTIVE` or `ARCHIVED`.
  - `refusedFacts` re-reads the form. `formCreatedAt` is the snapshot's `createTime` in milliseconds (0 when the document is gone). `account` comes from `accounts.get(submittedUid)`. Across `db.collection("orgs").listDocuments()` (more than 200: `unsure`), for each organisation: `linked` when a volunteer or a guest has `portalUid == uid` (queries with `limit(1)`) or when one of `volunteerPortal/{uid}`, `guestPortal/{uid}`, `temporaryGuestPortal/{uid}`, `guestListPortal/{uid}` exists; `otherForm` when a document of `volunteerSignupForms` other than this one has `submittedUid == uid`. Any failed read sets `unsure`.
  - `refusedAccountVerdict`, first match: status not `REFUSED`, or a guest form, or no `reviewRequired`: `KEEP_NOT_REFUSED`; `unsure`: `KEEP_UNSURE`; no account: `KEEP_NO_ACCOUNT`; providers other than exactly `["password"]`: `KEEP_PROVIDER`; e-mails differ (trimmed, lower-cased) or are blank: `KEEP_EMAIL`; `formCreatedAt <= 0` or `account.createdAt < formCreatedAt`: `KEEP_OLDER`; `linked`: `KEEP_LINKED`; `otherForm`: `KEEP_OTHER_FORM`; else `DELETE`.
  - `onRefusedForm`, never claiming and safe to run twice: the facts and the verdict; a verdict of `KEEP_NOT_REFUSED` stops there and touches nothing; `DELETE` removes the account; then the card gets `refusedPatch` when the form names one; then the photo, then the document. An error leaves the document for a device to clean. One log line: `{ orgId, formId, reason: verdict }`, and on error the code only.

- [ ] **Step 1: Write the failing tests.**
  - `signup-review.test.mjs` (pure): `the card patches match the shared cases` (both entries of `accountPatches`); one test per verdict, named after it (`an account older than the form is kept`, `an account with a google provider is kept`, `another e-mail is kept`, `a linked account is kept`, `an account named by another form is kept`, `an unsure read keeps the account`, `a form that is not refused deletes nothing`, `a guest form deletes nothing`, `a missing account is nothing to delete`, `a new unlinked password account of this form is deleted`); `a form without a creation time keeps the account`.
  - `signup-review.test.mjs` in `firebase/tests/functions` (emulators; accounts made with the Admin SDK's auth): 
    - `aFormInReviewIsLeftAlone` (after 3 seconds: no volunteer, the document unchanged).
    - `aValidatedFormCreatesTheVolunteerAndMarksTheCard`; `aValidatedFormLinksAnExistingVolunteerAndMarksTheCard`; `aCardThatIsGoneDoesNotBlockTheAccount`; `aTombstoneIsNotBroughtBack`.
    - `aRefusedFormLosesItsPhotoItsDocumentAndItsNewAccount` (the form document is written first, the account created after it: the account is gone, the photo is gone, the document is gone).
    - `anAccountThatExistedBeforeTheFormIsKept` (the account is created first, then the form: after the refusal the account still exists, the document is gone).
    - `anAccountLinkedToAGuestIsKept`; `anAccountLinkedInAnotherOrganisationIsKept`; `anAccountWithAnotherPendingFormIsKept`.
    - `aRefusedFormNeverBecomesAVolunteer` (no volunteer and no portal page for that uid, 3 seconds after the document is gone).
    - `aRefusedFormMarksItsCard`.
    - `aRefusalIsCleanedEvenWithThePortalOff`.
- [ ] **Step 2: Run** `npm run build` then `npm test` in `webform/functions`; expected: the new tests fail on missing exports.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `npm run typecheck`, `npm run build`, `npm test` in `webform/functions`; then `npm run test:functions` in `firebase/tests`; expected: pass, the existing signup and guest tests included.
- [ ] **Step 5: Refresh the copy** with `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.*"`; restore the dylibs.
- [ ] **Step 6: Commit** `Comptes: the server marks the card and cleans a refused request`, with both copies of `lib/index.js`.

---

### Task 14: Whole-feature verification

**Files:** none, unless a check fails. A temporary render harness is written, used and deleted, never committed (method and a working example: `.superpowers/sdd/2026-12-19-integration-2-forms/task-13-render-harness.kt.txt` and `task-13-report.md`).

- [ ] **Step 1:** `./gradlew :shared:desktopTest` (whole suite): all pass except the test already failing on `main`. Restore the dylibs.
- [ ] **Step 2:** in `webform/functions`: `npm run typecheck`, `npm run build`, `npm test`. In `firebase/tests`: `npm test` (rules, functions, site). After one Gradle compile, `/usr/bin/git status` is empty: both copies of the site, of `lib/index.js` and of the rules are identical (`cmp` on the rules).
- [ ] **Step 3:** `python3 scripts/check-i18n.py`: pass. Search the new strings of the 7 locales and of the 5 web languages for an em dash, for "vous" in French, and for a one-line status that ends with a period: none.
- [ ] **Step 4:** search the Kotlin and TypeScript changed by this plan for log calls (`println`, `AppLogger`, `logger.`, `console.`): none prints a name, an e-mail, a phone, a prefilled value, a link or a token. Search for `password`: this plan added no line that reads or stores one.
- [ ] **Step 5: Off-screen renders**, light and dark, at 1280 dp and at 380 dp wide, saved under `.superpowers/screenshots/`, each compared with the mockup and with the layout rules of the Global Constraints:
  - the card's label in its six states, with the longest translation of each;
  - the block « Comptes » of the fiche in the seven states, plus: form sending unavailable, read-only, the banner « Déjà bénévole » with one and with three matches, the line « Le bénévole est créé, mais… »;
  - the send window: step 1 with the switch on (all rows usable; one row not usable; one row being corrected), with the switch off, with an old site, with each validation line; step 2 with the mail idle, without address, unavailable, sending, sent, failed; a creation failure;
  - the review window: with and without prefill marks, with and without photo, both notices, the refusal confirmation, busy, each outcome, read-only;
  - « Comptes à valider »: the row with 1 and with 12, the list with one and several requests, the empty list;
  - the Volunteers screen's link dialog in its new state;
  - the settings: the switch in « Fonctions en ligne » with each line, the block « Comptes » for an organisation admin and for another admin, the choice dialog, the block « Données ».
- [ ] **Step 6: Desktop, isolated test session** (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`, test Firebase project, emulated site when one is at hand): « Créer à la main » from a card fills the window and marks the card; « Lier à ce profil »; with the network cut every action is disabled with its reason; with a non-admin organisation account the settings block is disabled with its line.
- [ ] **Step 7:** Report what was checked and what could not be (everything that needs the published site, rules 27 or a real mailbox is the owner's, below), with the renders.

---

## Putting Part 3 online (for the owner, nothing here is done by an implementer)

1. **Publish the rules (version 27) and the site together**, in one sitting (rules 27 contain everything of 26, so an association that never published 26 publishes 27 directly): the rules from the app's assistant or the console, then the site with its server (`hosting` and `functions`). Until both are out, the app creates forms as before and says so in the link windows and under the switch in « Fonctions en ligne ». Do not publish an older site over a newer one afterwards: a form that asks for validation cannot be sent from an old page.
2. **Server:** one function changes (`onSignupWritten`), none is added. Without the server everything works, except that a refused request leaves its login behind, without any access.
3. **App:** an optional update. A device that is not updated keeps creating forms without validation, ignores requests that wait, and never activates one.
4. **Behaviour change to announce to the teams:** once the site and the rules are published, an account created by a form waits for an admin to validate it, on the card or under « Comptes à valider » on the Volunteers screen. This is on by default, for associations already in service too. It is turned off in Paramètres, « Fonctions en ligne », « Plateforme bénévole », « Valider les comptes avant de les activer ». Guest forms do not change. Nobody receives an e-mail at validation or refusal: the person opens Noctuspace with the link shown at the end of the form.
5. **First real trial:** from a card, send the form to yourself with prefill; check the page is filled in and ends on « Demande envoyée »; validate on another device and see the volunteer, the card « Compte actif » and Noctuspace open. Then a second form: refuse it and check in the Firebase console that the login is gone. Then refuse a request made with a login that already belongs to a permanent guest: the login must still be there.
6. **To decide after reading the plan decisions:** 4 (unknown site means no validation), 7 (when a login is deleted), 15 (the Volunteers screen lists every request), 16 (a request waits without limit), 20 (names: « Noctuspace » on the page, « Plateforme bénévole » and « Fonctions en ligne » in the app).
