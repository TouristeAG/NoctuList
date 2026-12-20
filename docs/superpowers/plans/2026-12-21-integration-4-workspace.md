# Intégration, Part 4: the Google Workspace account. Implementation Plan

**Goal:** from an onboarding card, an admin on a computer creates the person's Google Workspace account, the person gets a welcome mail with a temporary password, and the card shows the three steps (created, mail sent, first sign-in done).

**Architecture:** the device does everything with the signed-in admin's Google token and one more consent (`admin.directory.user`); the server gets no new power and no code. Pure logic in `onboarding/workspace/` behind a small HTTP port that tests fake; the view model wires it; the UI adds a row to the fiche's « Comptes » block, one window, and three settings.

**Tech stack:** Kotlin Multiplatform, Compose, the existing `GoogleUserApiAuth`, `PortalGoogleAddressTemplate`, `PortalPasswordGenerator`, `SiteMailRelay` / device Gmail. No new library. No Firestore rules change (`onboardingPeople` has no key whitelist; rules stay 27). No functions or site change.

**Spec:** `docs/superpowers/specs/2026-12-18-integration-design.md`, section « Partie 4 : le compte Google Workspace ».

## Global Constraints

- `/usr/bin/git`; Gradle with `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, one task per command, never `./gradlew --stop`, an "IR lowering" error means rerun; after any Gradle run `/usr/bin/git checkout -- shared/src/desktopMain/resources/*.dylib`.
- No attribution line in commits. Never commit `.DS_Store`, `.claude/`, `guides/`, `.superpowers/`. No deploy, no push.
- No test calls a real Google API. The temporary password is never written to the card, a setting, a log or a state that outlives its window; logs carry ids, counts and codes only (never an address, a name, a password).
- Intégration is admin only; every write goes through the existing guards (organisation admin, update lock, server reachable).
- Desktop only for creating; Android shows the state and says creation is done from a computer.
- Archiving or deleting a card never touches the Workspace account. Nothing in this part deletes or suspends a Workspace account.
- Copy: French "tu", no em dash, no AI-sounding phrasing, no redundant subtitle; strings in the 7 locales (`values`, `-fr`, `-es`, `-zh-rTW`, `-zh-rCN`, `-la`, `-hi`), `python3 scripts/check-i18n.py` passes.
- UI in the style of the neighbouring blocks (owner: « vraiment beau », settings « bien rangés et compréhensibles »).

## Decisions (mine, for the owner to check)

1. Card key `workspace { state, email, at, mailAt }`, states `NONE`, `CREATED`, `MAIL_SENT`, `DONE`; written only when not default.
2. Settings (institution, synced): `onboarding_workspace_enabled` (default false), `onboarding_workspace_template` (default "", meaning the NoctuSpace template `volunteer_portal_google_template`), `onboarding_workspace_mail` (default "", meaning the built-in text).
3. With no template at all, the window proposes nothing and the admin types the address.
4. `DONE` = `lastLoginTime` set and `changePasswordAtNextLogin` false, read with `users.get` when the fiche opens (at most once a minute per card) on a device that has the consent.
5. A taken address: the window proposes the next free one, trying suffixes 2 to 9 with `users.get` (404 = free).
6. If the card write fails after Google created the account, the window says the account exists and shows the password once; reopening « Créer le compte » with the same address then reports "déjà prise", and « J'ai déjà créé ce compte » is not built (the admin uses « Renvoyer le mail » after marking is retried by pressing « Réessayer »).
7. « Renvoyer le mail » sets a new temporary password (`users.update`, `changePasswordAtNextLogin` true) and is offered in `CREATED` and `MAIL_SENT`, not in `DONE`.
8. Google's exact error texts for "licences" and "domain" are matched loosely; anything unrecognised shows a generic failure with the HTTP code. To confirm on a real Workspace.

## Review Focus

- The password never reaches a log, the card, a setting, or a `toString()` that is printed.
- A second press of « Créer » while the first runs creates one account, not two.
- A non-admin Google account gets a clear message and nothing is written to the card.
- The row and the settings do not appear when the switch is off; nothing on Android can start a creation.
- An address typed by the admin outside the Workspace domains is refused before any call when domains are known.

---

### Task 1: Directory client and pure logic

**Files (create):** `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/workspace/WorkspaceDirectory.kt`, `WorkspaceAccountLogic.kt`, `GoogleDirectoryHttp.kt`; tests `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/WorkspaceDirectoryTest.kt`, `WorkspaceAccountLogicTest.kt`. **Modify:** `onboarding/OnboardingModels.kt`, `OnboardingCodec.kt` (+ `OnboardingCodecTest.kt`), `data/remote/InstitutionGoogleWebOAuth.kt` (`SCOPE_ADMIN_DIRECTORY_USER = "https://www.googleapis.com/auth/admin.directory.user"`).

**Produces:**
```kotlin
enum class WorkspaceState { NONE, CREATED, MAIL_SENT, DONE }
data class WorkspaceAccount(val state: WorkspaceState = WorkspaceState.NONE, val email: String = "", val at: Long = 0L, val mailAt: Long = 0L)
// OnboardingPerson.workspace: WorkspaceAccount = WorkspaceAccount(); codec key "workspace", lenient read, email capped at 254

fun interface WorkspaceHttp { suspend fun send(method: String, url: String, body: String?): HttpReply }
enum class DirectoryError { NO_CONSENT, NOT_ADMIN, TAKEN, DOMAIN, LICENSES, API_DISABLED, NETWORK, NOT_FOUND, FAILED }
sealed interface DirectoryResult<out T> { data class Ok<T>(val value: T) : DirectoryResult<T>; data class Failed(val error: DirectoryError, val status: Int) : DirectoryResult<Nothing> }
data class NewWorkspaceUser(val email: String, val firstName: String, val lastName: String, val password: String, val recoveryEmail: String)
data class WorkspaceUserInfo(val lastLoginMillis: Long, val mustChangePassword: Boolean)
class WorkspaceDirectory(private val http: WorkspaceHttp) {
    suspend fun insert(user: NewWorkspaceUser): DirectoryResult<Unit>          // POST .../admin/directory/v1/users, changePasswordAtNextLogin true
    suspend fun get(email: String): DirectoryResult<WorkspaceUserInfo>          // GET .../users/{email}?fields=lastLoginTime,changePasswordAtNextLogin
    suspend fun resetPassword(email: String, password: String): DirectoryResult<Unit> // PUT .../users/{email}
    suspend fun nextFree(address: String): String?                               // lea.martin2 .. 9, first that answers NOT_FOUND
}
fun directoryError(reply: HttpReply): DirectoryError
class GoogleDirectoryHttp(auth: GoogleUserApiAuth) : WorkspaceHttp   // only https://admin.googleapis.com/admin/directory/v1/users…, same transport settings as GoogleUserHttp

fun proposedWorkspaceAddress(template: String, fallbackTemplate: String, firstName: String, lastName: String): String
enum class AddressCheck { OK, EMPTY, INVALID, DOMAIN }
fun checkWorkspaceAddress(address: String, verifiedDomains: List<String>): AddressCheck  // DOMAIN only when the list is not empty
fun welcomeMailText(template: String, default: String, firstName: String, address: String, password: String, association: String): String
// placeholders {prénom} {adresse} {mot de passe} {association}; a template without {mot de passe} gets the password line appended
fun workspaceDone(info: WorkspaceUserInfo): Boolean
```

- [ ] Tests first, with a fake `WorkspaceHttp` recording method, url, body: insert sends the six JSON fields and maps 200 → Ok, 409 → `TAKEN`, 401 and scope-insufficient 403 → `NO_CONSENT`, 403 "Not Authorized to access this resource/api" → `NOT_ADMIN`, `accessNotConfigured` → `API_DISABLED`, a body naming a licence or user limit → `LICENSES`, 400 or 404 naming the domain → `DOMAIN`, status 0 → `NETWORK`, else `FAILED`; `get` parses `lastLoginTime` ("1970-01-01T00:00:00.000Z" = never) and the flag; `nextFree("lea.martin@x.org")` returns `lea.martin2@x.org` when 2 is free, null when 2 to 9 exist or a call fails; the address in the URL is percent-encoded; `GoogleDirectoryHttp` refuses another host or path; the codec round-trips, ignores an unknown state, and omits a default block; the mail text replaces each placeholder and appends the password when missing; `toString()` of `NewWorkspaceUser` does not contain the password (override it).
- [ ] Implement, run the tests, commit `Intégration: Workspace directory client and account logic`.

### Task 2: Settings, actions, view model

**Files:** `data/sync/InstitutionSettings.kt`, `data/sync/SettingsManager.kt` (three keys, as `onboarding_prefill_enabled` and `volunteer_portal_google_template` are done: declaration, both lists, export, remote apply); create `onboarding/workspace/WorkspaceAccountActions.kt` + test `WorkspaceAccountActionsTest.kt`; `onboarding/OnboardingService.kt` (a guarded write of the `workspace` block, like the `noctulist` one); `ui/viewmodel/EventManagerViewModel.kt`; extract the mail-sending core of `sendSignupFormMail` into a private `sendPlainMail(to, subject, text): FormMailResult`.

**Produces:**
```kotlin
sealed interface WorkspaceCreateOutcome {
    data class Done(val mailSent: Boolean, val password: String?) : WorkspaceCreateOutcome   // password only when the mail was not sent
    data class Refused(val error: DirectoryError, val status: Int, val suggestion: String?) : WorkspaceCreateOutcome // suggestion when TAKEN
    data class CreatedNotSaved(val password: String) : WorkspaceCreateOutcome                  // Google created it, the card write failed
    data object NotAllowed : WorkspaceCreateOutcome
}
class WorkspaceAccountActions(directory, saveCard: suspend (personId, WorkspaceAccount) -> Boolean, sendMail: suspend (to, text) -> Boolean, newPassword: () -> String, now: () -> Long) {
    suspend fun create(person: OnboardingPerson, firstName: String, lastName: String, address: String, personalEmail: String, mailText: (password: String) -> String): WorkspaceCreateOutcome
    suspend fun resend(person: OnboardingPerson, personalEmail: String, mailText: (String) -> String): WorkspaceCreateOutcome
    suspend fun refresh(person: OnboardingPerson): Boolean   // true when the card moved to DONE
}
// View model
val onboardingWorkspaceEnabled: StateFlow<Boolean>; val onboardingWorkspaceTemplate: StateFlow<String>; val onboardingWorkspaceMail: StateFlow<String>
fun setOnboardingWorkspaceEnabled(Boolean); fun setOnboardingWorkspaceTemplate(String); fun setOnboardingWorkspaceMail(String)   // through setOnboardingOrgSetting
fun workspaceCreationSupported(): Boolean            // desktop and GoogleUserApiAuth.isSupported
fun workspaceConsentGranted(): Boolean
suspend fun requestWorkspaceConsent(): Boolean       // org admin only
fun proposedWorkspaceAddressFor(person, fields): String
suspend fun createWorkspaceAccount(personId: String, address: String, personalEmail: String): WorkspaceCreateOutcome
suspend fun resendWorkspaceMail(personId: String, personalEmail: String): WorkspaceCreateOutcome
fun refreshWorkspaceAccount(personId: String)        // no-op without consent, at most once a minute per card
```

- [ ] Tests first for the actions with fakes: order insert → card `CREATED` → mail → card `MAIL_SENT`; a failed mail returns the password and leaves `CREATED`; `TAKEN` returns the suggestion and writes nothing; any refusal writes nothing and sends nothing; a failed card write returns `CreatedNotSaved`; two `create` calls at once for one card call `insert` once (a mutex per card); `resend` in `DONE` or `NONE` is `NotAllowed`; `refresh` writes `DONE` once and nothing when already `DONE`; an invalid or empty personal e-mail creates the account and returns the password (no mail).
- [ ] The view-model functions refuse (`NotAllowed`) when the setting is off, the device cannot create, the caller is not organisation admin, the update lock is engaged, the server is unreachable or the address fails `checkWorkspaceAddress`.
- [ ] Whole `:shared:desktopTest`, `:shared:compileDebugKotlinAndroid`, `:desktopApp:compileKotlinJvm`; commit `Intégration: Workspace account actions and settings`.

### Task 3: Fiche row, creation window, settings UI, strings

**Files:** `ui/screens/onboarding/OnboardingAccountBlock.kt` (a `WorkspaceRow` under the NoctuList row, same structure), create `ui/screens/onboarding/OnboardingWorkspaceDialog.kt` (frame as `OnboardingSendFormWindow`; make `NoticeBox` internal and reuse `OneTimePasswordBox`), `OnboardingScreen.kt` (open the window; call `refreshWorkspaceAccount` when a fiche opens), `ui/components/settings/OnboardingAccountsBlock.kt`, strings in the 7 locales.

**Behaviour:**
- Row hidden when the switch is off and the card has no Workspace state. States and lines: none « Pas de compte » + « Créer le compte »; `CREATED` « Compte créé, mail pas envoyé » + « Renvoyer le mail »; `MAIL_SENT` « Mail d'accueil envoyé le {date} » + « Renvoyer le mail »; `DONE` « Compte actif ». The address is shown under the line once it exists. Three small step marks (Compte créé, Mail envoyé, Première connexion) reflect the state.
- Android or an unsupported device: no button, the line « La création se fait depuis un ordinateur. »
- Window: field « Adresse du compte » (proposed, editable, checked live), « Mail d'accueil envoyé à » (the card's address, read-only; a line when the card has none: « Sans adresse personnelle, le mot de passe s'affichera ici. »), button « Créer ». First use: the button reads « Autoriser Google » and asks the consent, then becomes « Créer ». While running, the three steps tick; the buttons are disabled.
- Results: success closes to a short confirmation; mail not sent or card not saved shows the password once in `OneTimePasswordBox` with « Fermer »; errors in clear French in the amber box: « Ton compte Google n'est pas administrateur de ce Workspace. », « Cette adresse est déjà prise. » with a button « Utiliser {suggestion} », « Ce domaine n'appartient pas à ton Workspace. », « Plus de licence disponible dans ton Workspace. », « L'API Admin SDK n'est pas activée dans le projet Google. » with « Voir l'aide », « Pas de connexion. Réessaie. », « Google a refusé la création (code {code}). »
- Settings, block « Comptes », after the validation row: switch « Créer des comptes Google Workspace »; when on, row « Adresse » (the template, or « Comme pour Noctuspace » when empty) with « Modifier » (dialog with a live example from `PortalGoogleAddressTemplate`), row « Mail d'accueil » with « Modifier » (multi-line text, the four placeholders listed, « Rétablir le texte d'origine »); the block's help « ? » gains the prerequisites: Admin SDK API enabled in the association's Google project, the signed-in account is an administrator of the domain, a licence may be billed depending on the offer (free with Workspace for Nonprofits). Disabled with the admin-only line when `canEdit` is false.
- Default welcome mail (French; translate for the other locales):
  « Bonjour {prénom},\n\nTon compte Google de {association} est prêt.\n\nAdresse : {adresse}\nMot de passe provisoire : {mot de passe}\n\nConnecte-toi sur accounts.google.com. Google te demandera de choisir ton propre mot de passe à la première connexion.\n\nÀ bientôt »

- [ ] Build; render at most 8 off-screen pictures with a temporary uncommitted test (row in each state at 380 light, window idle / running / password shown / taken address at 1280 dark and 380 light, settings block on), look, fix, delete the test.
- [ ] Whole `:shared:desktopTest`, both compiles, `check-i18n`; commit `Intégration: Workspace account on the fiche and in the settings`.

### Task 4: Final review

One read-only reviewer over the branch's Part 4 commits (Review Focus above), one fix wave.
