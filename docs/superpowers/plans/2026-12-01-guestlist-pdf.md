# Créateur de PDF Guestlist : plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Depuis le Dashboard admin, générer une guestlist PDF (soirée ou période) sur desktop et Android.

**Architecture:** Le code commun calcule la liste (règles), puis la met en page en primitives de dessin (texte, trait, rectangle, polyligne) en points PDF. Chaque plateforme fournit un moteur fin qui mesure le texte et dessine ces primitives (OpenPDF sur desktop, `android.graphics.pdf.PdfDocument` sur Android). Un écran Compose commun porte les réglages.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, kotlinx.serialization, OpenPDF 1.3.30 (desktop), `PdfDocument` (Android), kotlin.test sur `desktopTest`.

**Spec:** `docs/superpowers/specs/2026-12-01-guestlist-pdf-design.md`. Maquette : https://claude.ai/artifact/7ujbTcvAX1cL1qki1MwRLU

## Global Constraints

- Lecture seule : aucune écriture Room, Firebase ou Google Sheets.
- Fuseau `Europe/Zurich`, décalage de jour `SettingsManager.getDateChangeOffsetHours()`.
- Pas de téléphone, d'e-mail, de QR ni de mention de marque dans le PDF. Pied de page : « {n} / {total} » seulement.
- Textes d'interface et du PDF : pas de tiret cadratin, pas de tournure artificielle, pas de sous-titre qui répète le titre. 7 langues : `values`, `values-fr`, `values-es`, `values-hi`, `values-la`, `values-zh-rCN`, `values-zh-rTW`.
- Réglages et personnes hors NoctuList : stockage local à l'appareil, jamais synchronisé.
- Défauts : fond topographie activé, PDF sombre désactivé, cases à cocher désactivées, accès partiels inclus, regroupement A-Z, densité aérée, 5 lignes vides.
- Build : `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` devant chaque commande Gradle. Ne jamais lancer `./gradlew --stop`. Une erreur « IR lowering » se règle en relançant la tâche. Git : `/usr/bin/git`.
- Commits sans ligne `Co-Authored-By` ni mention de Claude.
- Travailler dans un worktree dédié (branche `feature/guestlist-pdf`), pas sur `main`.

## Review Focus

1. **Langue sans glyphes Nunito (hindi, chinois).** Nunito ne couvre ni le devanagari ni le chinois. Attendu : si un libellé du PDF ne peut pas être affiché par la police, tous les libellés du PDF passent en anglais ; aucun carré vide dans les en-têtes. Test en tâche 4.
2. **Liste vide.** Aucun profil ne correspond. Attendu : le bouton « Générer » reste actif et produit une page avec l'en-tête et « 0 personnes », sans plantage. Test en tâche 2.
3. **Longue période.** Un an avec plusieurs centaines de bénévoles, soit un calcul par bénévole et par soirée. Attendu : calcul hors du fil principal, interface réactive, indicateur de chargement. Test de volume en tâche 1, exigence en tâche 7.
4. **Dates inversées.** Fin avant début. Attendu : les deux dates sont échangées, pas de liste vide silencieuse. Test en tâche 1.
5. **Réglages enregistrés illisibles.** JSON corrompu ou d'une version plus ancienne. Attendu : retour aux défauts, sans plantage, personnes hors NoctuList conservées si lisibles. Test en tâche 6.

---

## Fichiers

Racine commune : `shared/src/commonMain/kotlin/com/eventmanager/app/`.

| Fichier | Rôle |
|---|---|
| `data/guestlist/GuestListPdfModels.kt` | Types : sélection, entrée, validité, personne hors NoctuList, totaux. |
| `data/guestlist/GuestListPdfBuilder.kt` | Règles du § 6 de la spec. |
| `data/guestlist/GuestListPdfPrefs.kt` | Réglages mémorisés et leur codec JSON. |
| `utils/guestlistpdf/PdfOps.kt` | Primitives de dessin, page, mesure du texte, palette. |
| `utils/guestlistpdf/GuestListPdfLayout.kt` | Mise en page et pagination. |
| `utils/guestlistpdf/GuestListPdfTopo.kt` | Lignes de niveau vectorielles. |
| `utils/guestlistpdf/GuestListPdfEngine.kt` | `expect class` du moteur + chargement des polices. |
| `desktopMain/.../utils/guestlistpdf/GuestListPdfEngine.desktop.kt` | Moteur OpenPDF. |
| `androidMain/.../utils/guestlistpdf/GuestListPdfEngine.android.kt` | Moteur `PdfDocument`. |
| `ui/components/GuestListPdfEntryCard.kt` | Carte du Dashboard. |
| `ui/components/GuestListPdfReadyDialog.kt` | Dialogue ouvrir, partager, enregistrer. |
| `ui/screens/GuestListPdfScreen.kt` | Écran de réglages. |
| Tests | `shared/src/desktopTest/kotlin/com/eventmanager/app/data/guestlist/` et `.../utils/guestlistpdf/`. |

---

### Task 1 : Règles de la liste

**Files:**
- Create: `data/guestlist/GuestListPdfModels.kt`, `data/guestlist/GuestListPdfBuilder.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/data/guestlist/GuestListPdfBuilderTest.kt`

**Interfaces:**
- Consumes: `BenefitCalculator.calculateVolunteerBenefitStatusFromVolunteerJobs(volunteer, volunteerJobs, jobTypeConfigs, currentTime, offsetHours)`, `GuestListOccupancy.friendInvitesFromBenefit`, `DateTimeUtils.getEndOfDayWithOffset(timestamp, offsetHours): Calendar`, `Guest.temporaryAccessIdSet()`, `VenueAccessCatalog.resolve(catalog, ids)`.
- Produces:

```kotlin
enum class GuestListEntryKind { VOLUNTEER, PERMANENT_GUEST, TEMPORARY_GUEST, EXTERNAL }

sealed interface GuestListValidity {
    data object Full : GuestListValidity
    /** Jours d'accès dans la période, triés ; jamais tous les jours. */
    data class Days(val days: List<LocalDate>) : GuestListValidity
    data class UniqueEntries(val remaining: Int) : GuestListValidity
}

data class GuestListEntry(
    val id: String,            // "v:<volunteer.id>", "g:<guest.nanoId>", "x:<external.id>"
    val name: String,          // "$name $lastNameAbbreviation".trim()
    val kind: GuestListEntryKind,
    val typeLabel: String,     // nom de liste (temporaire) ou type saisi (externe), sinon ""
    val plusOnes: Int,
    val validity: GuestListValidity,
    val remark: String,
    val countsAsVolunteer: Boolean,   // VOLUNTEER, ou EXTERNAL de type VOLUNTEER
)

enum class GuestListExternalType { GUEST, VOLUNTEER, CUSTOM }

@Serializable data class GuestListExternalPerson(
    val id: String, val name: String, val plusOnes: Int = 0,
    val type: GuestListExternalType = GuestListExternalType.GUEST,
    val customType: String = "", val remark: String = "", val included: Boolean = true,
)

data class GuestListSelection(
    val startDay: LocalDate, val endDay: LocalDate,
    val venueName: String?,                 // null = tous les lieux
    val includeTemporary: Boolean, val includePermanent: Boolean, val includeVolunteers: Boolean,
    val ranks: Set<VolunteerRank>,          // ETOILE n'y figure jamais : il est traité comme NOVA
    val includeUniqueEntries: Boolean, val includePartial: Boolean,
    val externals: List<GuestListExternalPerson>,
    val excludedIds: Set<String>,
)

data class GuestListTotals(val people: Int, val plusOnes: Int, val volunteers: Int, val guests: Int)

object GuestListPdfBuilder {
    /** Trié par nom, sans accents ni casse. `applyExclusions = false` pour la liste de l'écran. */
    fun build(
        guests: List<Guest>, volunteers: List<Volunteer>, jobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>, venueAccesses: List<VenueAccess>,
        selection: GuestListSelection, nowMillis: Long, offsetHours: Int,
        applyExclusions: Boolean = true, zone: ZoneId = ZoneId.of("Europe/Zurich"),
    ): List<GuestListEntry>
    fun totals(entries: List<GuestListEntry>): GuestListTotals
}
```

Règles à coder, au-delà du § 6 de la spec :
- Si `endDay < startDay`, les échanger.
- Heure d'évaluation d'un jour : `getEndOfDayWithOffset(midi de ce jour dans zone, offsetHours).timeInMillis`. Tous les shifts sont passés au calcul, futurs compris.
- Avantages d'accès d'un jour : `status.activeBenefits` (pas l'agrégat `benefits`, dont le rang est nul) filtrés par `guestListAccess && isActive && (validUntil == null || heure <= validUntil)`.
- Rang d'un avantage : `benefit.rank`, `ETOILE` et `null` comptés comme `NOVA`. Seuls les jours dont un avantage a un rang coché comptent.
- Entrées uniques : aucun jour d'accès retenu, et `max(futureEventEntriesRemaining)` sur `activeBenefits + benefits` évalué à `nowMillis` > 0. Le filtre de rang ne s'applique pas à ces lignes.
- +1 bénévole : maximum de `friendInvitesFromBenefit` sur ses jours d'accès ; 0 pour une ligne « entrées uniques ».
- Lieu « tous » pour un invité : `venueName` vide ou `"BOTH"` (sans casse).
- Externes : `kind = EXTERNAL` ; `typeLabel` = `customType` si `CUSTOM`, sinon `""` ; la mise en page écrit alors « Bénévole » si `countsAsVolunteer`, sinon « Invité ».
- Totaux : `volunteers` = entrées avec `countsAsVolunteer` ; `guests` = le reste.

- [ ] **Step 1 : écrire les tests qui échouent.** Un test par ligne, avec des fabriques locales `volunteer()`, `guest()`, `job()` et des `JobTypeConfig` de shift :

```kotlin
@Test fun permanentGuestIsFullPeriodWithItsInvitations()          // Full, plusOnes == invitations
@Test fun temporaryGuestOutsidePeriodIsAbsent()
@Test fun temporaryGuestInMultiDayPeriodIsPartialOnItsDay()       // Days(listOf(day))
@Test fun temporaryGuestOnSingleEveningIsFull()
@Test fun temporaryGuestRemarkListsAccessNames()                  // "Backstage, Scène"
@Test fun volunteerBenefitMirrorGuestsAreIgnored()
@Test fun shiftVolunteerIsListedWhenListIsBuiltTheDayBefore()     // nowMillis = veille, job le soir listé
@Test fun shiftVolunteerIsPartialOnShiftDayInThreeDayPeriod()
@Test fun orionIsFullPeriod()
@Test fun rankFilterDropsUncheckedRanks()
@Test fun etoileCountsAsNova()
@Test fun uniqueEntriesOnlyWhenSettingIsOn()                      // UniqueEntries(2)
@Test fun volunteerWithAccessIsNotListedAsUniqueEntries()
@Test fun partialEntriesDroppedWhenIncludePartialIsFalse()        // UniqueEntries reste
@Test fun singleVenueKeepsBothAndVolunteersAndExternals()
@Test fun inactiveVolunteerIsAbsent()
@Test fun externalsRespectIncludedFlagAndCustomType()
@Test fun exclusionsAppliedLastAndSkippedWhenFlagIsFalse()
@Test fun invertedDatesAreSwapped()
@Test fun sortIgnoresAccentsAndCase()                             // "élise" entre "Dana" et "Farid"
@Test fun totalsCountExternalVolunteersAsVolunteers()
@Test fun yearLongPeriodWithFiveHundredVolunteersFinishes()       // assert < 20 s, sans plantage
```

- [ ] **Step 2 : vérifier l'échec.** `./gradlew :shared:desktopTest --tests 'com.eventmanager.app.data.guestlist.GuestListPdfBuilderTest'` → échec de compilation.
- [ ] **Step 3 : implémenter les types et `GuestListPdfBuilder`.** Grouper les jobs par bénévole une seule fois.
- [ ] **Step 4 : vérifier le succès.** Même commande → PASS.
- [ ] **Step 5 : commit.** `feat: guest list PDF selection rules`

---

### Task 2 : Mise en page et pagination

**Files:**
- Create: `utils/guestlistpdf/PdfOps.kt`, `utils/guestlistpdf/GuestListPdfLayout.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/utils/guestlistpdf/GuestListPdfLayoutTest.kt`

**Interfaces:**
- Consumes: `GuestListEntry`, `GuestListValidity`, `GuestListTotals` (tâche 1).
- Produces:

```kotlin
enum class PdfWeight { REGULAR, SEMIBOLD, BOLD, EXTRABOLD }
sealed interface PdfOp {
    data class Text(val x: Float, val baseline: Float, val text: String, val weight: PdfWeight,
                    val size: Float, val argb: Int, val alignRight: Boolean = false) : PdfOp
    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val width: Float, val argb: Int) : PdfOp
    data class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val radius: Float,
                    val strokeWidth: Float, val argb: Int) : PdfOp
    data class Polyline(val points: FloatArray, val width: Float, val argb: Int) : PdfOp   // x0,y0,x1,y1…
}
data class PdfPage(val background: Int, val ops: List<PdfOp>)       // origine en haut à gauche, y vers le bas
fun interface PdfTextMeasurer { fun width(text: String, weight: PdfWeight, size: Float): Float }

data class GuestListPdfPalette(val background: Int, val text: Int, val muted: Int, val subtle: Int,
    val line: Int, val lineStrong: Int, val primary: Int, val topo: List<Int>) {
    companion object { val Light: GuestListPdfPalette; val Dark: GuestListPdfPalette }
}

enum class GuestListGrouping { ALPHABETICAL, BY_TYPE }
data class GuestListPdfOptions(
    val title: String, val venueLabel: String, val startDay: LocalDate, val endDay: LocalDate,
    val generatedAtMillis: Long, val grouping: GuestListGrouping = GuestListGrouping.ALPHABETICAL,
    val compact: Boolean = false, val checkboxes: Boolean = false, val blankLines: Int = 5,
    val topography: Boolean = true, val dark: Boolean = false, val showUniqueCount: Boolean = true,
    val locale: Locale,
)
/** Gabarits déjà traduits ; `%s` / `%d` remplacés par la mise en page. */
data class GuestListPdfLabels(
    val heading: String, val colName: String, val colType: String, val colPlusOnes: String,
    val colValidity: String, val colRemarks: String, val volunteer: String, val guest: String,
    val listPrefix: String,          // "Liste · %s"
    val onlyDay: String, val untilDay: String, val fromDay: String,
    val entriesLeftOne: String, val entriesLeftMany: String,
    val people: String, val plusOnes: String, val volunteers: String, val guests: String,   // "%d personnes"
    val generatedOn: String, val periodRange: String,
    val sectionVolunteers: String, val sectionPermanent: String, val sectionTemporary: String, val sectionExternal: String,
)
object GuestListPdfLayout {
    const val PAGE_WIDTH = 595f; const val PAGE_HEIGHT = 842f
    fun layout(entries: List<GuestListEntry>, totals: GuestListTotals, options: GuestListPdfOptions,
               labels: GuestListPdfLabels, measurer: PdfTextMeasurer): List<PdfPage>
}
```

Valeurs fixées (points, maquette × 0,75) :
- Marges : 46 côtés, 44 haut, 40 bas. Hauteur de ligne : 19,5 aérée, 15,75 compacte. Séparateur : 18.
- Colonnes : case 22,5 ; Type 112,5 ; +1 46,5 ; Validité 99 ; Remarques 112,5 ; Nom = le reste.
- Tailles : titre 25,5 EXTRABOLD ; soirée 11,25 SEMIBOLD ; totaux 8,6 ; en-têtes de colonnes 6,75 BOLD majuscules ; ligne 9 (nom BOLD, le reste REGULAR) ; type 8,25 ; validité et remarques 7,9 ; pied 7,1.
- Couleurs : tableau du § 8 de la spec ; `topo` = `--topo-0..3` de `webform/theme.css`, alpha multiplié par 0,75 (clair) et 0,6 (sombre).
- Type : `TEMPORARY_GUEST` → `listPrefix` avec `typeLabel` ; `EXTERNAL` avec `typeLabel` non vide → `typeLabel` ; sinon `countsAsVolunteer` → `labels.volunteer` en `primary` BOLD ; sinon `labels.guest`.
- Validité : `Full` → vide ; un jour → `onlyDay` ; suite collée au début → `untilDay(dernier)` ; suite collée à la fin → `fromDay(premier)` ; sinon jours séparés par « , ». Jour : `EEE dd.MM` dans `options.locale`. `UniqueEntries` → gabarit singulier ou pluriel, vide si `showUniqueCount` est faux.
- +1 : texte « +n » sans cases ; n petites cases de 8,25 avec cases.
- Page 1 : en-tête complet et ligne de totaux « a · b · c · d ». Pages suivantes : rappel « {heading} · {title} » et « {lieu} · {période} ».
- Un séparateur n'est jamais le dernier élément d'une page.
- Texte plus large que sa colonne : coupé avec « … ».
- Les ops de fond (tâche 3) sont ajoutées en premier dans chaque page si `topography`.

- [ ] **Step 1 : tests qui échouent**, avec `PdfTextMeasurer { t, _, s -> t.length * s * 0.5f }` :

```kotlin
@Test fun emptyListGivesOnePageWithHeadingAndZeroTotals()
@Test fun footerIsPageOverTotalAndNothingElse()                   // dernier Text de chaque page == "1 / 2"
@Test fun noBrandTextAnywhere()                                   // aucun Text ne contient "NoctuList"
@Test fun separatorIsNeverLastRowOfAPage()
@Test fun compactFitsMoreRowsPerPage()
@Test fun blankLinesAreAppendedAfterTheList()                     // blankLines = 10 → 10 traits de plus
@Test fun checkboxesOffDrawsNoRectAndPlusOnesAsText()             // "+2" présent, aucun Rect
@Test fun checkboxesOnDrawsOneRectPerRowPlusOnePerPlusOne()
@Test fun longNameIsEllipsizedWithinNameColumn()                  // measurer.width(text) <= largeur
@Test fun validityTexts()                                         // only / until / from / liste / entrées
@Test fun uniqueCountHiddenWhenOptionOff()
@Test fun byTypeGroupsHaveSectionRowsWithCounts()
@Test fun darkPageUsesDarkPalette()                               // background == Dark.background
@Test fun allOpsStayInsidePage()
```

- [ ] **Step 2 : vérifier l'échec.** `./gradlew :shared:desktopTest --tests 'com.eventmanager.app.utils.guestlistpdf.GuestListPdfLayoutTest'`
- [ ] **Step 3 : implémenter.**
- [ ] **Step 4 : vérifier le succès.**
- [ ] **Step 5 : commit.** `feat: guest list PDF layout and pagination`

---

### Task 3 : Fond topographie vectoriel

**Files:**
- Create: `utils/guestlistpdf/GuestListPdfTopo.kt`
- Modify: `utils/guestlistpdf/GuestListPdfLayout.kt` (appel si `options.topography`)
- Test: `.../utils/guestlistpdf/GuestListPdfTopoTest.kt`

**Interfaces:**
- Consumes: `SimplexNoise3D.noise(x, y, z)` (`ui/components`, `internal`, même module), `GuestListPdfPalette.topo`.
- Produces: `object GuestListPdfTopo { fun contours(seed: Int, width: Float, height: Float, palette: GuestListPdfPalette): List<PdfOp.Polyline> }`

Algorithme : grille de pas 6 pt ; valeur = bruit normalisé 0..1 à `(x * 0.0056, y * 0.0056, seed * 10)` (deux octaves : 0,72 + 0,28 à fréquence × 2,1) multiplié par 11 ; pour chaque niveau entier 1..10, marching squares avec interpolation linéaire, segments chaînés en polylignes ; couleur `palette.topo[niveau % 4]` ; épaisseur 0,6 pt. Graine de la page `p` : `11 + 18 * p`.

- [ ] **Step 1 : tests qui échouent**

```kotlin
@Test fun sameSeedGivesSameContours()
@Test fun differentSeedsDiffer()
@Test fun contoursAreNotEmptyAndStayInsidePage()
@Test fun colorsComeOnlyFromPaletteTopo()
@Test fun layoutPutsContoursBeforeAnyTextWhenEnabledAndNoneWhenDisabled()
```

- [ ] **Step 2 à 4 :** échec, implémentation, succès (`--tests '…GuestListPdfTopoTest'`).
- [ ] **Step 5 : commit.** `feat: vector topographic background for guest list PDF`

---

### Task 4 : Moteur desktop (OpenPDF)

**Files:**
- Create: `utils/guestlistpdf/GuestListPdfEngine.kt` (commun), `shared/src/desktopMain/kotlin/com/eventmanager/app/utils/guestlistpdf/GuestListPdfEngine.desktop.kt`
- Test: `.../utils/guestlistpdf/GuestListPdfEngineDesktopTest.kt`

**Interfaces:**
- Consumes: `PdfPage`, `PdfOp`, `PdfWeight`, `PdfTextMeasurer`.
- Produces:

```kotlin
class GuestListPdfFonts(val regular: ByteArray, val semibold: ByteArray, val bold: ByteArray, val extrabold: ByteArray)
/** Lit nunito_regular / semibold / bold / extrabold via Res.readBytes("font/…ttf"). */
suspend fun loadGuestListPdfFonts(): GuestListPdfFonts

expect class GuestListPdfEngine(fonts: GuestListPdfFonts) : PdfTextMeasurer {
    override fun width(text: String, weight: PdfWeight, size: Float): Float
    /** Vrai si la police a un glyphe pour chaque caractère. */
    fun canDisplay(text: String): Boolean
    fun render(pages: List<PdfPage>, outputDirectory: File, fileName: String): File
}
```

Desktop : `BaseFont.createFont("nunito-<poids>.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null)` ; dessin avec `PdfWriter.directContent` ; y inversé (`842 - y`) ; alpha par `PdfGState`. Nom de fichier fourni par l'appelant : `guestlist_yyyyMMdd_HHmmss.pdf`.

- [ ] **Step 1 : tests qui échouent** (polices lues depuis `shared/src/commonMain/composeResources/font/`) :

```kotlin
@Test fun rendersOnePdfPagePerLayoutPage()        // PdfReader(file).numberOfPages == pages.size
@Test fun rendersLightAndDarkWithAndWithoutTopography()   // 4 fichiers non vides
@Test fun embedsNunito()                          // une police du PDF contient "Nunito"
@Test fun widthGrowsWithTextAndSize()
@Test fun canDisplayLatinButNotDevanagariOrChinese()   // "Élise" vrai ; "नमस्ते", "名单" faux
```

- [ ] **Step 2 à 4 :** échec, implémentation, succès (`--tests '…GuestListPdfEngineDesktopTest'`).
- [ ] **Step 5 : commit.** `feat: desktop guest list PDF engine`

---

### Task 5 : Moteur Android

**Files:**
- Create: `shared/src/androidMain/kotlin/com/eventmanager/app/utils/guestlistpdf/GuestListPdfEngine.android.kt`

**Interfaces:**
- Consumes / Produces : la même `actual class GuestListPdfEngine` que la tâche 4.

`PdfDocument` avec pages 595 × 842 ; polices : écrire chaque `ByteArray` dans un fichier du cache puis `Typeface.createFromFile` ; `width` par `Paint.measureText` ; `canDisplay` par `Paint.hasGlyph` sur chaque point de code ; `Polyline` par `Path`.

- [ ] **Step 1 : implémenter.**
- [ ] **Step 2 : vérifier la compilation.** `./gradlew :shared:compileDebugKotlinAndroid` → BUILD SUCCESSFUL. (Pas de test unitaire : `PdfDocument` demande un appareil. Vérification manuelle en tâche 8.)
- [ ] **Step 3 : commit.** `feat: android guest list PDF engine`

---

### Task 6 : Réglages mémorisés

**Files:**
- Create: `data/guestlist/GuestListPdfPrefs.kt`
- Modify: `data/sync/SettingsManager.kt` (près de `getPendingSignupFormsJson`, ligne ~600)
- Test: `.../data/guestlist/GuestListPdfPrefsTest.kt`

**Interfaces:**
- Produces:

```kotlin
@Serializable data class GuestListPdfPrefs(
    val includeTemporary: Boolean = true, val includePermanent: Boolean = true, val includeVolunteers: Boolean = true,
    val ranks: Set<String> = setOf("NOVA", "GALAXIE", "ORION", "VETERAN", "SPECIAL"),
    val includeUniqueEntries: Boolean = false, val showUniqueCount: Boolean = true,
    val includePartial: Boolean = true, val venueName: String = "",        // "" = tous
    val periodMode: Boolean = false,
    val grouping: String = "ALPHABETICAL", val compact: Boolean = false, val checkboxes: Boolean = false,
    val blankLines: Int = 5, val topography: Boolean = true, val dark: Boolean = false,
    val externals: List<GuestListExternalPerson> = emptyList(),
)
object GuestListPdfPrefsCodec { fun encode(prefs: GuestListPdfPrefs): String; fun decode(raw: String): GuestListPdfPrefs }
// SettingsManager
fun getGuestListPdfPrefsJson(): String
fun saveGuestListPdfPrefsJson(json: String)      // clé "guest_list_pdf_prefs", stockage local
```

`Json { ignoreUnknownKeys = true; encodeDefaults = true }`. `decode` : chaîne vide ou JSON invalide → `GuestListPdfPrefs()`. Si le JSON global est invalide mais contient un tableau `externals` lisible, le conserver.

- [ ] **Step 1 : tests qui échouent**

```kotlin
@Test fun roundTripKeepsEverything()
@Test fun emptyOrGarbageGivesDefaults()           // "", "{", "null", "[]"
@Test fun unknownKeysAreIgnored()
@Test fun brokenSettingsStillKeepReadableExternals()
@Test fun defaultsMatchSpec()                     // topography, !dark, !checkboxes, includePartial, blankLines == 5
```

- [ ] **Step 2 à 4 :** échec, implémentation, succès (`--tests '…GuestListPdfPrefsTest'`).
- [ ] **Step 5 : commit.** `feat: remember guest list PDF settings on the device`

---

### Task 7 : Écran, carte, dialogue, textes

**Files:**
- Create: `ui/screens/GuestListPdfScreen.kt`, `ui/components/GuestListPdfEntryCard.kt`, `ui/components/GuestListPdfReadyDialog.kt`
- Modify: `shared/src/commonMain/composeResources/values*/strings.xml` (7 fichiers), `ui/screens/DashboardScreen.kt:42,175-180`

**Interfaces:**
- Consumes: tout ce qui précède ; `PosReportExportBridge.shareReport/openReport/saveReportToUserLocation` ; `LocalPlatformContext`.
- Produces:

```kotlin
@Composable fun GuestListPdfEntryCard(onClick: () -> Unit, isPhone: Boolean, modifier: Modifier = Modifier)
@Composable fun GuestListPdfReadyDialog(file: File, summary: String, onDismiss: () -> Unit,
    onShare: () -> Unit, onOpen: () -> Unit, onSaveAs: (() -> Unit)?)
@Composable fun GuestListPdfScreen(
    guests: List<Guest>, volunteers: List<Volunteer>, jobs: List<Job>, jobTypeConfigs: List<JobTypeConfig>,
    venues: List<VenueEntity>, venueAccesses: List<VenueAccess>, settingsManager: SettingsManager,
    onBack: () -> Unit, isPhone: Boolean = false, modifier: Modifier = Modifier,
)
// DashboardScreen : nouveau paramètre  onOpenGuestListPdf: () -> Unit = {}
```

Exigences :
- Copier la structure et les composants de `PosAccountingReportScreen` et `PosAccountingReportEntryCard` (mêmes marges, mêmes sélecteurs de date, même sélecteur de lieu).
- Carte placée juste après `PosAccountingReportEntryCard` dans `DashboardScreen`, même espacement, même visibilité. Titre seul, pas de sous-titre qui le répète.
- Quatre sections dans l'ordre de la spec § 7 : Soirée, Qui, Personnes, Mise en page.
- Rangs visibles seulement si « bénévoles » est coché. « Afficher le nombre d'entrées restantes » visible seulement si les entrées uniques sont incluses.
- Section Personnes : résultat de `build(applyExclusions = false)`, recherche, une case par ligne (décochée = id dans `excludedIds`), bouton d'ajout (nom, +1, type Invité / Bénévole / Personnalisé avec champ libre et suggestions des types déjà saisis, remarque), suppression et case « inclure » pour les externes.
- Résumé en direct : « {n} personnes · {m} +1 », depuis `totals`.
- Tout calcul (`build`, `layout`, `render`) dans `Dispatchers.Default` ; recalcul relancé à chaque changement de réglage, le précédent annulé ; indicateur pendant le calcul et pendant la génération. Bouton « Générer » actif même avec 0 personne.
- PDF sombre : ligne d'aide « Prévu pour l'écran, consomme beaucoup d'encre à l'impression. »
- Enregistrer `GuestListPdfPrefs` à chaque changement ; ne pas mémoriser titre, dates, exclusions.
- Libellés du PDF : construire `GuestListPdfLabels` depuis les ressources de la langue de l'app ; si `engine.canDisplay` est faux pour l'un d'eux, les reconstruire tous depuis `values/strings.xml` (anglais).
- Fichier écrit dans le même dossier que le décompte POS, nom `guestlist_yyyyMMdd_HHmmss.pdf`, puis `GuestListPdfReadyDialog`.
- Clés de textes : préfixe `guest_list_pdf_`. Textes français fixés par la spec (§ 2, § 7, § 8) ; les six autres langues traduites dans le même ton.

- [ ] **Step 1 : ajouter les textes dans les 7 fichiers.**
- [ ] **Step 2 : écrire la carte, le dialogue, l'écran, le paramètre du Dashboard.**
- [ ] **Step 3 : vérifier.** `./gradlew :shared:compileKotlinDesktop :shared:compileDebugKotlinAndroid` → BUILD SUCCESSFUL ; `./gradlew :shared:desktopTest` → seul `FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode…` peut échouer (déjà en échec sur `main`).
- [ ] **Step 4 : commit.** `feat: guest list PDF settings screen`

---

### Task 8 : Branchement et vérification

**Files:**
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/AppRootContent.desktop.kt:619-647`, `shared/src/androidMain/kotlin/com/eventmanager/app/ui/AppRootContent.kt` (partout où `showPosAccountingReport` apparaît : lignes ~249, 557, 1005, 1088, 1143, 1230, 1246, 1271, 1355-1375, 1410, 1449-1473, 1963-2008)
- Modify: `CHANGELOG.md`

Ajouter un état `showGuestListPdf` jumeau de `showPosAccountingReport` : même déclaration, mêmes remises à faux, même branche d'affichage (`GuestListPdfScreen`), `onOpenGuestListPdf = { showGuestListPdf = true }` passé à `DashboardScreen`. Catalogue des accès : le lire comme le fait l'écran des invités (chercher `VenueAccessCatalog.decode`).

- [ ] **Step 1 : brancher desktop et Android.**
- [ ] **Step 2 : compiler.** `./gradlew :shared:compileKotlinDesktop :shared:compileDebugKotlinAndroid`
- [ ] **Step 3 : essai desktop en session de test.** `./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`, puis : Dashboard → carte → générer pour ce soir ; pour une période de 3 jours ; avec PDF sombre ; sans fond ; avec cases ; par type ; avec une personne hors NoctuList de type personnalisé ; avec une personne décochée. Comparer chaque PDF à la maquette. Fermer et rouvrir : réglages et personnes ajoutées retrouvés.
- [ ] **Step 4 : entrée dans `CHANGELOG.md`.**
- [ ] **Step 5 : commit.** `feat: open the guest list PDF creator from the dashboard`
- [ ] **Step 6 : vérification laissée au propriétaire.** Essai sur un appareil Android (génération, partage, enregistrement) et contrôle visuel final.
