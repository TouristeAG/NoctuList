# PDF Guestlist, itération 2 : plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Appliquer les retours du propriétaire : colonnes, totaux lisibles, logo, thèmes de couleurs, aperçu en direct.

**Architecture:** Inchangée : règles → mise en page en primitives → moteurs. On ajoute une primitive image, une palette pilotée par un thème, et un composable qui dessine les mêmes pages à l'écran.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, OpenPDF (desktop), `PdfDocument` (Android).

**Spec:** `docs/superpowers/specs/2026-12-01-guestlist-pdf-design.md`, § 11 (avenant) en priorité sur les §§ 7 et 8 là où ils diffèrent.

## Global Constraints

- Lecture seule : aucune écriture Room, Firebase ou Google Sheets.
- Pas de mention de marque dans le PDF. Pied de page : « {n} / {total} » seulement.
- Textes : pas de tiret cadratin, pas de tournure artificielle, pas de sous-titre qui répète le titre. 7 langues : `values`, `values-fr`, `values-es`, `values-hi`, `values-la`, `values-zh-rCN`, `values-zh-rTW`. La constante anglaise `GuestListPdfEnglishLabels` reste identique à `values/strings.xml` (test de parité).
- Réglages, thèmes et personnes ajoutées : stockage local à l'appareil, jamais synchronisé.
- Le rendu par défaut (thème « Clair », fond topographie activé) reste identique à aujourd'hui, hors changements demandés.
- Le moteur PDF n'est jamais utilisé par deux calculs à la fois (mutex existant dans l'écran).
- Build : `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` devant chaque commande Gradle. Jamais `./gradlew --stop`. Git : `/usr/bin/git`. Commits sans `Co-Authored-By` ni mention de Claude. Deux `.dylib` apparaissent modifiés : ne pas y toucher, n'ajouter ses fichiers que par chemin explicite.
- Worktree : `.claude/worktrees/guestlist-pdf`, branche `feature/guestlist-pdf`.

## Review Focus

1. **Logo invalide ou énorme (association ou partenaire).** Fichier choisi qui n'est pas une image : message d'erreur, rien n'est enregistré. PNG corrompu, ou image de plusieurs milliers de pixels. Attendu : le PDF se génère sans logo plutôt que d'échouer ; un grand logo est réduit, pas rogné. Tests en tâche 2.
2. **Couleur saisie invalide.** « #12 », « rouge », champ vide. Attendu : la valeur n'est pas enregistrée, le champ signale l'erreur, le thème garde sa dernière couleur valide. Tests en tâche 3.
3. **Thème supprimé alors qu'il est sélectionné**, ou identifiant inconnu dans les réglages. Attendu : retour au thème « Clair ». Test en tâche 3.
4. **Texte illisible.** Thème personnel avec texte et fond presque identiques. Attendu : rien ne plante ; l'aperçu montre le résultat tel quel (pas de correction silencieuse). Test en tâche 3 (la dérivation ne lève pas d'exception).
5. **Aperçu pendant une saisie rapide.** Attendu : recalcul différé (250 ms), calcul précédent annulé, pas de blocage de la saisie. Exigence en tâche 4.

---

### Task 1 : Colonnes, +1 dans le nom, totaux en phrases

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/utils/guestlistpdf/GuestListPdfLayout.kt`, `.../utils/guestlistpdf/GuestListPdfSetup.kt` (libellés anglais), `.../ui/components/guestlistpdf/GuestListPdfLabelResources.kt`, `.../ui/screens/GuestListPdfScreen.kt` (résumé), `shared/src/commonMain/composeResources/values*/strings.xml`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/utils/guestlistpdf/GuestListPdfLayoutTest.kt`, `GuestListPdfSetupTest.kt`

**Interfaces:**
- Produces: dans `GuestListPdfLabels`, remplacer `people`, `peopleOne`, `plusOnes` par les gabarits de phrases ci-dessous et garder `volunteers`, `volunteersOne`, `guests`, `guestsOne` ; ajouter :

```kotlin
val nobodyOnList: String,        // "Personne sur la liste"
val onList: String,              // "%s sur la liste"                       %s = "3 bénévoles"
val onListBreakdown: String,     // "%1$s sur la liste : %2$s et %3$s"       "3 personnes", "1 bénévole", "2 invités"
val people: String, val peopleOne: String,          // "%d personnes", "1 personne"
val companionsOne: String, val companionsMany: String,   // "1 accompagnant possible", "%d accompagnants possibles"
val maxEntries: String,          // "%1$s, soit %2$d entrées au maximum"
val plusOnesInline: String,      // "(+%d)"
object GuestListPdfLayout { fun totalsLines(totals: GuestListTotals, labels: GuestListPdfLabels): List<String> }   // 1 ou 2 lignes, réutilisé par l'écran
```

Règles : § 11 de la spec. `fill` doit gérer les indices positionnels (`%1$s`, `%2$d`). La colonne Validité disparaît si aucun texte de validité n'est produit (y compris quand `showUniqueCount` est faux) ; sa largeur va à Remarques. Sans cases : pas de colonne +1, « Nom (+n) » ; la parenthèse est mesurée et l'ensemble coupé à la largeur du Nom, le nom étant raccourci avant la parenthèse. Avec cases : ordre [case], Nom, +1, Type, Validité, Remarques.

- [ ] **Step 1 : tests qui échouent**

```kotlin
@Test fun validityColumnOmittedWhenNoValidityText()          // aucun en-tête colValidity, Remarques plus large
@Test fun validityColumnKeptWhenOneEntryIsPartial()
@Test fun validityColumnOmittedWhenOnlyUniqueEntriesAndCountHidden()
@Test fun withoutCheckboxesPlusOnesAreInlineAndColumnIsGone() // texte "(+2)" présent, aucun en-tête colPlusOnes
@Test fun inlinePlusOnesSurviveALongName()                    // "(+1)" encore présent, largeur respectée
@Test fun withCheckboxesPlusOnesColumnComesBeforeType()       // x(colPlusOnes) < x(colType)
@Test fun totalsLinesBreakdown()      // (3,1,1,2) → ["3 personnes sur la liste : 1 bénévole et 2 invités", "1 accompagnant possible, soit 4 entrées au maximum"]
@Test fun totalsLinesSingleKind()     // (3,0,3,0) → ["3 bénévoles sur la liste"] ; (1,0,0,1) → ["1 invité sur la liste"]
@Test fun totalsLinesEmpty()          // → ["Personne sur la liste"]
@Test fun totalsLinesManyCompanions() // (2,3,1,1) → 2e ligne "3 accompagnants possibles, soit 5 entrées au maximum"
@Test fun fillHandlesPositionalIndices()
```

Mettre à jour les tests existants touchés (ligne « a · b · c · d », singulier).
- [ ] **Step 2 :** `./gradlew :shared:desktopTest --tests 'com.eventmanager.app.utils.guestlistpdf.*'` → échec.
- [ ] **Step 3 :** implémenter ; textes dans les 7 langues ; l'écran affiche `totalsLines` à la place de l'ancien résumé ; supprimer les clés de textes devenues inutiles.
- [ ] **Step 4 :** même commande → PASS ; `./gradlew :shared:compileDebugKotlinAndroid`.
- [ ] **Step 5 : commit.** `feat: guest list PDF readable totals, inline +1, optional validity column`

---

### Task 2 : Logos (association et partenaire) sur la guestlist, logo sur le décompte POS

**Files:**
- Modify: `.../utils/guestlistpdf/PdfOps.kt`, `GuestListPdfLayout.kt`, `GuestListPdfEngine.desktop.kt`, `GuestListPdfEngine.android.kt`, `.../data/guestlist/GuestListPdfPrefs.kt`, `GuestListPdfScreen.kt`, `strings.xml` × 7
- Modify (POS): `.../utils/PosReportPdfRenderer.kt` + `.desktop.kt` + `.android.kt`, `PosReportPdfEngine.kt` (desktop), `PosReportPdfEngine.android.kt`, l'appel dans `PosAccountingReportScreen.kt`
- Test: `GuestListPdfLayoutTest.kt`, `GuestListPdfEngineDesktopTest.kt`, `GuestListPdfPrefsTest.kt`, nouveau `shared/src/desktopTest/kotlin/com/eventmanager/app/utils/PosReportPdfLogoTest.kt`

**Interfaces:**
- Produces:

```kotlin
// PdfOps.kt
data class Image(val x: Float, val y: Float, val w: Float, val h: Float, val png: ByteArray) : PdfOp   // equals/hashCode sur le contenu
data class PdfImageSize(val width: Int, val height: Int)
// GuestListPdfOptions
val logos: List<PdfLogo> = emptyList()      // 0, 1 ou 2 logos, dans l'ordre d'affichage
data class PdfLogo(val png: ByteArray, val size: PdfImageSize)
// GuestListPdfEngine (expect + 2 actual)
fun imageSize(png: ByteArray): PdfImageSize?       // null si l'image est illisible
// GuestListPdfPrefs
val showLogo: Boolean = true, val showPartnerLogo: Boolean = false
// Stockage local du second logo (fichier sur l'appareil, jamais synchronisé)
object GuestListPartnerLogoStore { fun read(): ByteArray?; fun save(png: ByteArray); fun clear() }
// POS
expect object PosReportPdfRenderer { fun render(report: PosAccountingReport, outputDirectory: File, logoPng: ByteArray? = null): File }
```

Règles : logos à gauche du titre en page 1 seulement, haut aligné au haut du bloc titre ; chaque logo a une hauteur de 40 pt, largeur = 40 × rapport, plafonnée à 90 pt (la hauteur baisse alors en proportion) ; 8 pt entre deux logos ; le bloc titre se décale de la largeur totale des logos + 10 pt et sa largeur disponible diminue d'autant. Second logo : réglage « Second logo » désactivé par défaut ; bouton « Choisir une image » (réutiliser le sélecteur d'image déjà employé pour le logo de l'association dans les réglages), puis « Remplacer » et « Retirer » ; l'image choisie est convertie en PNG, réduite à 1024 px au plus grand côté si elle est plus grande, et écrite par `GuestListPartnerLogoStore` dans le dossier de données persistant de l'app (suivre le mécanisme disque de `InstitutionLogoStore`) ; elle est relue à l'ouverture de l'écran. Désactiver le réglage ne supprime pas l'image. Le second logo ne va pas sur le décompte POS. Le décompte POS n'affiche le logo de l'association que si `showLogo` est vrai (même réglage mémorisé, avec une case « Logo de l'association » dans l'écran du décompte POS). Image illisible : pas de logo, pas d'erreur (`imageSize` nul côté écran ; les moteurs ignorent une op Image qu'ils ne peuvent pas décoder). Écran : `InstitutionLogoStore.decode(settingsManager.getInstitutionLogoPng())` ; le réglage « Logo de l'association » n'apparaît que si un logo lisible existe. POS : logo en haut à gauche de la première page, au-dessus du titre, hauteur 48 pt au plus, largeur 140 pt au plus, proportions gardées ; logo illisible ou nul : rendu actuel inchangé.

- [ ] **Step 1 : tests qui échouent**

```kotlin
// Layout
@Test fun logoIsDrawnLeftOfTitleOnFirstPageOnly()
@Test fun twoLogosSitSideBySideWithEightPointGap()
@Test fun partnerLogoAloneStartsAtTheMargin()
@Test fun wideLogoIsCappedAtNinetyPointsKeepingRatio()        // 400x100 → w 90, h 22.5
@Test fun titleShiftsRightByTotalLogoWidthPlusGap()
@Test fun noLogoOpWithoutLogos()
// Moteur desktop (PNG de test généré avec java.awt BufferedImage + ImageIO)
@Test fun imageSizeReadsPngAndReturnsNullForGarbage()
@Test fun rendersPageWithLogo()                               // le PDF contient une image
@Test fun corruptLogoDoesNotFailRender()
@Test fun hugeLogoRenders()                                   // 4000x4000
// Prefs
@Test fun showLogoDefaultsToTrueAndPartnerLogoToFalseAndBothRoundTrip()
// Store (dossier temporaire injecté)
@Test fun partnerLogoStoreSavesReadsAndClears()
// POS
@Test fun posReportWithLogoContainsAnImageAndWithoutLogoDoesNot()
@Test fun posReportWithCorruptLogoStillRenders()
```

- [ ] **Step 2 à 4 :** échec, implémentation, succès (`--tests 'com.eventmanager.app.utils.*' --tests 'com.eventmanager.app.data.guestlist.*'`), puis `./gradlew :shared:compileDebugKotlinAndroid`. Mettre à jour `writesSamplePdfsForVisualCheck` pour qu'un des fichiers ait un logo.
- [ ] **Step 5 : commit.** `feat: association logo on the guest list PDF and the POS report`

---

### Task 3 : Thèmes de couleurs

**Files:**
- Create: `.../utils/guestlistpdf/GuestListPdfTheme.kt`, `.../ui/components/guestlistpdf/GuestListPdfThemeSection.kt`
- Modify: `PdfOps.kt` (palette), `GuestListPdfLayout.kt`, `GuestListPdfTopo.kt` si besoin, `GuestListPdfPrefs.kt`, `GuestListPdfSetup.kt`, `GuestListPdfScreen.kt`, `strings.xml` × 7
- Test: nouveau `.../utils/guestlistpdf/GuestListPdfThemeTest.kt`, `GuestListPdfPrefsTest.kt`, `GuestListPdfLayoutTest.kt`

**Interfaces:**
- Produces:

```kotlin
@Serializable data class GuestListPdfTheme(
    val id: String, val name: String,
    val background: String, val title: String, val text: String,
    val accent: String, val lines: String, val topo: String,      // "#RRGGBB"
)
object GuestListPdfThemes {
    const val LIGHT_ID = "light"; const val DARK_ID = "dark"
    val lightBase: GuestListPdfTheme     // #FFFFFF, #151B23, #151B23, #E84A2A, #BECBD8, #4F7FA8
    val darkBase: GuestListPdfTheme      // #0A1018, #DCE7F3, #DCE7F3, #FFB59F, #334353, #A8D2F3
    fun parseHex(raw: String): Int?                       // "#RRGGBB" ou "RRGGBB", sans casse ; sinon null
    fun toHex(argb: Int): String                          // "#RRGGBB" majuscules
    fun isDark(backgroundArgb: Int): Boolean              // luminance relative < 0.4
    fun palette(themeId: String, custom: List<GuestListPdfTheme>): GuestListPdfPalette   // id inconnu → Light
    fun derive(theme: GuestListPdfTheme): GuestListPdfPalette                            // spec § 11 ; couleur invalide → celle de lightBase
    fun copyOf(source: GuestListPdfTheme, newId: String, name: String): GuestListPdfTheme
}
// GuestListPdfPalette : nouveau champ `title: Int` ; Light.title = Light.text, Dark.title = Dark.text
// GuestListPdfOptions : `dark: Boolean` remplacé par `palette: GuestListPdfPalette = GuestListPdfPalette.Light`
// GuestListPdfPrefs : `themeId: String = "light"`, `customThemes: List<GuestListPdfTheme> = emptyList()` ;
//   `dark` reste lu pour la migration seulement : dark == true et themeId absent → "dark"
```

Règles : « Clair » et « Sombre » rendent exactement les palettes actuelles (test d'égalité avec `GuestListPdfPalette.Light` / `.Dark`). Le titre « Guestlist » utilise `palette.title`. 20 thèmes personnels au plus ; nom de 1 à 30 caractères, coupé au-delà. Décodage : thèmes aux couleurs invalides corrigés champ par champ avec `lightBase` ; `themeId` inconnu → "light".

Écran, section « Couleurs » sous « Mise en page » : pastilles de thèmes (Clair, Sombre, puis les personnels) ; « Nouveau thème » copie le thème sélectionné sous le nom « Mon thème » et le sélectionne ; pour un thème personnel sélectionné : champ nom, six lignes (libellé, pastille de couleur, champ hexadécimal validé, rangée de 12 couleurs proposées), bouton « Supprimer le thème » (retour à « Clair »). Champ invalide : état d'erreur, valeur non enregistrée. Le réglage « PDF sombre » est retiré ; la ligne d'aide sur l'encre s'affiche si `isDark(fond)`. Libellés français : « Couleurs », « Clair », « Sombre », « Nouveau thème », « Mon thème », « Nom du thème », « Fond », « Titre », « Texte », « Accent », « Lignes », « Topographie », « Supprimer le thème », « Code couleur invalide ».

- [ ] **Step 1 : tests qui échouent**

```kotlin
@Test fun builtInThemesEqualCurrentPalettes()
@Test fun unknownThemeIdFallsBackToLight()
@Test fun parseHexAcceptsWithAndWithoutHashAndRejectsGarbage()   // "#12", "rouge", "", "#GGGGGG" → null
@Test fun deriveFollowsSpecFormulas()                            // secondaire 35 %, discret 55 %, trait fin 45 %, 4 topo
@Test fun deriveUsesLightOrDarkTopoFactorFromBackground()
@Test fun deriveNeverThrowsOnIdenticalTextAndBackground()
@Test fun invalidThemeColoursAreRepairedFieldByField()
@Test fun legacyDarkFlagMigratesToDarkTheme()
@Test fun customThemesRoundTripAndAreCappedAtTwenty()
@Test fun deletedSelectedThemeFallsBackToLight()                 // helper pur du Setup
@Test fun titleUsesPaletteTitleColour()                          // layout
```

- [ ] **Step 2 à 4 :** échec, implémentation, succès, puis `./gradlew :shared:compileKotlinDesktop :shared:compileDebugKotlinAndroid`.
- [ ] **Step 5 : commit.** `feat: colour themes for the guest list PDF`

---

### Task 4 : Aperçu en direct

**Files:**
- Create: `.../ui/components/guestlistpdf/GuestListPdfPreview.kt`
- Modify: `GuestListPdfScreen.kt`, `strings.xml` × 7
- Test: `GuestListPdfSetupTest.kt` (helpers purs)

**Interfaces:**
- Consumes: `List<PdfPage>` de `GuestListPdfLayout.layout`, toutes les `PdfOp` (dont `Image`).
- Produces:

```kotlin
@Composable fun GuestListPdfPreview(pages: List<PdfPage>, isComputing: Boolean, modifier: Modifier = Modifier)
// GuestListPdfSetup
fun previewPageIndex(current: Int, pageCount: Int): Int      // ramené dans 0 until pageCount, 0 si vide
```

Règles : chaque page est dessinée dans un `Canvas` au rapport 595:842, échelle = largeur / 595 : fond, puis chaque op (texte avec `rememberTextMeasurer` et la famille Nunito des ressources, graisses REGULAR 400, SEMIBOLD 600, BOLD 700, EXTRABOLD 800, ligne de base respectée, alignement à droite ; trait ; rectangle arrondi au contour ; polyligne en `Path` ; image décodée une fois et mise en cache). Navigation « ‹ 1 / 3 › » sous la page ; ombre légère autour de la page ; indicateur discret pendant le calcul, la page précédente reste affichée. Les pages viennent du même calcul que le PDF (constructeur de liste, puis `layout` avec le moteur comme mesureur, sous le mutex, dans `Dispatchers.Default`), relancé 250 ms après le dernier changement de réglage, le précédent annulé. Écran large (≥ 900 dp) : deux colonnes, réglages à gauche (défilables), aperçu à droite qui reste visible. En dessous : bouton « Aperçu » qui ouvre l'aperçu en plein écran avec un bouton de fermeture. Libellés : « Aperçu », « Fermer ». Si les polices ne sont pas encore chargées : indicateur, pas d'aperçu.

- [ ] **Step 1 :** test `previewPageIndexIsClamped` (échec), puis implémentation du helper.
- [ ] **Step 2 :** écrire le composable et l'intégrer à l'écran.
- [ ] **Step 3 :** `./gradlew :shared:compileKotlinDesktop :shared:compileDebugKotlinAndroid :desktopApp:compileKotlinJvm :app:compileDebugKotlin`, puis `./gradlew :shared:desktopTest` une fois.
- [ ] **Step 4 :** entrée `CHANGELOG.md` mise à jour pour l'itération (aperçu, thèmes, logo, totaux).
- [ ] **Step 5 : commit.** `feat: live preview in the guest list PDF creator`
