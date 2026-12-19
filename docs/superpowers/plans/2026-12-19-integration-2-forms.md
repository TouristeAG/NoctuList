# Intégration, Part 2: the Forms Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sign-ups arrive on the Intégration board by themselves: an organisation admin links one form (Google Forms, Google Sheets, a reception link for Tally, Typeform, Jotform or a website) or imports a CSV file, every response becomes one card, once, and the settings and the board say when the form was last checked.

**Architecture:** One pure import core in `commonMain` turns any source into the same `ImportBatch` (questions plus raw responses); the existing `OnboardingService` turns a batch into cards with the gateway's "create if absent", under a deterministic document id, so a device and the server can import the same response at the same moment and still make one card. Sources are thin readers behind a fakeable HTTP seam. The server side (a scheduled check and the reception link) is a TypeScript mirror of the same core in `webform/functions`, pinned to the Kotlin one by a shared file of test vectors.

**Tech Stack:** Kotlin Multiplatform (the `commonMain` of this project is JVM only: `java.*`, `kotlinx.serialization.json` and the Google API client are available there), Compose Multiplatform 1.7.3, GitLive Firestore, kotlin.test; TypeScript on Node 22 with `firebase-functions` 7 and `firebase-admin` 14, `node --test`, the Firebase emulators.

**Spec:** `docs/superpowers/specs/2026-12-18-integration-design.md`, section « Partie 2 : les formulaires », with « Données » (`onboardingConfig/source`, `onboardingConfig/intake`, `onboardingPrivate/webhook`, `onboarding_server_check`), « Règles Firestore », « Réglages » block 1, « Textes », « Tests », « Mise en ligne ». Part 1 is built and on `main` (plan: `docs/superpowers/plans/2026-12-18-integration-1-board.md`).

**Look:** the approved mockup is `.superpowers/brainstorm/5503-1797607606/content/integration-v1.html` in the parent checkout (`/Users/leonardomondada/Documents/DEV/NoctuList PC Edition/`, read only). Open its Réglages tab (block « Formulaire », table « Champs ») and its Tableau tab (line « Formulaire vérifié il y a 2 min ») before Tasks 7, 8 and 12.

**Size and split:** Part 2 as specified is too big for one reviewable unit, so this file holds two parts with a hard boundary. **Part 2a (Tasks 1 to 8)** is the app side: import core, CSV, Google Sheets, Google Forms, the device check, the settings block and the state on the board. It ends in working software without any server change. **Part 2b (Tasks 9 to 12)** is the server side (scheduled check, reception link) and the few app screens that need it. **Task 13** verifies both. That makes 13 tasks; 2a can be merged and released before 2b starts.

## Global Constraints

- **No rules change.** Rules 26 already give `onboardingConfig/intake` to `admin` and `member`, every other `onboardingConfig` document (`source`, `fields`, and the new `server`) to the organisation admin for writing and to `admin` and `member` for reading, and `onboardingPrivate` to the organisation admin only. `NOCTULIST_FIRESTORE_RULES_VERSION` stays 26, both rule files stay untouched, the Part 1 readiness probe keeps working as it is. The server writes through the Admin SDK, which the rules do not see. If a task seems to need a rule, stop and report instead of bumping.
- Documents, verbatim, all under `orgs/{orgId}/`, each with `schema: 1` and `lastModified` (milliseconds): `onboardingConfig/source`, `onboardingConfig/intake`, `onboardingConfig/server` (plan decision 4), `onboardingPrivate/webhook`, `onboardingPrivate/hookRate`.
- Identifiers, verbatim. Card of a response: `r_` + the first 24 hexadecimal characters of SHA-256 of `kind|sourceId|responseId` (UTF-8). Field of a question: `q_` + the first 12 hexadecimal characters of SHA-256 of the question key. `sourceId`: the form id for Google Forms, `{spreadsheetId}:{gid}` for Google Sheets, the constant `hook` for the reception link, the empty string for CSV.
- Limits: 60 fields, 60 questions per source, 2000 characters per value, 200 per question label, 40 per field label (`ONBOARDING_NAME_MAX`), CSV file 5 MB, reception body 64 KB, 60 reception calls per hour and organisation.
- Institution key added, verbatim: `onboarding_server_check` (default `false`), in `FIREBASE_ONLY_KEYS`.
- The Intégration data is for organisation admins only, everything is synced between devices. The block « Formulaire » can be changed by the organisation admin only (the others see it disabled with the line `spaces_settings_admin_only`); checking the form and reading its state are open to `admin` and `member` devices.
- Google access by a device exists on desktop only (`GoogleUserApiAuth`); Android has none (`UnsupportedGoogleUserApiAuth`). On Android the Google sources show their state and say that linking is done from a computer; nothing there is an error.
- No new library, app side or server side. Google Forms and Sheets are read with plain HTTPS GET through the Google API client's `HttpRequestFactory` already on the classpath. The form is chosen by pasting its address: listing files would need the restricted Drive scope.
- Nothing is deployed or published by an implementer: no `firebase deploy`, no rules publishing, no call to a real Google API or a real Firebase project from a test. Server code is built and tested locally only (pure functions with a fake `fetch`, or the emulators). What the owner does to put it online is the last section.
- Logs, on devices and on the server, carry ids, counts and codes only: never an answer, a question label, a name or an address.
- Every write goes through `FirestoreGateway` (refused while `RequiredUpdateLock` is engaged). The UI disables its actions when the lock is engaged or the server is unreachable, as in Part 1.
- Tests are pure and offline: `FakeGateway` for Firestore, `FakeOnboardingHttp` for Google, a fake `fetch` on the server. Every parser, id rule and import rule is written test first.
- UI: match the mockup with Material 3 theme roles and `SettingsKit` (`SettingsBlock`, `SettingsRow`, `SettingsSwitchRow`, `SettingsDivider`, pills). Settings must be tidy and read without help.
- Copy: French is the reference and is given in the tasks. Short sentences, "tu", no em dash, no AI-sounding phrasing, a subtitle only when it adds information. Every new string in the 7 Compose locales (`values`, `-fr`, `-es`, `-zh-rTW`, `-zh-rCN`, `-la`, `-hi`), translated in the same register; `python3 scripts/check-i18n.py` must pass. The project has no plural resources: where a count changes the sentence, the task gives a `_one` and a `_many` key.
- `webform/` exists twice: Gradle's `syncWebFormResources` copies it into `shared/src/commonMain/composeResources/files/webform/` (without `functions/src` and `functions/test`). After `npm run build` in `webform/functions`, run one Gradle compile and commit both `webform/functions/lib/index.js` and its copy. `webform/firebase.json` is not changed by this plan (plan decision 9).
- Gradle: prefix `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, one task per call, never `./gradlew --stop`. An "IR lowering" error means rerun the task. After any Gradle run: `/usr/bin/git checkout -- shared/src/desktopMain/resources/*.dylib`.
- Git: use `/usr/bin/git`, branch `feature/integration-forms`. Never commit `.DS_Store`, `.claude/`, `guides/` or `.superpowers/`. Never `git stash`. No Co-Authored-By or attribution lines.

## Plan Decisions

The spec left these open, or the code contradicts it. Each is decided here, with what to do if it proves wrong.

1. **The form is linked by pasting its address**, not picked from a list. Google Forms needs the address of the editing page (`…/forms/d/{id}/edit`); the answering link (`…/forms/d/e/…/viewform`) carries another id that the API refuses, so it is recognised and explained. Fallback: a picker over `drive.metadata.readonly`, only for devices that already hold that scope.
2. **Sheets and CSV rows get their id row by row**: the first cell when it looks like a timestamp, otherwise the SHA-256 of the row. Two rows with the same timestamp get `#2`, `#3` in sheet order. The spec's "when the first column is a timestamp" is not judged for the whole sheet, because one stray row would then change every id and duplicate the board.
3. **Answers to a question that has no field yet are kept**, under the question's deterministic field id, so they appear when the field is created. The spec stores "active fields only"; this keeps that for fields that exist and are inactive.
4. **The server tells the app it is there in `onboardingConfig/server`** (`runAt`, `account`, `hook`), not in `source.serverAccount`: the app replaces the `source` document when a form is linked, and the reception link must be offered before any source exists. Fallback: also copy `account` into `source`.
5. **`intake.cursor` is a string**: for Google Forms the latest submission time in milliseconds, for Google Sheets `{dataRowCount}:{idOfLastRow}`. The server uses it to skip rows it already imported, without reading the cards.
6. **A new card takes `order = min(-now/1000, columnMin - 1) - index/1000`**, so the device and the server put new responses on top without a query (a query on `columnId` ordered by `order` would need a composite index).
7. **CSV does not replace the linked form.** Its columns are matched to fields by source key, then label, then recognised target; unmatched columns become fields filled by hand. CSV import is for the organisation admin.
8. **Server token: the metadata server with `?scopes=` first, and a JWT signed through IAM Credentials when Google answers that the scope is insufficient**; the mode that worked is remembered. Both paths are built and unit tested; the owner's first deploy shows which one runs (see « Putting Part 2 online »).
9. **The `/h/**` rewrite is added by `SiteWorkspace` when the functions are deployed, not written in `webform/firebase.json`**: a hosting-only deploy must never depend on a function that does not exist. Organisations that deploy by hand add the rewrite themselves.
10. **Jotform posts `multipart/form-data`**, which `firebase-functions` does not parse. A small text-only multipart parser is written and tested instead of adding `busboy`. Fallback: Jotform users write to a Google Sheet.
11. **`SERVER_FUNCTIONS` in `SetupRunner` is not extended**: the server step stays "done" when the public reception function is refused by an organisation policy.
12. **A CSV file that is not valid UTF-8 is read as Windows-1252** (what Excel writes in French), and a tab is accepted as a separator next to comma and semicolon.

## Review Focus

There is no Compose UI test harness, so on-screen behaviour is checked by hand in Task 13. These five are the most likely to bite; each is pinned by the test named.

1. Two people answer within the same second: the response sheet has two rows with the same timestamp, and both must become cards. (Task 1, `twoRowsWithTheSameTimestampGetDistinctIds`.)
2. Someone types a note in column A of the response sheet: that one row must not change the id of every other row and bring the whole board in twice. (Task 1, `oneOddRowDoesNotChangeTheOtherIds`.)
3. A question is added to the form after it was linked, or the reception link receives a question it never saw: the answers must not be lost while no field exists. (Task 2, `anUnknownQuestionIsKeptUnderItsQuestionId`; Task 12, `newQuestionsBecomeFieldsWithoutDetachingTheOthers`.)
4. The admin links another form while a check of the old one is still reading: the old responses must not land on the board as responses of the new form. (Task 3, `aBatchOfAnotherFormIsIgnored`.)
5. A CSV saved by Excel in French: semicolons, Windows-1252 accents, a line break inside a quoted cell. Names must come out intact. (Task 4, `anExcelFrenchFileKeepsItsAccents`, `aQuotedNewlineStaysInOneCell`.)

---

# Part 2a: the app side

### Task 1: Source documents and response identifiers

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingModels.kt` (paths, one limit)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingFormModels.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingFormCodec.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingResponseIds.kt`
- Create: `webform/functions/test/onboarding-cases.json` (vectors shared with the server, Task 9)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingFormCodecTest.kt`, `OnboardingResponseIdsTest.kt`; `shared/src/desktopTest/kotlin/com/eventmanager/app/onboarding/SharedOnboardingCasesTest.kt` (finds the JSON file the way `portal/SharedValidationCasesTest.kt` does)

**Interfaces:**
- Consumes: `OnboardingSourceKind`, `OnboardingLimits`, `cleanText` (Part 1).
- Produces (package `com.eventmanager.app.onboarding`):

```kotlin
// OnboardingPaths gains
const val SOURCE = "source"; const val INTAKE = "intake"; const val SERVER = "server"
const val PRIVATE = "onboardingPrivate"; const val WEBHOOK = "webhook"
// OnboardingLimits gains
const val QUESTION_LABEL = 200

data class OnboardingQuestion(val key: String, val label: String)
/** The one linked form. Never MANUAL or CSV. */
data class OnboardingFormSource(val kind: OnboardingSourceKind, val sourceId: String, val title: String,
    val questions: List<OnboardingQuestion>, val timestamped: Boolean = true)
enum class OnboardingCheckBy { DEVICE, SERVER }
data class OnboardingIntake(val cursor: String = "", val lastCheckAt: Long = 0L, val lastCheckBy: OnboardingCheckBy = OnboardingCheckBy.DEVICE,
    val lastCheckCount: Int = 0, val lastErrorCode: String = "")
data class OnboardingServerInfo(val runAt: Long, val account: String, val hook: Boolean)

// OnboardingFormCodec.kt
fun formSourceFromMap(map: Map<String, Any?>): OnboardingFormSource?
fun formSourceToMap(source: OnboardingFormSource, now: Long): Map<String, Any?>   // keys: schema, lastModified, kind, sourceId, title, questions[{key,label}], timestamped
fun intakeFromMap(map: Map<String, Any?>): OnboardingIntake?
fun intakeToMap(intake: OnboardingIntake, now: Long): Map<String, Any?>           // keys: schema, lastModified, cursor, lastCheckAt, lastCheckBy, lastCheckCount, lastErrorCode
fun serverInfoFromMap(map: Map<String, Any?>): OnboardingServerInfo?              // keys read: runAt, account, hook
fun serverAlive(info: OnboardingServerInfo?, now: Long): Boolean                  // runAt within the last 45 minutes
fun cleanErrorCode(raw: String): String                                           // other characters than A-Z, 0-9 and _ removed, 40 characters at most

// OnboardingResponseIds.kt
internal fun sha256Hex(text: String): String
fun responseDocId(kind: OnboardingSourceKind, sourceId: String, responseId: String): String
fun questionFieldId(key: String): String
fun isTimestamp(text: String): Boolean        // trimmed text matches ^\d{1,4}[./-]\d{1,2}[./-]\d{1,4}[ T,]+\d{1,2}:\d{2}
fun rowHash(cells: List<String>): String      // SHA-256 of the trimmed cells, trailing empty ones dropped, joined by U+001F
/** One id per data row, "" for a row with no non-blank cell. */
fun tableResponseIds(dataRows: List<List<String>>): List<String>
/** False only when there are rows and none starts with a timestamp: the settings then warn. */
fun tableIsTimestamped(dataRows: List<List<String>>): Boolean
```

- [ ] **Step 1: Write `onboarding-cases.json`** with these vectors (they were computed once; both languages must reproduce them):

```json
{
  "docIds": [
    { "kind": "GOOGLE_FORMS", "sourceId": "form-1", "responseId": "resp-1", "id": "r_2ffdc90e8fef9d8f426855da" },
    { "kind": "GOOGLE_SHEETS", "sourceId": "sheet-1:0", "responseId": "12/12/2026 14:02:11", "id": "r_c57e4d242d2eb53a1b035679" },
    { "kind": "CSV", "sourceId": "", "responseId": "12/12/2026 14:02:11#2", "id": "r_0759303150a579facd775e6b" },
    { "kind": "WEBHOOK", "sourceId": "hook", "responseId": "abc", "id": "r_407ab353583c7152bcfca5e0" }
  ],
  "rowHashes": [
    { "cells": [" Léa ", "Martin", "lea@example.org", "", ""], "hash": "a57d0d13b3fe0f757a7737ad33921c321df9b0d04ab159a77838222f1138ad61" }
  ],
  "fieldIds": [
    { "key": "Prénom", "id": "q_e325bf8f903f" },
    { "key": "7f3a2b1c", "id": "q_2ae6c08181c2" }
  ],
  "timestamps": [
    { "text": "12/12/2026 14:02:11", "is": true }, { "text": " 2026-12-12T14:02:11Z", "is": true },
    { "text": "12.12.2026, 14:02", "is": true }, { "text": "12/12/2026", "is": false },
    { "text": "Léa", "is": false }, { "text": "2026", "is": false }, { "text": "", "is": false }
  ]
}
```

- [ ] **Step 2: Write the failing tests.**
  - `SharedOnboardingCasesTest`: one test per array of the file (`docIdsMatchTheSharedCases`, `rowHashesMatch`, `fieldIdsMatch`, `timestampsMatch`).
  - `OnboardingResponseIdsTest`:
    - `aTimestampRowUsesItsFirstCell`: rows `["12/12/2026 14:02:11","Léa"]` gives that string as id.
    - `aRowWithoutTimestampUsesItsHash`: `["Léa","Martin"]` gives `rowHash` of it.
    - `twoRowsWithTheSameTimestampGetDistinctIds`: three rows with the same first cell give `t`, `t#2`, `t#3`.
    - `oneOddRowDoesNotChangeTheOtherIds`: the ids of rows 1 and 3 are equal with and without a row 2 whose first cell is `"à rappeler"`.
    - `twoIdenticalRowsWithoutTimestampAreOneResponse`: same hash twice, no suffix.
    - `anEmptyRowHasNoId`: `["", "  "]` gives `""`.
    - `aSheetIsTimestampedWhenEmptyOrWhenARowIs`: `emptyList()` true; one timestamp row among others true; only name rows false.
  - `OnboardingFormCodecTest`:
    - `aSourceRoundTrips`.
    - `whatIsNotALinkedFormIsNull`: kind `MANUAL`, kind `CSV`, an unknown kind, `schema = 2`, a missing schema each give `null`; a blank `sourceId` gives `null` for every kind (the reception link carries `hook`).
    - `questionsAreCleanedAndCapped`: 70 questions keep the first 60; a 300 character label is cut to 200; a blank key is dropped; a repeated key keeps its first label.
    - `anIntakeRoundTripsAndToleratesDamage`: `lastCheckAt` given as `Double` decodes; an unknown `lastCheckBy` is `DEVICE`; a negative count is `0`; `lastErrorCode = "NO_ACCESS: léa@x"` decodes to `NO_ACCESS` (every character outside `A-Z`, `0-9` and `_` is removed, so free text can never ride in a code).
    - `theServerIsAliveForFortyFiveMinutes`: `runAt = now - 44 min` true, `now - 46 min` false, `null` false.
- [ ] **Step 3: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`; expected: compilation fails.
- [ ] **Step 4: Implement.** Decode numbers through the helpers `OnboardingCodec.kt` already has (make the private `asString`, `asLong`, `asMap`, `asList`, `schemaOk` `internal` instead of copying them). `sha256Hex` uses `java.security.MessageDigest`.
- [ ] **Step 5: Run** the same command; expected: pass. Restore the dylibs.
- [ ] **Step 6: Commit** `Intégration: linked form documents and response identifiers`.

---

### Task 2: Questions to fields, a response to a card

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingQuestions.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingImportLogic.kt`
- Modify: `webform/functions/test/onboarding-cases.json` (array `people`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingQuestionsTest.kt`, `OnboardingImportLogicTest.kt`; `SharedOnboardingCasesTest.kt`

**Interfaces:**
- Consumes: Task 1; `OnboardingField`, `OnboardingTarget`, `OnboardingPerson`, `personToMap`, `cleanText`, `cleanName`, `fold` (the accent folding of `OnboardingBoardLogic.kt`).
- Produces:

```kotlin
// OnboardingQuestions.kt
fun recogniseTarget(label: String): OnboardingTarget          // CUSTOM when nothing matches
/** [current] adapted to [questions]. [detachMissing]: a field whose question is gone becomes a field filled by hand. */
fun fieldsForSource(current: List<OnboardingField>, questions: List<OnboardingQuestion>, detachMissing: Boolean): List<OnboardingField>

// OnboardingImportLogic.kt
data class RawResponse(val responseId: String, val receivedAt: Long, val answers: List<Pair<String, String>>)   // question key to raw value
data class ImportBatch(val kind: OnboardingSourceKind, val sourceId: String, val title: String, val questions: List<OnboardingQuestion>,
    val responses: List<RawResponse>, val cursor: String, val timestamped: Boolean = true,
    /** Question key to field id, consulted before the fields' source keys (CSV). */
    val keyToField: Map<String, String> = emptyMap())
fun answersToFields(answers: List<Pair<String, String>>, fields: List<OnboardingField>, keyToField: Map<String, String> = emptyMap()): Map<String, String>
fun importOrder(now: Long, index: Int, columnMin: Double?): Double
fun importedPerson(batch: ImportBatch, response: RawResponse, fields: List<OnboardingField>, arrivalColumnId: String, order: Double, now: Long): OnboardingPerson
```

- Recognition, which the tests pin. The label is folded (lower case, accents removed, every character that is not a letter or a digit turned into a space). A Latin label of more than 6 words is never recognised. Targets are tried in this order and the first match wins; Latin keywords match whole words, the others match as substrings unless marked exact:

| Target | Keywords |
|---|---|
| `EMAIL` | `email`, `e mail`, `mail`, `courriel`, `correo`, `邮箱`, `郵箱`, `电子邮件`, `電子郵件`, `ईमेल` |
| `PHONE` | `telephone`, `tel`, `phone`, `mobile`, `portable`, `natel`, `telefono`, `movil`, `celular`, `电话`, `電話`, `手机`, `手機`, `फोन`, `फ़ोन` |
| `BIRTH_DATE` | `naissance`, `birth`, `birthday`, `nacimiento`, `生日`, `出生`, `जन्म` |
| `AGE` | `age`, `edad`, `年龄`, `年齡`, `उम्र`, `आयु` |
| `GENDER` | `genre`, `sexe`, `gender`, `sex`, `genero`, `sexo`, `性别`, `性別`, `लिंग` |
| `FULL_NAME` | both `prenom` and `nom`; `nom complet`; `full name`; `nombre completo`; both `nombre` and `apellido` or `apellidos`; `姓名`; `नाम`; the whole label is `name` |
| `FIRST_NAME` | `prenom`, `first name`, `firstname`, `given name`, `nombre`, `名字`, exact `名` |
| `LAST_NAME` | `nom`, `last name`, `lastname`, `surname`, `family name`, `apellido`, `apellidos`, `姓氏`, exact `姓` |

- `fieldsForSource`, question by question, in order:
  1. A field already has `sourceKey == key`: unchanged.
  2. Otherwise a field with the id `questionFieldId(key)` exists (the question came back): it takes the key again.
  3. Otherwise the label is recognised as a target that no field with a non-blank `sourceKey` holds: when a field holds that target with a blank `sourceKey` (the defaults `f_first`, `f_last`, `f_email`, `f_phone`), that field takes the key and keeps its id, label and switches; when none does, a new field is added (`id = questionFieldId(key)`, `label = cleanName(label)` or the key when blank, that target, `primary = true`, `active = true`).
  4. Otherwise a new free field: same id rule, `CUSTOM`, `primary = false`, `active = true`.
  Existing fields keep their place, new ones follow in question order. Nothing is added beyond 60 fields. With `detachMissing`, a field whose `sourceKey` is not a question key any more gets `sourceKey = ""`.
- `answersToFields`: the field id of a key is `keyToField[key]`, else the field with that `sourceKey`, else `questionFieldId(key)`. An inactive field receives nothing. Values go through `cleanText`; blank ones are left out; two answers to one key are joined with `", "`; at most 60 entries, in answer order.
- `importedPerson`: `id = responseDocId(batch.kind, batch.sourceId, response.responseId)`, `status ACTIVE`, the arrival column, `seen = false`, `createdAt = lastModified = now`, `archivedAt = 0`, `source = OnboardingSource(batch.kind, response.responseId, response.receivedAt)` with `now` when `receivedAt` is `0`, empty `edited`, `checks` and `note`.
- `importOrder`: `min(-now / 1000.0, (columnMin ?: Double.POSITIVE_INFINITY) - 1.0) - index * 0.001`.

- [ ] **Step 1: Write the failing tests.**
  - `OnboardingQuestionsTest`:
    - `labelsAreRecognised`: «Adresse e-mail» `EMAIL`; «Numéro de téléphone» `PHONE`; «Date de naissance» `BIRTH_DATE`; «Quel âge as-tu ?» `AGE`; «Genre» `GENDER`; «Prénom» `FIRST_NAME`; «Nom de famille» `LAST_NAME`; «Nom et prénom» `FULL_NAME`; «Full name» `FULL_NAME`; «Name» `FULL_NAME`; «First name» `FIRST_NAME`; «Apellidos» `LAST_NAME`; «姓名» `FULL_NAME`; «电子邮件» `EMAIL`.
    - `otherLabelsAreFree`: «Quels postes t'intéressent ?», «Message» (must not match `age`), «Comment as-tu entendu parler de notre nom ?» (more than 6 words) are `CUSTOM`.
    - `theDefaultFieldsAdoptTheRecognisedQuestions`: the four default fields plus questions `k1` «Prénom», `k2` «Nom», `k3` «Adresse e-mail», `k4` «Téléphone», `k5` «Quels postes t'intéressent ?» give 5 fields; `f_first.sourceKey == "k1"` and so on, ids and labels of the four unchanged; the fifth has `id == questionFieldId("k5")`, `CUSTOM`, active, not primary.
    - `aSecondEmailQuestionIsAFreeField`.
    - `changingTheFormDetachesWhatIsGone`: with `detachMissing = true` and new questions, the fields of the old form keep id, label and values but have `sourceKey == ""`.
    - `addingOnlyNeverDetaches`: same call with `false` leaves the old source keys.
    - `linkingTwiceChangesNothing`: `fieldsForSource(fieldsForSource(f, q, true), q, true) == fieldsForSource(f, q, true)`.
    - `aQuestionThatComesBackFindsItsOldField`.
    - `aSixtyFirstFieldIsNeverAdded`.
  - `OnboardingImportLogicTest`:
    - `answersGoToTheirField`; `anInactiveFieldReceivesNothing`.
    - `anUnknownQuestionIsKeptUnderItsQuestionId`: an answer to key `k9` with no field is stored under `questionFieldId("k9")`.
    - `valuesAreTrimmedCappedAndBlankOnesDropped`: `" a "` gives `a`; 3000 characters give 2000; `"  "` gives no entry.
    - `twoAnswersToOneQuestionAreJoined`; `noMoreThanSixtyValues`; `theCsvMappingWinsOverSourceKeys`.
    - `aNewCardIsUnseenInArrivalWithItsSource`.
    - `newCardsGoOnTop`: `importOrder(1_000_000, 0, null) == -1000.0`; `importOrder(1_000_000, 2, null) == -1000.002`; `importOrder(1_000_000, 0, -5000.0) == -5001.0`.
  - Add to the JSON file an array `people` with one case (kind `GOOGLE_FORMS`, source `form-1`, response `resp-1` received at `1766000000000` with answers `k1` «Léa» and `k9` «Bar», fields `f_first` with source key `k1`, arrival `c_new`, `now = 1766000100000`, index `0`) and the full expected document, written out key by key as `personToMap` produces it (`order` `-1766000100.0`). `SharedOnboardingCasesTest.importedCardsMatchTheSharedCase` compares `personToMap(importedPerson(…))` with it, numbers compared as doubles.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`; expected: compilation fails.
- [ ] **Step 3: Implement** both files.
- [ ] **Step 4: Run** the same command; expected: pass. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: questions become fields, responses become cards`.

---

### Task 3: Importing through the service

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingService.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingImportTest.kt` (on `FakeGateway` of `portal/PortalServiceFakes.kt`, as `OnboardingServiceTest` does)

**Interfaces:**
- Consumes: Tasks 1 and 2; `FirestoreGateway.createDocumentIfAbsent`, `setPlainDocument`, `deleteDocument`.
- Produces, in `OnboardingService.kt` (the two types at top level, the rest as members of the service):

```kotlin
enum class ImportMode { NEW_ONLY, REIMPORT }
data class ImportResult(val created: Int, val updated: Int, val skipped: Int, val failed: Int)

val source: StateFlow<OnboardingFormSource?>        // null when no form is linked
val intake: StateFlow<OnboardingIntake?>
val server: StateFlow<OnboardingServerInfo?>
/** Every document id of onboardingPeople, tombstones included. */
fun knownIds(): Set<String>
suspend fun importBatch(batch: ImportBatch, mode: ImportMode, recordCheck: Boolean): ImportResult
suspend fun recordCheckFailure(code: String): Boolean
/** Adapts the fields to the form, stores it as the linked form and forgets the cursor. Imports nothing. */
suspend fun linkSource(batch: ImportBatch): Boolean
suspend fun unlinkSource(): Boolean
```

- Rules the tests pin:
  - The three flows come from the `onboardingConfig` listener that already exists; `stop()` resets them. The people listener keeps the id of every document, deleted ones included, before it filters.
  - `importBatch` does nothing (all zeros) until `loaded` and while the board is null. A batch of kind `GOOGLE_FORMS`, `GOOGLE_SHEETS` or `WEBHOOK` whose kind or `sourceId` differs from `source.value` is ignored (all zeros); `CSV` is not compared.
  - `NEW_ONLY`: responses are taken oldest first (`receivedAt`, then input order). An id in `knownIds()` is `skipped`. The others go through `createDocumentIfAbsent` with `personToMap(importedPerson(…))`: `true` counts as `created`, `false` as `skipped`, an exception as `failed`. `columnMin` is the smallest `order` of the active cards of the arrival column when the import starts; `index` grows with each created card, so the newest response ends on top.
  - `REIMPORT`: a response whose card is in `people` is compared field by field: for every key of `answersToFields` that is not in the card's `edited` and whose value differs, and for every field that has a source key among `batch.questions`, is not in `edited`, holds a value on the card and has no answer any more (written as `""`), one merge write `{ fields: {changed only}, lastModified }` is sent and counted as `updated`. No change, no write. A known id that is not in `people` (tombstone) is `skipped`. An unknown id is created as in `NEW_ONLY`.
  - `recordCheck`: after the loop, a merge write of `intake` with `lastCheckAt = now`, `lastCheckBy = DEVICE`, `lastCheckCount = created`, `lastErrorCode = ""`, and `cursor = batch.cursor`. When `failed > 0` the stored cursor is kept and the code is `WRITE_FAILED`, so the next check reads the same responses again.
  - `recordCheckFailure(code)`: merge write of `lastCheckAt`, `lastCheckBy = DEVICE`, `lastCheckCount = 0`, `lastErrorCode = cleanErrorCode(code)`; the cursor is not touched.
  - `linkSource`: refused (false, nothing written) while `fieldsLocked`. It saves `fieldsForSource(fields.value, batch.questions, detachMissing = true)` through `saveFields`, then writes `source` (`merge = false`) from the batch, then writes `intake` with an empty cursor and no error. When the fields cannot be saved, the source is not written.
  - `unlinkSource`: saves `fieldsForSource(fields.value, emptyList(), true)`, deletes `onboardingConfig/source`, deletes `onboardingPrivate/webhook` (a refusal of that last delete is ignored).

- [ ] **Step 1: Write the failing tests** (`OnboardingImportTest`, `runTest`, `clock = { 1000L }`):
  - `aResponseBecomesOneCardHoweverOftenItIsImported`: the same batch twice gives one document; the second result is `created = 0, skipped = 1`.
  - `aDeletedResponseNeverComesBack`: import, `delete(id)`, push, import again: the document is still `DELETED` and `created == 0`.
  - `tombstonesCountAsKnown`.
  - `twoDevicesImportingAtOnceMakeOneCard`: two services on one `FakeGateway`, no push between the two imports: one document, the second result `skipped = 1`.
  - `newCardsLandOnTopOfArrivalNewestFirst`: with an existing card of order `-5.0` and two responses, the newest has the smallest order and both are below `-5.0`.
  - `theCardIsCreatedWithEveryKeyTheRulesAskFor`: the written map holds `schema`, `status`, `columnId`, `createdAt`.
  - `reimportUpdatesOnlyUneditedFields`: a card with `edited = {f_email}`, a note, a ticked box, moved to another column; the batch changes e-mail and phone: the phone changes, the e-mail does not, column, box and note are untouched, and the keys of the write are exactly `fields` and `lastModified`.
  - `reimportEmptiesAnAnswerThatWasRemoved`, `reimportWritesNothingWhenNothingChanged`, `reimportCreatesWhatIsMissingAndSkipsTombstones`.
  - `aFailedWriteKeepsTheCursor`: with the card's path in `deniedPaths`, `failed == 1`, the stored cursor is the old one and `lastErrorCode == "WRITE_FAILED"`.
  - `aBatchOfAnotherFormIsIgnored`: source `form-1` linked, a batch of `form-2`: nothing is written, the result is all zeros.
  - `linkingWritesFieldsThenSourceAndForgetsTheCursor`; `linkingIsRefusedWhileTheFieldsAreLocked`; `unlinkingTurnsEveryFieldIntoAManualOne`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingImportTest"`; expected: compilation fails.
- [ ] **Step 3: Implement** in the service, reusing its `guarded` and `write` helpers. Log counts only.
- [ ] **Step 4: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`; expected: pass, Part 1 tests included. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: idempotent import and re-import in the service`.

---

### Task 4: CSV and tables

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingTable.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingService.kt` (`importCsv`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingTableTest.kt`, `OnboardingImportTest.kt`

**Interfaces:**
- Consumes: Tasks 1 to 3.
- Produces:

```kotlin
const val CSV_MAX_BYTES = 5 * 1024 * 1024
sealed interface CsvRead { data class Ok(val rows: List<List<String>>) : CsvRead; data class Failed(val code: String) : CsvRead }   // TOO_BIG, UNREADABLE, EMPTY
fun parseCsv(bytes: ByteArray): CsvRead
fun detectSeparator(firstLine: String): Char                 // ',', ';' or '\t': the most frequent outside quotes, ',' on a tie
/** First row = questions. Null when there is no header row. Used by CSV and Google Sheets. */
fun tableBatch(kind: OnboardingSourceKind, sourceId: String, title: String, rows: List<List<String>>, now: Long, zone: java.time.ZoneId): ImportBatch?
fun parseTimestamp(text: String, zone: java.time.ZoneId): Long?
data class CsvMapping(val fields: List<OnboardingField>, val keyToField: Map<String, String>)
fun csvMapping(fields: List<OnboardingField>, questions: List<OnboardingQuestion>): CsvMapping

// OnboardingService: null when the fields had to change and could not be saved
suspend fun importCsv(batch: ImportBatch): ImportResult?
```

- Rules:
  - `parseCsv`: more than `CSV_MAX_BYTES` is `TOO_BIG`; a NUL byte is `UNREADABLE`; a UTF-8 BOM is dropped; bytes that are not valid UTF-8 are decoded as Windows-1252; the separator is detected on the first line; `"` quotes a cell, `""` is a quote inside one, separators and line breaks inside quotes belong to the cell; `\r\n`, `\n` and `\r` end a row; rows with no non-blank cell are dropped; no row left is `EMPTY`.
  - `tableBatch`: question keys are the trimmed header cells; a blank header is `col_{n}` (n from 1); a repeated header gets ` (2)`, ` (3)`. Column 1 is left out of the questions and of the answers when there are data rows and `tableIsTimestamped`, or when its folded header is one of `horodateur`, `horodatage`, `timestamp`, `submitted at`, `submission date`, `marca temporal`, `date de soumission`. At most 60 question columns. Ids come from `tableResponseIds`; rows with id `""` are skipped. `receivedAt = parseTimestamp(first cell)` or `0`. `cursor = "{number of data rows}:{id of the last one}"`, `"0:"` when there is none. `timestamped = tableIsTimestamped(dataRows)`.
  - `parseTimestamp`: ISO forms (`2026-12-12T14:02:11Z`, `2026-12-12 14:02:11`) and `d/M/yyyy H:mm[:ss]` with `/`, `.` or `-`; day first, month first only when the second number is above 12; no zone in the text means `zone`. Anything else is `null`. It is for the « Reçue le » line only, never for an id.
  - `csvMapping`: a header goes to the field with that `sourceKey`, else to the field whose folded label equals the folded header, else to the field holding the recognised target, else to a new field filled by hand (`id = questionFieldId(key)`, `label = cleanName(header)`, `CUSTOM`, active, not primary, `sourceKey = ""`), within the limit of 60. A field is used by one header only.
  - `importCsv`: saves `csvMapping(…).fields` when they differ from the current ones (null when refused), then `importBatch(batch.copy(keyToField = …), NEW_ONLY, recordCheck = false)`.

- [ ] **Step 1: Write the failing tests** (`OnboardingTableTest`):
  - `commasAndSemicolonsAreDetected`, `aTabSeparatedFileIsRead`, `aBomIsDropped`, `aQuotedSeparatorStaysInTheCell`, `aDoubledQuoteIsOneQuote`, `aQuotedNewlineStaysInOneCell` (`"a";"ligne 1\nligne 2"` is one row of two cells), `everyLineEndingWorks`, `blankLinesAreDropped`.
  - `anExcelFrenchFileKeepsItsAccents`: the Windows-1252 bytes of `Prénom;Nom\r\nLéa;Müller\r\n` give `Léa` and `Müller`.
  - `aBinaryFileIsUnreadable`, `aFileOverFiveMegabytesIsRefused`, `aFileWithOnlyBlankLinesIsEmpty`.
  - `theTimestampColumnIsNotAQuestion`; `anEmptySheetWithAHorodateurHeaderHasNoSuchQuestionEither`; `blankAndRepeatedHeadersGetUsableKeys`; `theCursorIsTheRowCountAndTheLastId`; `aRowOfBlanksIsSkipped`; `onlySixtyColumnsBecomeQuestions`.
  - `timestampsAreReadDayFirst`: `12/11/2026 14:02:11` in UTC is 12 November; `11/13/2026 09:00` is 13 November; `2026-12-12T14:02:11Z` is exact; `Léa` is null.
  - `aHeaderFindsItsFieldByKeyThenLabelThenTarget`; `anUnknownHeaderBecomesAFieldFilledByHand`; `twoHeadersNeverShareAField`.
  - In `OnboardingImportTest`: `aCsvImportedTwiceAddsNobody`; `aCsvDoesNotTouchTheLinkedFormNorItsCursor`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`; expected: compilation fails.
- [ ] **Step 3: Implement.** The CSV reader is a small state machine over characters; no library.
- [ ] **Step 4: Run** the same command; expected: pass. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: CSV import`.

---

### Task 5: Google access and Google Sheets

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/remote/InstitutionGoogleWebOAuth.kt` (two scope constants)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/drive/GoogleUserApiAuth.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/data/drive/GoogleUserApiAuth.desktop.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/google/OnboardingHttp.kt`, `GoogleSheetsReader.kt`
- Create: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingFakes.kt` (`FakeOnboardingHttp`)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/GoogleSheetsReaderTest.kt`

**Interfaces:**
- Consumes: `tableBatch` (Task 4); `GoogleUserApiAuth.requestInitializer()`.
- Produces:

```kotlin
// InstitutionGoogleWebOAuth
const val SCOPE_FORMS_BODY_READONLY = "https://www.googleapis.com/auth/forms.body.readonly"
const val SCOPE_FORMS_RESPONSES_READONLY = "https://www.googleapis.com/auth/forms.responses.readonly"

// GoogleUserApiAuth
/** Interactive incremental consent for [scopes], on top of what is already granted. */
suspend fun requestScopes(scopes: List<String>): DriveConsentResult

// onboarding/google/OnboardingHttp.kt
data class HttpReply(val status: Int, val body: String)            // status 0: no answer
fun interface OnboardingHttp { suspend fun get(url: String): HttpReply }
class GoogleUserHttp(private val auth: GoogleUserApiAuth) : OnboardingHttp
fun googleErrorCode(reply: HttpReply): String
sealed interface ReadResult { data class Ok(val batch: ImportBatch) : ReadResult; data class Failed(val code: String) : ReadResult }

// GoogleSheetsReader.kt
data class SheetRef(val spreadsheetId: String, val gid: Long) { val sourceId: String get() = "$spreadsheetId:$gid" }
fun parseSheetAddress(input: String): SheetRef?
fun sheetRefOf(sourceId: String): SheetRef?
class GoogleSheetsReader(private val http: OnboardingHttp, private val clock: () -> Long, private val zone: java.time.ZoneId) {
    suspend fun read(ref: SheetRef): ReadResult
}

// OnboardingFakes.kt
class FakeOnboardingHttp(val replies: MutableMap<String, HttpReply> = mutableMapOf()) : OnboardingHttp { val requested: MutableList<String> }   // an unknown url answers 404
```

- Rules:
  - `requestScopes` on desktop is today's `requestDriveConsent` flow with the scope list `OAUTH_SCOPES + scopes`, `prompt=consent` and `include_granted_scopes=true`; it stores the granted set with `setDriveImportGrantedScopes` and never touches the Drive import error text. `requestDriveConsent()` becomes a call to it with `DRIVE_IMPORT_SCOPES` plus its own error bookkeeping. `UnsupportedGoogleUserApiAuth` answers `Unsupported`.
  - `GoogleUserHttp` answers `HttpReply(0, "")` for any url that does not start with `https://sheets.googleapis.com/` or `https://forms.googleapis.com/`, when there is no request initializer, and on any exception (cancellation is rethrown). It runs on `Dispatchers.IO` with `GoogleNetHttpTransport.newTrustedTransport().createRequestFactory(initializer)`, `throwExceptionOnExecuteError = false`, 15 second timeouts.
  - `googleErrorCode`: `0` is `NETWORK`; `403` whose body contains `SERVICE_DISABLED` or `accessNotConfigured` is `API_DISABLED`; `401` and `403` are `NO_ACCESS`; `404` is `NOT_FOUND`; anything else is `HTTP_{status}`.
  - `parseSheetAddress`: the id after `/spreadsheets/d/` (`[A-Za-z0-9_-]{20,}`) or a bare id; `gid` from `#gid=` or `?gid=`/`&gid=`, `0` when absent.
  - `read`: GET `https://sheets.googleapis.com/v4/spreadsheets/{id}?fields=properties.title,sheets.properties(sheetId,title)`, pick the tab whose `sheetId` equals `gid`, or the first tab when `gid` is `0` and no tab has it, else `NOT_FOUND`. Then GET `…/v4/spreadsheets/{id}/values/{range}?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE`, where the range is the tab title between single quotes (a quote in the title doubled), URL encoded. The batch is `tableBatch(GOOGLE_SHEETS, ref.sourceId, spreadsheet title, rows, …)`. A body that is not the expected JSON, or no header row, is `BAD_SHAPE`. Parse with `kotlinx.serialization.json`.

- [ ] **Step 1: Write the failing tests** (`GoogleSheetsReaderTest`, canned JSON bodies in the test file):
  - `addressesAreRead`: `https://docs.google.com/spreadsheets/d/{id}/edit#gid=123` gives `(id, 123)`; `…/edit?gid=5#gid=5` gives `5`; a bare id gives `gid 0`; `https://example.org` gives null; `sheetRefOf(ref.sourceId) == ref`.
  - `theTabOfTheAddressIsRead`; `theFirstTabIsTheFallbackForGidZero`; `anUnknownTabIsNotFound`.
  - `aTabNameWithASpaceAndAQuoteIsQuoted`: tab `Réponses d'été` requests a url containing `%27R%C3%A9ponses%20d%27%27%C3%A9t%C3%A9%27` (encode with `URLEncoder.encode(range, "UTF-8")` and turn `+` into `%20`).
  - `rowsBecomeResponsesWithTimestampIds`; `aRefusedSheetSaysNoAccess` (403); `aDisabledApiSaysSo`; `noAnswerIsANetworkError`; `garbageIsABadShape`.
  - `nothingButGoogleIsEverCalled`: `GoogleUserHttp(UnsupportedGoogleUserApiAuth()).get("https://example.org/x")` is `HttpReply(0, "")`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.GoogleSheetsReaderTest"`; expected: compilation fails.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** the test (pass), then `./gradlew :shared:compileDebugKotlinAndroid` and `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: Google Sheets reader and consent for extra scopes`.

---

### Task 6: Google Forms

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/google/GoogleFormsReader.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/GoogleFormsReaderTest.kt`

**Interfaces:**
- Consumes: `OnboardingHttp`, `HttpReply`, `ReadResult`, `googleErrorCode`, `FakeOnboardingHttp` (Task 5); `ImportBatch`, `RawResponse`.
- Produces:

```kotlin
sealed interface FormAddress { data class Id(val formId: String) : FormAddress; data object PublishedLink : FormAddress; data object Invalid : FormAddress }
fun parseFormAddress(input: String): FormAddress
const val FORMS_CURSOR_MARGIN_MS = 600_000L
class GoogleFormsReader(private val http: OnboardingHttp, private val clock: () -> Long) {
    /** [cursor]: the stored intake cursor, "" to read everything. */
    suspend fun read(formId: String, cursor: String): ReadResult
}
```

- Rules:
  - `parseFormAddress`: `/forms/d/e/` anywhere is `PublishedLink`; `/forms/d/{id}` with `[A-Za-z0-9_-]{20,}` is `Id`; a bare id is `Id`; everything else, `forms.gle` links included, is `Invalid`.
  - Questions: GET `https://forms.googleapis.com/v1/forms/{id}`. Title: `info.title`, else `info.documentTitle`. For each entry of `items`: `questionItem.question.questionId` with the item's `title`; for `questionGroupItem.questions[]`, each `questionId` with the label `{item title} / {rowQuestion.title}`. Items without a question are skipped.
  - Responses: GET `https://forms.googleapis.com/v1/forms/{id}/responses?pageSize=5000`, with `&filter=` set to the URL encoded text `timestamp >= {t}` when the cursor is a number, `t` being that number minus `FORMS_CURSOR_MARGIN_MS` as `yyyy-MM-dd'T'HH:mm:ss'Z'` in UTC; follow `nextPageToken` with `&pageToken=`, 20 pages at most. For each response: `responseId`; `receivedAt` from `lastSubmittedTime`, else `createTime`; for each entry of `answers`, the values of `textAnswers.answers[].value`, or of `fileUploadAnswers.answers[].fileName`, joined with `", "`.
  - `cursor` of the batch: the largest `receivedAt` read, never below the cursor given, as a decimal string. `timestamped = true`.
  - Any failed call returns `Failed(googleErrorCode(reply))`; a body of another shape returns `Failed("BAD_SHAPE")`.

- [ ] **Step 1: Write the failing tests:**
  - `anEditingAddressGivesTheId`; `anAnsweringLinkIsRecognisedAsSuch` (`https://docs.google.com/forms/d/e/1FAIpQLSd…/viewform`); `aShortLinkIsInvalid`.
  - `questionsComeFromItemsAndGrids`: a text item, a grid of two rows and a section title give three questions with the labels above.
  - `answersAreJoinedPerQuestion` (a checkbox question with two values gives `"Bar, Entrée"`); `anUploadGivesItsFileName`.
  - `pagesAreFollowed`: two pages give the responses of both, and the second request carries the page token.
  - `theFilterStartsTenMinutesBeforeTheCursor`: cursor `1797084000000` (2026-12-12T14:00:00Z) requests a url whose decoded filter is `timestamp >= 2026-12-12T13:50:00Z`.
  - `noCursorMeansNoFilter`; `theCursorNeverGoesBack` (cursor `2000`, responses all older: the batch cursor is `2000`).
  - `aRefusedFormSaysNoAccess`; `garbageIsABadShape`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.GoogleFormsReaderTest"`; expected: compilation fails.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** the test; expected: pass. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: Google Forms reader`.

---

### Task 7: The check by a device, and its state on the board

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingCheck.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt` (next to `ensureOnboardingService`, L3944, and `onOnboardingPageOpened`, L4031)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/onboarding/OnboardingScreen.kt` (`TopBar` L502, the empty line)
- Modify: both roots where they call `OnboardingScreen`, and both settings screens (one-shot page request)
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingCheckTest.kt`

**Interfaces:**
- Consumes: the service (Task 3), both readers (Tasks 5, 6), `createGoogleUserApiAuth`, `DateFormatUtils.formatSyncPillTimeAgo` (the "il y a 2 min" wording the app already has).
- Produces:

```kotlin
// OnboardingCheck.kt
enum class CheckAbility { CAN_CHECK, NO_SOURCE, SERVER_ONLY, NO_GOOGLE_HERE, CONSENT_NEEDED }
fun scopesFor(kind: OnboardingSourceKind): List<String>      // FORMS: the two forms scopes; SHEETS: spreadsheets.readonly; others: none
fun checkAbility(source: OnboardingFormSource?, googleSupported: Boolean, granted: Set<String>): CheckAbility
fun shouldAutoCheck(lastCheckAt: Long, now: Long): Boolean   // true when lastCheckAt is 0 or more than 120 000 ms old
sealed interface CheckStatus {
    data object Hidden : CheckStatus                          // no linked form
    data object Running : CheckStatus
    data class Done(val at: Long, val created: Int) : CheckStatus
    data class Failed(val code: String) : CheckStatus
    data object Never : CheckStatus
    data object WaitingForFirstAnswer : CheckStatus          // reception link, nothing received yet
    data object ConsentNeeded : CheckStatus
}
fun checkStatus(source: OnboardingFormSource?, intake: OnboardingIntake?, ability: CheckAbility, running: Boolean): CheckStatus
class OnboardingChecker(private val service: OnboardingService, private val sheets: GoogleSheetsReader, private val forms: GoogleFormsReader) {
    suspend fun check(): ImportResult?       // null when there is nothing to read or the read failed (the failure is recorded)
    suspend fun reimport(): ImportResult?
}

// EventManagerViewModel
val onboardingChecking: StateFlow<Boolean>
val onboardingCheckAbility: StateFlow<CheckAbility>
fun checkOnboardingForm()
fun reimportOnboardingForm(onDone: (ImportResult?) -> Unit)
val settingsPageRequest: StateFlow<SettingsPageId?>
fun requestSettingsPage(page: SettingsPageId)
fun consumeSettingsPageRequest()

// OnboardingScreen.kt: new optional parameter
@Composable fun OnboardingScreen(viewModel: EventManagerViewModel, isPhone: Boolean, modifier: Modifier = Modifier, onOpenFormSettings: (() -> Unit)? = null)
```

- Rules:
  - `checkAbility`: no source is `NO_SOURCE`; `WEBHOOK` is `SERVER_ONLY`; Google unsupported on this device is `NO_GOOGLE_HERE`; a scope of `scopesFor(kind)` missing from `granted` is `CONSENT_NEEDED`; else `CAN_CHECK`.
  - `checkStatus`: `Hidden` without a source; `Running` while running; then, when the intake has a check (`lastCheckAt > 0`): `Failed(code)` for a non-blank code, else `Done`, whoever made the check (another device or the server counts); without any check: `ConsentNeeded` for that ability, `WaitingForFirstAnswer` for `SERVER_ONLY`, else `Never`.
  - `check()`: `GOOGLE_SHEETS` reads the whole tab, `GOOGLE_FORMS` reads from `intake.cursor`; a `Failed` read calls `recordCheckFailure(code)` and returns null; an `Ok` read goes to `importBatch(batch, NEW_ONLY, recordCheck = true)`. `reimport()` reads Forms with an empty cursor and imports with `REIMPORT`.
  - ViewModel: one check at a time (a `Mutex` tried, never queued). A check starts only when the ability is `CAN_CHECK`, the lock is not engaged and the server is reachable. It starts when the service of an admin session has loaded (the admin was opened), from `onOnboardingPageOpened()` when `shouldAutoCheck`, and from `checkOnboardingForm()` always. The checker is rebuilt with the service. Readers use `GoogleUserHttp(createGoogleUserApiAuth(platformContext))`.
  - Board top bar: between the title and the search field (under the title when compact), the status text in `bodySmall`, `onSurfaceVariant`, and a small sync icon button (`Icons.Default.Sync`, content description `onboarding_check_now`) shown only for `CAN_CHECK`, spinning while `Running`. `Failed` uses the `error` colour.
  - Empty board with no linked form, for an organisation admin (`rememberIsOrgAdmin()` already in the file) and a non-null `onOpenFormSettings`: the sentence `onboarding_empty_link` and the button `onboarding_link_form`, next to the existing add button. Both roots pass a lambda that selects `AdminTab.Settings` and calls `requestSettingsPage(SettingsPageId.Onboarding)`; both settings screens open that page when the request is set, then consume it.

Strings (French): `onboarding_check_done` « Formulaire vérifié %1$s » (the argument is the relative time), `onboarding_check_running` « Vérification en cours », `onboarding_check_never` « Formulaire pas encore vérifié », `onboarding_check_waiting` « En attente d'une première réponse », `onboarding_check_consent` « Autorisation Google à donner dans les réglages », `onboarding_check_now` « Vérifier », `onboarding_check_error_access` « Ce compte Google n'a plus accès au formulaire », `onboarding_check_error_not_found` « Le formulaire est introuvable », `onboarding_check_error_api` « L'API Google n'est pas activée dans le projet de l'association », `onboarding_check_error_network` « Vérification impossible, pas de connexion », `onboarding_check_error_other` « La vérification a échoué (%1$s) », `onboarding_empty_link` « Aucune inscription pour le moment. Relie ton formulaire pour les recevoir ici. », `onboarding_link_form` « Relier un formulaire ».

- [ ] **Step 1: Write the failing tests** (`OnboardingCheckTest`, service on `FakeGateway`, readers on `FakeOnboardingHttp`):
  - `aReceptionLinkIsNeverCheckedByADevice`; `aDeviceWithoutGoogleCannotCheck`; `formsNeedBothFormsScopes` (one of the two granted is `CONSENT_NEEDED`); `sheetsNeedTheSheetsScope`.
  - `theAutomaticCheckWaitsTwoMinutes`: `shouldAutoCheck(now - 119_999, now)` false, `now - 120_001` true, `0` true.
  - `aCheckImportsAndMovesTheCursor`; `aSecondCheckCreatesNothing`.
  - `aFailedReadIsRecordedAndCreatesNothing`: a 403 gives `lastErrorCode == "NO_ACCESS"`, the old cursor and no card.
  - `reimportReadsTheWholeForm`: no requested url contains `filter=`.
  - `theStatusShowsTheLastErrorThenTheLastCheckThenNever`; `aCheckMadeByTheServerCountsAsDone`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingCheckTest"`; expected: compilation fails.
- [ ] **Step 3: Implement** `OnboardingCheck.kt`; run the test: pass.
- [ ] **Step 4: Wire the ViewModel, the top bar, the empty state and the settings page request.**
- [ ] **Step 5: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 6: Commit** `Intégration: the form is checked by the device and the board says when`.

---

### Task 8: The settings block « Formulaire »

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingFormSettingsLogic.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/OnboardingFormBlock.kt`, `OnboardingFormDialogs.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/OnboardingSettingsContent.kt` (the block first in `ServiceSettings`, L183; `FieldsHeader` L407 and `FieldRow` L442 show the question)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/platform/SettingsPlatform.kt` and its `.desktop.kt` and `.android.kt` actuals
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt`
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/onboarding/OnboardingFormSettingsLogicTest.kt`

**Interfaces:**
- Consumes: Tasks 3 to 7.
- Produces:

```kotlin
// OnboardingFormSettingsLogic.kt
enum class FormChoice { GOOGLE_FORMS, GOOGLE_SHEETS, WEBHOOK, CSV }
enum class ChoiceBlock { NOT_ADMIN, COMPUTER_ONLY, NEEDS_SERVER }
data class FormChoiceState(val choice: FormChoice, val blocked: ChoiceBlock?)
/** [hookAvailable]: null leaves the reception link out (it arrives in Task 12). */
fun formChoices(canEdit: Boolean, googleSupported: Boolean, hookAvailable: Boolean?): List<FormChoiceState>
/** The question a field is filled from, null for a field filled by hand. */
fun questionOf(field: OnboardingField, source: OnboardingFormSource?): String?

// SettingsPlatform.kt
@Composable expect fun rememberOnboardingCsvPicker(platformContext: PlatformContext, onPicked: (Result<Pair<String, ByteArray>>) -> Unit): () -> Unit   // file name and bytes, at most CSV_MAX_BYTES + 1 read

// EventManagerViewModel
sealed interface LinkOutcome {
    data class Done(val result: ImportResult) : LinkOutcome
    data class Failed(val code: String) : LinkOutcome      // BAD_ADDRESS, PUBLISHED_LINK, CONSENT_REFUSED, NOT_SAVED, or a read or CSV code
}
suspend fun linkOnboardingForm(address: String): LinkOutcome
suspend fun linkOnboardingSheet(address: String): LinkOutcome
suspend fun importOnboardingCsv(bytes: ByteArray): LinkOutcome
suspend fun unlinkOnboardingForm(): Boolean
suspend fun requestOnboardingConsent(): Boolean

// OnboardingFormBlock.kt
@Composable fun OnboardingFormBlock(viewModel: EventManagerViewModel, service: OnboardingService, canEdit: Boolean, enabled: Boolean)
```

- Rules:
  - Linking, for Forms and Sheets: parse the address; ask `requestScopes(scopesFor(kind))` when the ability would be `CONSENT_NEEDED` (`Denied` is `CONSENT_REFUSED`); read everything; `service.linkSource(batch)` (`false` is `NOT_SAVED`); `service.importBatch(batch, NEW_ONLY, recordCheck = true)`.
  - `formChoices`: every choice is `NOT_ADMIN` without `canEdit`; the two Google choices are `COMPUTER_ONLY` when Google is not supported; the reception link is `NEEDS_SERVER` when `hookAvailable == false`, and absent when null.
  - CSV picker: desktop `NativeDesktopFileDialog.pickOpen` with the extensions `csv`, `txt`, `tsv`; Android `ActivityResultContracts.OpenDocument` with `text/*`, `text/csv`, `text/comma-separated-values`, `application/csv`, `application/vnd.ms-excel`.
- The block, following the mockup's Réglages tab, title `onboarding_settings_form`:
  - **No form linked:** one row per choice with a leading icon (`Assignment`, `TableChart`, `UploadFile`), its title and its mockup subtitle. A blocked choice is disabled and its subtitle is replaced by the reason. Without `canEdit` the block ends with `spaces_settings_admin_only`.
  - **A form linked:** a first row with the kind's icon, the form title (the kind's name when the title is blank), the summary line, the pill `onboarding_form_connected` (`PillTone.OK`) and a text button `onboarding_form_change`, which shows the choices again above a text button `onboarding_form_remove`. Then a row `onboarding_form_last_check` whose value is the status of Task 7 followed by the count line, with the button `onboarding_check_now` when the ability is `CAN_CHECK`. Then, for `CONSENT_NEEDED` on a computer, a row `onboarding_form_consent` with the button `onboarding_form_authorise`. Then, for Sheets with `timestamped == false`, a warning row `onboarding_form_no_timestamp`. Then a row `onboarding_form_reimport` with its hint, asking `onboarding_form_reimport_confirm` first and showing `onboarding_form_reimport_done` after. Last, a row `onboarding_form_csv` (the CSV import stays available next to a linked form).
  - **Dialogs:** one for Forms and one for Sheets: a title, one address field, a helper line, the error under the field, a primary button `onboarding_form_link` that shows progress while the link runs. Choosing another form while one is linked asks `onboarding_form_change_confirm` first. The CSV result is a short dialog with `onboarding_form_csv_done` or the error.
  - **Champs:** on wide rows, a first column `onboarding_settings_field_question` shows `questionOf(field, source)`, or `onboarding_settings_field_manual` in `onSurfaceVariant` for a field filled by hand; on compact rows the same text is a small line above the label. The delete button stays on fields with a blank source key only.

Strings (French): `onboarding_settings_form` « Formulaire », `onboarding_form_google_forms` « Google Forms », `onboarding_form_google_forms_hint` « Avec le compte Google connecté », `onboarding_form_google_sheets` « Google Sheets », `onboarding_form_google_sheets_hint` « Une feuille de réponses », `onboarding_form_csv` « Fichier CSV », `onboarding_form_csv_hint` « Import à la main », `onboarding_form_computer_only` « Depuis un ordinateur », `onboarding_form_connected` « Connecté », `onboarding_form_change` « Changer », `onboarding_form_remove` « Retirer le formulaire », `onboarding_form_summary_one` « %1$s, 1 question », `onboarding_form_summary_many` « %1$s, %2$d questions », `onboarding_form_last_check` « Dernière vérification », `onboarding_form_new_none` « aucune nouvelle réponse », `onboarding_form_new_one` « 1 nouvelle réponse », `onboarding_form_new_many` « %1$d nouvelles réponses », `onboarding_form_consent` « Autorise la lecture du formulaire avec ton compte Google », `onboarding_form_authorise` « Autoriser », `onboarding_form_no_timestamp` « Cette feuille n'a pas de colonne d'horodatage. Une ligne corrigée dans la feuille arrivera comme une nouvelle inscription. », `onboarding_form_reimport` « Réimporter les réponses », `onboarding_form_reimport_hint` « Après une correction des champs. Les valeurs corrigées à la main ne changent pas. », `onboarding_form_reimport_confirm` « Relire tout le formulaire et mettre les fiches à jour ? », `onboarding_form_reimport_done` « Fiches mises à jour : %1$d. Ajoutées : %2$d. », `onboarding_form_link` « Relier », `onboarding_form_link_forms_title` « Relier un Google Forms », `onboarding_form_address` « Adresse du formulaire », `onboarding_form_forms_help` « Ouvre ton formulaire en modification et copie l'adresse de la page. », `onboarding_form_link_sheets_title` « Relier une feuille Google Sheets », `onboarding_form_sheet_address` « Adresse de la feuille », `onboarding_form_sheets_help` « La première ligne contient les questions. Ouvre le bon onglet avant de copier l'adresse. », `onboarding_form_error_address` « Cette adresse n'est pas reconnue. », `onboarding_form_error_published` « C'est le lien pour répondre. Il faut l'adresse de la page de modification. », `onboarding_form_error_consent` « L'autorisation Google a été refusée. », `onboarding_form_error_saved` « Le formulaire n'a pas pu être enregistré. », `onboarding_form_change_confirm` « Les fiches déjà reçues restent. Les champs sans question dans le nouveau formulaire deviennent des champs remplis à la main. », `onboarding_form_csv_done` « Personnes ajoutées : %1$d. Déjà présentes : %2$d. », `onboarding_form_csv_too_big` « Ce fichier dépasse 5 Mo. », `onboarding_form_csv_unreadable` « Ce fichier n'est pas un CSV lisible. », `onboarding_form_csv_empty` « Ce fichier ne contient aucune ligne. », `onboarding_settings_field_question` « Question du formulaire », `onboarding_settings_field_manual` « Rempli à la main ». Read errors reuse the `onboarding_check_error_*` keys of Task 7.

- [ ] **Step 1: Write the failing tests** (`OnboardingFormSettingsLogicTest`): `withoutTheRightEveryChoiceIsBlocked`; `onAndroidTheGoogleChoicesAreForAComputer`; `theReceptionLinkIsAbsentUntilItExists` (`hookAvailable = null` gives three choices, in the order Forms, Sheets, CSV); `theReceptionLinkNeedsTheServer` (`false` gives four, the third `NEEDS_SERVER`); `aFieldShowsItsQuestion` and `aManualFieldShowsNone`.
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.OnboardingFormSettingsLogicTest"`; fails to compile. Implement the logic; pass.
- [ ] **Step 3: Build the block, the dialogs, the picker actuals and the ViewModel functions.** Open the mockup next to the running page and match spacing, icons and the order of rows.
- [ ] **Step 4: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*"`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 5: Check by hand, in the isolated test session** (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`, test Firebase project): import a CSV, see the cards arrive unseen on top of the arrival column, import it again and see nobody added; the block in light and dark next to the mockup.
- [ ] **Step 6: Commit** `Intégration: settings block to link a form and import a CSV`. **Part 2a ends here: the branch can be merged and released without Part 2b.**

---

# Part 2b: the server side

### Task 9: The import core on the server

**Files:**
- Create: `webform/functions/src/onboarding.ts`
- Modify: `webform/functions/src/index.ts` (re-exports)
- Modify: `webform/functions/lib/index.js` and its copy under `shared/src/commonMain/composeResources/files/webform/functions/lib/` (built)
- Test: `webform/functions/test/onboarding.test.mjs` (pure, reads `onboarding-cases.json`), `firebase/tests/functions/onboarding-import.test.mjs` (emulator, modelled on `photobooth.test.mjs` there)

**Interfaces:**
- Consumes: `sha256`, `kotlinTrim`, `stringOf`, `boolOf` of `common.ts`; the vectors of Tasks 1 and 2.
- Produces:

```ts
export const ONBOARDING_LIMITS = { FIELDS: 60, TEXT: 2000, QUESTION_LABEL: 200 } as const;
export type OnboardingKind = "GOOGLE_FORMS" | "GOOGLE_SHEETS" | "WEBHOOK";
export interface OnboardingQuestion { key: string; label: string }
export interface RawResponse { responseId: string; receivedAt: number; answers: Array<[string, string]> }
export interface ImportBatch { kind: OnboardingKind; sourceId: string; title: string; questions: OnboardingQuestion[]; responses: RawResponse[]; cursor: string; timestamped: boolean }
export interface FieldDoc { id: string; active: boolean; sourceKey: string }

export function responseDocId(kind: string, sourceId: string, responseId: string): string;
export function questionFieldId(key: string): string;
export function isTimestamp(text: string): boolean;
export function rowHash(cells: readonly string[]): string;
export function tableResponseIds(rows: ReadonlyArray<readonly string[]>): string[];
export function cleanValue(text: string): string;                                  // Kotlin cleanText
export function answersToFields(answers: ReadonlyArray<[string, string]>, fields: readonly FieldDoc[]): Record<string, string>;
export function personDoc(batch: ImportBatch, response: RawResponse, fields: readonly FieldDoc[], arrivalColumnId: string, index: number, now: number): Record<string, unknown>;
export function tableBatch(kind: OnboardingKind, sourceId: string, title: string, rows: string[][], now: number): ImportBatch | null;
export function parseSheetMeta(body: unknown, gid: number): { title: string; tab: string } | null;
export function parseSheetValues(body: unknown): string[][] | null;
export function parseFormsForm(body: unknown): { title: string; questions: OnboardingQuestion[] } | null;
export function parseFormsResponses(body: unknown): { responses: RawResponse[]; nextPageToken: string } | null;
/** Sheets: only the rows after the cursor when the row it names is still in place; everything otherwise. */
export function responsesAfterCursor(batch: ImportBatch, cursor: string): RawResponse[];
export function cursorAfter(batch: ImportBatch, processed: readonly RawResponse[], previous: string): string;
export interface ImportOutcome { created: number; existing: number; failed: number; code: string }   // code "" or NO_BOARD
export async function importResponses(db: Firestore, orgId: string, batch: ImportBatch, responses: readonly RawResponse[], now: number): Promise<ImportOutcome>;
```

- Rules: every pure function behaves as its Kotlin namesake of Tasks 1, 2, 4, 5 and 6 (timestamps without a zone are read as UTC; same regular expression, same trimming through `kotlinTrim`, same header rules, same Forms and Sheets JSON paths). `personDoc` uses `order = -now / 1000 - index * 0.001` (decision 6, no column minimum on the server). `importResponses` reads `onboardingConfig/board` (absent, or without `arrivalColumnId`: nothing is written, `code = "NO_BOARD"`) and `onboardingConfig/fields` (absent: no field), then calls `create()` for each response oldest first: gRPC code 6 (already exists) counts as `existing`, any other error as `failed`. It never reads a card. It logs nothing itself.

- [ ] **Step 1: Write the failing tests.**
  - `onboarding.test.mjs`: one test per array of `onboarding-cases.json` (`docIds`, `rowHashes`, `fieldIds`, `timestamps`, `people` through `personDoc`); `two rows with the same timestamp get distinct ids`; `one odd row does not change the other ids`; `an answer without a field is kept under its question id`; `an inactive field receives nothing`; `a sheet body becomes a batch without its timestamp column`; `a forms body gives questions for items and grids`; `forms answers are joined per question`; `rows after the cursor are the only ones returned when its row is in place` (cursor `2:t2` over rows `t1,t2,t3` gives `t3`); `a cursor whose row moved returns every row`; `the cursor after a partial run names the last processed row`; `garbage bodies give null`.
  - `onboarding-import.test.mjs` (emulator): `a response is created once over two runs` (second outcome `existing = 1`); `a tombstone is never replaced`; `without a board nothing is written`; `the created document passes the app's shape` (keys `schema`, `status`, `columnId`, `createdAt`, `seen === false`).
- [ ] **Step 2: Run** `npm run build` then `npm test` in `webform/functions`; expected: the new tests fail on missing exports.
- [ ] **Step 3: Implement** `onboarding.ts` and the re-exports.
- [ ] **Step 4: Run** `npm run typecheck`, `npm run build`, `npm test` in `webform/functions`; then `npm run test:functions` in `firebase/tests` (`npm ci` first if `node_modules` is missing); expected: pass.
- [ ] **Step 5: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.*"` so the copy is refreshed and its tests pass; restore the dylibs.
- [ ] **Step 6: Commit** `Intégration: server import core, same identifiers as the app`, with both copies of `lib/index.js`.

---

### Task 10: The scheduled check

**Files:**
- Create: `webform/functions/src/onboardingCheck.ts`
- Modify: `webform/functions/src/index.ts` (export `onboardingCheck`, re-exports, header comment)
- Modify: both copies of `lib/index.js` (built)
- Modify: `firebase/tests/rules/onboarding.test.mjs` (one test, no rules change)
- Test: `webform/functions/test/onboarding-check.test.mjs` (fake `fetch`), `firebase/tests/functions/onboarding-check.test.mjs` (emulator and fake `fetch`)

**Interfaces:**
- Consumes: Task 9; `institutionSetting`, `boolOf` of `common.ts`; the `DelegationDeps` pattern of `workspace.ts`.
- Produces:

```ts
export interface GoogleDeps { fetch: typeof fetch; now: () => number; timeoutMs?: number }
export const ONBOARDING_SCOPES: { sheets: string[]; forms: string[] };
/** The account the functions run as, from the metadata server; cached. */
export async function runtimeAccount(deps: GoogleDeps): Promise<string>;
export async function scopedToken(scopes: readonly string[], mode: "metadata" | "signed", deps: GoogleDeps): Promise<string>;
/** GET with a token for [scopes]; switches to the signed token once when Google says the scope is insufficient, and remembers it. */
export async function googleGet(url: string, scopes: readonly string[], deps: GoogleDeps): Promise<{ status: number; body: unknown }>;
export function googleErrorCode(status: number, body: unknown): string;     // the same codes as the app
export function archiveCutoff(now: number, months: number): number | null;  // months of 30 days, null for 0 or less
export interface CheckOutcome { orgId: string; checked: boolean; created: number; purged: number; code: string }
export async function checkOrganisation(db: Firestore, orgId: string, now: number, deps: GoogleDeps): Promise<CheckOutcome>;
export async function runOnboardingCheck(db: Firestore, now: number, deps: GoogleDeps): Promise<{ orgs: number; created: number; purged: number; errors: number }>;
```

- Rules:
  - Tokens. `metadata`: GET `http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token?scopes={comma separated}` with `Metadata-Flavor: Google`. `signed`: a metadata token without scopes, then `iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/{runtimeAccount}:signJwt` with the claims `iss` = the account, `scope` = the scopes joined by a space, `aud` = `https://oauth2.googleapis.com/token`, `iat`, `exp = iat + 3600` (no `sub`), then the `jwt-bearer` exchange, as `delegatedToken` does. Tokens are cached per mode and scope list until 60 seconds before expiry. Failures throw an error whose code is `TOKEN_METADATA_{status}`, `TOKEN_SIGN_{status}` or `TOKEN_EXCHANGE_{status}`; that code is what lands in `intake.lastErrorCode`.
  - `googleGet` starts in `metadata` mode. A `401`, or a `403` whose body contains `ACCESS_TOKEN_SCOPE_INSUFFICIENT` or `insufficient authentication scopes`, makes it retry once in `signed` mode and keep that mode for the life of the instance.
  - `checkOrganisation`, each step in its own `try`, a failing step never stopping the next:
    1. `institutionSettings/space_onboarding_enabled` not true: return `checked = false` and write nothing.
    2. Write `onboardingConfig/server` (merge): `{ schema: 1, lastModified: now, runAt: now, account: runtimeAccount, hook: true }`.
    3. Archives: months from `institutionSettings/onboarding_archive_months` (unset is `12`, `0` or unreadable is never). Query `onboardingPeople` where `status == "ARCHIVED"`, keep those with `archivedAt` between 1 and the cutoff, at most 200: a `MANUAL` one is deleted, any other is replaced (no merge) by `{ schema, status: "DELETED", source, lastModified }`.
    4. `onboarding_server_check` true and `onboardingConfig/source` of kind `GOOGLE_SHEETS` or `GOOGLE_FORMS`: read the source with `googleGet` (Sheets: the two calls of Task 5; Forms: the form, then the responses from the stored cursor minus 10 minutes, 20 pages at most), build the batch, take `responsesAfterCursor(batch, intake.cursor)` cut to 300, `importResponses`, then merge into `onboardingConfig/intake`: `lastCheckAt`, `lastCheckBy: "SERVER"`, `lastCheckCount`, `lastErrorCode`, and `cursor = cursorAfter(…)` only when nothing failed. A failed read writes the code and keeps the cursor.
  - `runOnboardingCheck` goes through `db.collection("orgs").listDocuments()` one after the other under one deadline of 240 seconds, and logs per organisation `{ orgId, checked, created, purged, code }`: ids, counts and codes only.
  - `index.ts`: `export const onboardingCheck = onSchedule({ schedule: "every 15 minutes", region: REGION, timeoutSeconds: 300, retryCount: 0 }, …)` with `{ fetch, now: Date.now }`.

- [ ] **Step 1: Write the failing tests.**
  - `onboarding-check.test.mjs`: `the metadata server is asked with the scopes`; `an insufficient scope switches to the signed token and stays there` (the third call goes straight to the signed token); `the signed token is asked for the runtime account without a subject`; `a metadata failure carries its status and no text`; `error codes match the app's` (0, 401, 403, 403 with `SERVICE_DISABLED`, 404, 500); `the archive cutoff is months of thirty days`.
  - `onboarding-check.test.mjs` in `firebase/tests/functions`: `an organisation without the space is left untouched`; `the server says it is there even when the check is off` (the `server` document holds `account` and `hook`); `a shared sheet is imported once over two runs and the cursor moves`; `only the rows after the cursor are created on the second run` (a fake `fetch` adds one row; the outcome is `created = 1`, `existing = 0`); `a refused sheet records NO_ACCESS and keeps the cursor`; `an old archive of a form leaves a tombstone, a manual one is deleted, a recent one stays`; `never means never` (months `0`).
  - In `firebase/tests/rules/onboarding.test.mjs`: `aMemberReadsTheServerNoteButCannotWriteIt` (`mem` gets `onboardingConfig/server` and fails to set it; `door1` fails to get it).
- [ ] **Step 2: Run** `npm run build` and `npm test` in `webform/functions`; expected: fail on missing exports.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `npm run typecheck`, `npm run build`, `npm test`; then in `firebase/tests`: `npm run test:functions` and `npm run test:rules`; expected: pass.
- [ ] **Step 5: Refresh the copy** with `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.*"`; restore the dylibs.
- [ ] **Step 6: Commit** `Intégration: the server checks the form every 15 minutes and removes old archives`.

---

### Task 11: The reception link

**Files:**
- Create: `webform/functions/src/onboardingHook.ts`
- Modify: `webform/functions/src/index.ts` (export `onboardingHook`, re-exports; the header comment no longer says "no HTTP endpoint")
- Modify: both copies of `lib/index.js` (built)
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/setup/SiteWorkspace.kt`, `SetupRunner.kt` (the two `workspace.prepare` calls, L664 and L732)
- Test: `webform/functions/test/onboarding-hook.test.mjs`, `firebase/tests/functions/onboarding-hook.test.mjs`, `shared/src/desktopTest/kotlin/com/eventmanager/app/setup/SiteWorkspaceTest.kt`

**Interfaces:**
- Consumes: Task 9 (`ImportBatch`, `importResponses`, `responseDocId`, `sha256`).
- Produces:

```ts
export const HOOK_MAX_BYTES = 65536;
export const HOOK_PER_HOUR = 60;
export function parseHookPath(path: string): { orgId: string; token: string } | null;        // /h/{orgId}/{token}; org [A-Za-z0-9_-]{1,64}, token [A-Za-z0-9]{32}
export function tokenMatches(given: string, stored: unknown): boolean;                        // constant time, on SHA-256 digests
export function parseMultipart(raw: Buffer, contentType: string): Record<string, string> | null;   // text parts only
export interface HookSubmission { format: "tally" | "typeform" | "jotform" | "flat"; responseId: string; receivedAt: number; questions: OnboardingQuestion[]; answers: Array<[string, string]> }
export function parseHookBody(raw: Buffer, contentType: string): HookSubmission | null;
export async function takeHookSlot(db: Firestore, orgId: string, now: number): Promise<boolean>;
export interface HookRequest { method: string; path: string; contentType: string; rawBody: Buffer }
export async function handleHook(db: Firestore, req: HookRequest, now: number): Promise<{ status: number; body: string }>;
```

```kotlin
// SiteWorkspace
suspend fun prepare(projectId: String, withStorage: Boolean, hookRegion: String? = null): File
```

- Rules:
  - Bodies: `application/json`, `application/x-www-form-urlencoded` and `multipart/form-data` (text parts; a part with a `filename` is ignored). A form body with a field `rawRequest` holding JSON (Jotform) uses that JSON for the answers.
  - Formats, tried in this order:
    - **Tally**: `data.fields` is an array. `responseId = data.responseId`, `receivedAt` from `data.createdAt`. Per field: key `key`, label `label`; a value that is an array of option ids is turned into the matching `options[].text`, joined with `", "`; other arrays are joined; objects are flattened as below.
    - **Typeform**: `form_response` is an object. `responseId = form_response.token`, `receivedAt` from `submitted_at`. Per answer: key `field.ref`, else `field.id`; value from `text`, `email`, `phone_number`, `number`, `boolean`, `date`, `url`, `file_url`, `choice.label`, `choices.labels` joined. Labels from `definition.fields[]` (`title`, matched by `id` or `ref`).
    - **Jotform**: a `submissionID` is present. `responseId = submissionID`. Answers are the entries of `rawRequest` when present, else the other fields, without `submissionID`, `formID`, `ip`, `rawRequest`, `pretty`, `webhookURL`, `username`, `type` and any key starting with `event` or `slug`.
    - **Flat**: any other JSON object or form body. `responseId` = SHA-256 of the raw body. Each property is a question whose key and label are its name.
    - A scalar is its text; an array is its items joined with `", "`; an object is its scalar leaves joined with a space; blank values give no answer. At most 60 questions, labels cut to 200, values cleaned. No answer at all is `null`.
  - `handleHook`, in this order: a method other than `POST` is `405`; an unparsable path is `404`; a raw body over `HOOK_MAX_BYTES` is `413`; `space_onboarding_enabled` not true, no `onboardingPrivate/webhook`, a token that does not match, or a source that is not of kind `WEBHOOK` are all the same `404` with the same body; `takeHookSlot` false is `429`; an unreadable body is `400`; then the import. `200` with `{"ok":true}` whether the card was created or already existed; `500` when the write failed, so the sender tries again. Every answer carries `Cache-Control: no-store`.
  - `takeHookSlot`: a transaction on `onboardingPrivate/hookRate` `{ hour, count }`, `hour = floor(now / 3_600_000)`; a new hour starts at 1; above `HOOK_PER_HOUR` it returns false without writing. Counted after the token, so a wrong token costs one read and no write.
  - Import: a batch of kind `WEBHOOK`, `sourceId = "hook"`, one response, through `importResponses`. In one transaction on `onboardingConfig/source`, the questions not known yet are appended to `questions` (60 at most). `onboardingConfig/intake` is merged with `lastCheckAt`, `lastCheckBy: "SERVER"`, `lastCheckCount` (1 or 0) and an empty code; the cursor is left alone.
  - Log per call: `{ orgId, status, format, code }` only.
  - `index.ts`: `export const onboardingHook = onRequest({ region: REGION, invoker: "public", cors: false, maxInstances: 3, timeoutSeconds: 30 }, …)`, passing `req.method`, `req.path`, the `content-type` header and `req.rawBody`.
  - `SiteWorkspace.prepare`: with a non-null `hookRegion`, the written `firebase.json` gets, first in `hosting.rewrites`, `{ "source": "/h/**", "function": { "functionId": "onboardingHook", "region": hookRegion } }`; with null, no such rewrite. `SetupRunner` passes the functions region it already computes when the deploy target contains `functions` or the server step is done, null otherwise. `webform/firebase.json` and `SERVER_FUNCTIONS` are not changed.

- [ ] **Step 1: Write the failing tests.**
  - `onboarding-hook.test.mjs` (pure): `the path gives organisation and token` and `anything else is refused` (`/h/org`, `/h/org/short`, `/x/org/{token}`, a token with `-`); `a token matches only itself`; `a multipart body gives its text fields and skips files`; `a tally body gives labels, values and option texts`; `a typeform body takes labels from its definition`; `a jotform body uses rawRequest and drops the technical fields`; `a flat json object is its own questions`; `a form encoded body is read like a flat object`; `without an identifier the id is the hash of the body`; `sixty one questions keep sixty`; `an empty object is refused`.
  - `onboarding-hook.test.mjs` in `firebase/tests/functions` (emulator, calling `handleHook`): `a good call creates one card and answers 200`; `the same call twice makes one card and still answers 200`; `a wrong token, an unknown organisation and a disabled space all answer the same 404`; `a get answers 405`; `a body over 64 KB answers 413`; `the sixty first call of the hour answers 429 and the next hour starts again`; `new questions are added to the source once`; `a linked google form closes the link` (source of kind `GOOGLE_FORMS` gives `404`).
  - `SiteWorkspaceTest`: `theReceptionRewriteIsThereOnlyWithTheServer`: `prepare(…, hookRegion = "europe-west6")` writes the rewrite first, with that region; `prepare(…)` without it writes no `/h/**` rewrite; the other rewrites are unchanged in both.
- [ ] **Step 2: Run** `npm run build` and `npm test` in `webform/functions`, and `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.SiteWorkspaceTest"`; expected: fail.
- [ ] **Step 3: Implement** the function, the export, `SiteWorkspace` and the two `SetupRunner` calls.
- [ ] **Step 4: Run** `npm run typecheck`, `npm run build`, `npm test`; `npm run test:functions` in `firebase/tests`; `./gradlew :shared:desktopTest --tests "com.eventmanager.app.setup.*"`; expected: pass. Restore the dylibs.
- [ ] **Step 5: Commit** `Intégration: reception link for Tally, Typeform, Jotform and websites`.

---

### Task 12: The server in the settings

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/InstitutionSettings.kt`, `SettingsManager.kt` (the key, as `space_onboarding_enabled` is wired: L270, L578, L1609, L1826)
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/onboarding/OnboardingService.kt`, `OnboardingFormSettingsLogic.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/OnboardingFormBlock.kt`, `OnboardingFormDialogs.kt`
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/viewmodel/EventManagerViewModel.kt`
- Modify: the 7 Compose `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/sync/SettingsManagerSpacesTest.kt`, `onboarding/OnboardingFormSettingsLogicTest.kt`, `onboarding/OnboardingImportTest.kt`

**Interfaces:**
- Consumes: `server`, `source`, `intake` flows, `linkSource` (Task 3); `formChoices` (Task 8); `guestFormSiteOrigin()` of the ViewModel; what Tasks 10 and 11 write.
- Produces:

```kotlin
// InstitutionSettingsKeys / SettingsManager
const val ONBOARDING_SERVER_CHECK = "onboarding_server_check"
fun isOnboardingServerCheckEnabled(): Boolean; fun setOnboardingServerCheckEnabled(enabled: Boolean)

// OnboardingFormSettingsLogic.kt
fun newHookToken(random: java.security.SecureRandom = java.security.SecureRandom()): String   // 32 characters of A-Z a-z 0-9
fun hookAddress(siteOrigin: String, orgId: String, token: String): String                     // "{origin without trailing slash}/h/{orgId}/{token}"
fun hookAvailable(server: OnboardingServerInfo?, siteOrigin: String, now: Long): Boolean       // server alive, its hook flag, a non-blank origin

// OnboardingService
/** Stores a new token and links the reception link, keeping the questions already received. Null when refused. */
suspend fun createWebhook(token: String): Boolean
suspend fun webhookToken(): String?                 // read from the server; null when absent or refused
/** Adds a field for every question of the linked form that has none. Never detaches. */
suspend fun syncFieldsWithSource(): Boolean

// EventManagerViewModel
val onboardingServerCheck: StateFlow<Boolean>
fun setOnboardingServerCheck(enabled: Boolean)
suspend fun createOnboardingHook(): String?         // the address, null when it could not be created
suspend fun onboardingHookAddress(): String?
```

- Rules:
  - `createWebhook`: writes `onboardingPrivate/webhook` `{ schema, lastModified, token, createdAt }` (`merge = false`), then `linkSource` with a batch of kind `WEBHOOK`, `sourceId = "hook"`, a blank title and the questions of the current source when it is already a reception link (so « Nouveau lien » keeps fields and questions). When the token cannot be written, nothing else is.
  - `syncFieldsWithSource`: `fieldsForSource(fields.value, source.questions, detachMissing = false)`, saved only when it differs. The settings page calls it for an organisation admin whenever the source's questions change (a `LaunchedEffect` on the question keys).
  - The block gains, for an organisation admin:
    - the fourth choice (icon `Link`, `onboarding_form_hook`, `onboarding_form_hook_hint`), blocked with `onboarding_form_needs_server` while `hookAvailable` is false;
    - for a linked reception link: the address in a read-only field with a copy button, the line `onboarding_form_hook_test` while the source has no question, and the button `onboarding_form_hook_new` asking `onboarding_form_hook_new_confirm` first. The last-check row reads `onboarding_form_last_received`;
    - for a linked Google Forms or Sheets: a switch `onboarding_form_server_check` with the hint `onboarding_form_server_check_hint`, disabled with `onboarding_form_needs_server` while `serverAlive` is false. When it is on: a row with the server account, a copy button and the line `onboarding_form_share_forms` or `onboarding_form_share_sheets`; and, when the last check is the server's and its code is `NO_ACCESS`, the line `onboarding_form_server_no_access` in the `error` colour.
  - On Android the reception link and the switch work like on a computer: neither needs Google on the device.

Strings (French): `onboarding_form_hook` « Lien de réception », `onboarding_form_hook_hint` « Tally, Typeform, Jotform, site web », `onboarding_form_needs_server` « Disponible quand le site est publié avec son serveur », `onboarding_form_hook_address` « Adresse à coller dans ton formulaire », `onboarding_form_hook_test` « Envoie une réponse de test depuis ton formulaire. Ses questions apparaîtront dans les champs. », `onboarding_form_hook_new` « Nouveau lien », `onboarding_form_hook_new_confirm` « L'ancien lien ne marchera plus. Il faudra coller le nouveau dans ton formulaire. », `onboarding_form_last_received` « Dernière réponse reçue », `onboarding_form_server_check` « Vérifier aussi depuis le serveur », `onboarding_form_server_check_hint` « Toutes les 15 minutes, même quand aucun appareil n'est ouvert », `onboarding_form_server_account` « Compte du serveur », `onboarding_form_share_forms` « Ajoute cette adresse comme collaborateur du formulaire. », `onboarding_form_share_sheets` « Partage la feuille avec cette adresse, en lecture. », `onboarding_form_server_no_access` « Le serveur n'a pas accès. Vérifie le partage. », `onboarding_copied` « Copié ».

- [ ] **Step 1: Write the failing tests.**
  - `SettingsManagerSpacesTest`: for `onboarding_server_check`, the assertions already made for `space_onboarding_enabled` (default `false`, in `ALL`, in `FIREBASE_ONLY_KEYS`, round trip through `rowValue` and `applyInstitutionSettingFromRemote`).
  - `OnboardingFormSettingsLogicTest`: `aTokenIsThirtyTwoLettersAndDigits` (and two tokens differ); `theAddressIsSiteOrgToken` (`https://x.web.app/` gives `https://x.web.app/h/org1/{token}`); `theLinkNeedsALiveServerAndASite` (a stale server, a blank origin and `hook = false` each give false).
  - `OnboardingImportTest`: `creatingTheLinkStoresATokenAndLinksIt`; `aNewLinkKeepsTheQuestions`; `newQuestionsBecomeFieldsWithoutDetachingTheOthers`; `aRefusedTokenLinksNothing` (`onboardingPrivate/webhook` in `deniedPaths`).
- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.onboarding.*" --tests "com.eventmanager.app.data.sync.SettingsManagerSpacesTest"`; expected: compilation fails.
- [ ] **Step 3: Implement** the key, the logic, the service functions and the ViewModel functions; run the tests: pass.
- [ ] **Step 4: Extend the block** as described, next to the mockup.
- [ ] **Step 5: Run** `python3 scripts/check-i18n.py`, `./gradlew :shared:compileDebugKotlinAndroid`, `./gradlew :desktopApp:compileKotlinJvm`. Restore the dylibs.
- [ ] **Step 6: Commit** `Intégration: reception link and server check in the settings`.

---

### Task 13: Whole-feature verification

**Files:** none, unless a check fails.

- [ ] **Step 1:** `./gradlew :shared:desktopTest` (whole suite): all pass except the test already failing on `main` (`FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode…`). Restore the dylibs.
- [ ] **Step 2:** in `webform/functions`: `npm run typecheck`, `npm run build`, `npm test`. In `firebase/tests`: `npm test` (rules, functions, site). `/usr/bin/git status` shows no difference between `webform/functions/lib/index.js` and its copy after one Gradle compile.
- [ ] **Step 3:** `python3 scripts/check-i18n.py`: pass. Search the new French strings for an em dash and for "vous": none.
- [ ] **Step 4:** search the new Kotlin and TypeScript for log calls (`println`, `AppLogger`, `logger.`): none prints an answer, a label, a name, an address or a token.
- [ ] **Step 5: Desktop, isolated test session** (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`), light and dark, next to the mockup: the block « Formulaire » unlinked and linked; a CSV import, twice; the question column of « Champs »; the status line and its button on the board; the empty board's button opens the settings page; with a `member` account the block is disabled with its line; with the network cut the actions are disabled.
- [ ] **Step 6: Android** (debug build on a tablet or the emulator, and a phone-sized emulator): the Google choices say « Depuis un ordinateur », the CSV import works, the status line fits on a phone.
- [ ] **Step 7:** Report what was checked and what could not be (everything that needs a real Google account or a deployed server is the owner's, below), with screenshots of the block in both themes.

---

## Putting Part 2 online (for the owner, nothing here is done by an implementer)

1. **Rules:** nothing to publish, version 26 stays.
2. **Google Cloud project of each association that links Google Forms or Sheets:** enable the Google Forms API and the Google Sheets API; add `forms.body.readonly`, `forms.responses.readonly` and `spreadsheets.readonly` to the OAuth consent screen. Without it the link fails with « L'API Google n'est pas activée… » or a refused consent.
3. **App:** an optional update. An old device keeps showing the board and simply never checks the form.
4. **First real trial, on a computer:** link a test Google Form by its editing address, answer it, press « Vérifier », correct a field then « Réimporter »; do the same with its response sheet; import a CSV exported by Excel.
5. **Server (Part 2b):** republish the site with its server from the app's assistant (it now adds the `/h/**` rewrite), or by hand with `firebase deploy --only hosting,functions` after adding to `firebase.json` the rewrite `{ "source": "/h/**", "function": { "functionId": "onboardingHook", "region": "<region>" } }`. Two functions are new: `onboardingCheck` (every 15 minutes) and `onboardingHook` (public HTTP).
6. **Token trial (plan decision 8):** turn on « Vérifier aussi depuis le serveur », share a sheet with the account shown, wait for one run and read the function's log. `code: ""` means it works. `TOKEN_SIGN_403` means the signed path is needed and not allowed yet: enable the IAM Service Account Credentials API and give the functions' runtime account the role Service Account Token Creator on itself.
7. **Public function:** if the organisation's Google Cloud policy forbids public functions, the deploy of `onboardingHook` fails alone; the reception link then answers 404 and the association uses Google Sheets. To check on one such project: whether the assistant's server step still ends green (plan decision 11).
8. **Reception link trial:** create the link in the settings, paste it in a Tally form, a Typeform and a Jotform, send one test answer each, see the questions appear in « Champs » and the card on the board; send the same Jotform twice and see one card.
9. **Sharing:** for the server check, each association adds the server account as collaborator of its form, or as reader of its sheet.
