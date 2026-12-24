# Avantages bénévoles dans NoctuSpace : plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Un document « Avantages bénévoles » écrit dans un éditeur riche de l'app (tableaux, collage
riche, annuler), synchronisé, publié et lu par les bénévoles dans NoctuSpace ; l'éditeur
d'attestation passe sur le même moteur.

**Architecture:** Un modèle commun `InfoDoc` (paragraphes + tableaux) est la vérité. L'éditeur Compose
découpe le document en segments (texte = un `RichTextState` de compose-rich-editor, tableau = grille
de `RichTextState`) et convertit chaque segment par HTML. Le collage est intercepté via
`LocalClipboardManager`, lu en HTML/RTF/texte sur la plateforme, converti en `InfoBlock` puis inséré
au curseur. Le service du portail publie le JSON dans `portalInfo/benefits` ; le portail le rend en DOM.

**Tech Stack:** Kotlin 2.0.21, Compose Multiplatform 1.7.3, compose-rich-editor 1.0.0-rc10,
kotlinx.serialization, Firestore rules v2, JS modules du site (pas de framework), node:test.

**Spec:** `docs/superpowers/specs/2026-12-24-benefits-info-design.md`

## Global Constraints

- Aucune nouvelle dépendance Gradle ou npm.
- Texte d'interface : pas de tiret cadratin, pas de sous-titre inutile, rien sur le collage.
- Chaînes de l'app dans les 7 dossiers `values`, `values-fr`, `values-es`, `values-hi`, `values-la`,
  `values-zh-rCN`, `values-zh-rTW` (sinon le test de parité échoue).
- Libellé du portail dans 9 langues : fr, en, es, de, it, zh-Hant, zh-Hans, hi, la.
- Taille max du JSON du document : 400 000 caractères (comme `CertificateEditorModel.MAX_TEMPLATE_CHARS`).
- Grille des tailles : 12, 14, 16, 18, 20, 24, 28, 32 ; corps = 16.
- Règles Firestore : `NOCTULIST_RULES_VERSION = 28` (en-tête de `firebase/firestore.rules` et constante
  `NOCTULIST_FIRESTORE_RULES_VERSION`).
- Liens acceptés : `http:`, `https:`, `mailto:`, `tel:` ; tout autre lien est retiré (texte gardé).
- Git : `/usr/bin/git`, pas de ligne Co-Authored-By, ne jamais committer `*.dylib`, `.DS_Store`,
  `.claude/`, `guides/`.
- Gradle : jamais `--stop`. Compilation desktop `:shared:compileKotlinDesktop`, tests
  `:shared:desktopTest --tests <classe>`. Android : `caffeinate -i ./gradlew :shared:compileDebugKotlinAndroid
  --no-daemon -Pkotlin.compiler.execution.strategy=in-process -Dorg.gradle.jvmargs=-Xmx10g`, une tâche à la fois.
- Tests du site : `cd firebase/tests && npm run test:site`. Tests des règles : seulement sur une copie
  aux ports décalés si un émulateur du propriétaire tient 8080/9099/9199.

## Review Focus

1. Coller alors que du texte est sélectionné remplace la sélection (pas d'insertion à côté). Test : tâche 5.
2. Coller au tout début, à la fin, dans un élément de liste ou dans un éditeur vide place le contenu
   au bon endroit et le curseur juste après. Test : tâche 5.
3. Un seul ⌘Z après un collage ou une insertion de tableau rend exactement le document d'avant. Test : tâche 6.
4. Texte noir collé puis lu en thème sombre du portail reste lisible ; un lien `javascript:` collé
   n'arrive jamais dans le DOM. Tests : tâches 2 et 13.
5. Ouvrir le menu contextuel ou la barre Android (qui appelle `hasText()`) ne colle rien. Test : tâche 5.

---

### Task 1: Modèle `InfoDoc`

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/info/InfoDoc.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/info/InfoDocTest.kt`

**Interfaces:**
- Produces:
  - `enum class InfoAlign { L, C, R, J }`, `enum class InfoList { NONE, BULLET, NUMBER }`
  - `data class InfoRun(text: String, b: Boolean=false, i: Boolean=false, u: Boolean=false, s: Boolean=false, size: Int?=null, color: String?=null, link: String?=null)`
  - `data class InfoBlock(t: String = "p", align: InfoAlign = L, list: InfoList = NONE, runs: List<InfoRun> = [], header: Boolean = false, widths: List<Float> = [], rows: List<List<InfoCell>> = [])` with `isTable`, `isBlank` (paragraph with no visible text ; table with no text in any cell)
  - `data class InfoCell(paras: List<InfoBlock> = [])`
  - `data class InfoDoc(v: Int = 1, blocks: List<InfoBlock> = [])` with `toJson(): String`, `isEmpty(): Boolean`, `companion parse(json: String): InfoDoc?`, `const val MAX_JSON_CHARS = 400_000`, `fun cleaned(): InfoDoc` (drops blank paragraphs at start/end and blank tables, merges adjacent runs with identical style)
  - `object InfoLinks { fun safe(url: String?): String? }` (keeps http/https/mailto/tel, trims, else null)
- All serializable with `encodeDefaults = false`, `ignoreUnknownKeys = true`, `explicitNulls = false`.

- [ ] **Step 1: Write failing tests** `roundTripsParagraphAndTable`, `parseRejectsGarbage` (`parse("{x")` is null), `cleanedDropsBlankEdgesAndMergesRuns`, `safeLinkFilter` (`safe("javascript:alert(1)") == null`, `safe(" https://a.ch ") == "https://a.ch"`, `safe("mailto:a@b.ch")` kept), `emptyDocIsEmpty`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*InfoDocTest'` → FAIL (unresolved).
- [ ] **Step 3:** Implement `InfoDoc.kt` with the interfaces above.
- [ ] **Step 4:** Same command → PASS.
- [ ] **Step 5:** Commit `Benefits info: InfoDoc model`.

### Task 2: Conversion du collage (HTML et texte brut → `InfoBlock`)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/HtmlTokens.kt` (tolerant tokenizer: tags, attributes, `style` declarations, entities, comments incl. Word conditional comments; extracted from the regexes and entity table of `CertificateDocHtml`)
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichPaste.kt`
- Create fixtures: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/components/richdoc/PasteFixtures.kt` (Google Docs with `<b id="docs-internal-guid">` wrapper, spans `font-weight:700`, `font-size:11pt`, `color:#000000`, and a 3×3 `<table>` with `<colgroup>`; Word Mac and Word Windows with `MsoNormal`, `MsoListParagraph`, `mso-list:l0 level1`, `<![if !supportLists]>` bullets `·` and `1.`, `<o:p>`, `MsoTitle`; LibreOffice `<h1>`, `<ol>`, `<font color>`; a merged cell `colspan="2"`; text copied from a PDF with hard line breaks, a `•` list and a blank line)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/components/richdoc/RichPasteTest.kt`

**Interfaces:**
- Consumes: Task 1 types, `InfoLinks.safe`.
- Produces:
  - `object RichPaste { fun fromHtml(html: String): List<InfoBlock>; fun fromPlainText(text: String): List<InfoBlock>; val SIZE_GRID: List<Int> = listOf(12,14,16,18,20,24,28,32) }`
  - `object RichColors { fun normalize(css: String?): String? }` (`#rrggbb` or null ; null for black, white and any colour whose HSL saturation < 0.15 or lightness > 0.92 or < 0.12 ; accepts `#rgb`, `#rrggbb`, `rgb()`, `rgba()` with alpha ≥ 0.5, the 16 CSS basic names)

Rules the tests pin (from the spec): headings `h1`/`MsoTitle` → runs bold at grid size ≥ 24, `h2` → 20 bold, `h3` → 18 bold; the most frequent run size of the fragment maps to 16 and other sizes keep their ratio then snap to the nearest grid value; fonts, backgrounds, images, classes dropped; `colspan`/`rowspan` cells split, content in the first cell; nested lists flattened; table `widths` = relative col widths summing to 1 (equal when absent); PDF text: lines joined with a space unless the line is blank, the next starts with `•`, `-`, `–`, `◦`, `*` or `\d+[.)]`, or the line ends with `.`, `:`, `!`, `?` and is shorter than 60 % of the longest line.

- [ ] **Step 1: Write failing tests:** `googleDocsKeepsBoldSizesAndTable` (table 3×3, header false, body size 16 from 11pt, bold run kept, `#000000` → null colour), `wordBulletsAndNumbersBecomeLists` (no `·` or `1.` left in the text, `InfoList.BULLET` and `InfoList.NUMBER`), `wordTitleBecomesBigBold`, `libreOfficeHeadingsAndFontColor` (`<font color="#c9211e">` kept as `#c9211e`), `mergedCellsAreSplit` (row gets 2 cells, second empty), `javascriptLinkIsDropped` (text kept, `link == null`), `imagesAndStylesAreDropped`, `pdfTextReflows` (3 paragraphs + 2 bullet items from the fixture), `greyAndBlackBecomeDefault` (`normalize("rgb(51,51,51)") == null`, `normalize("#D33D1B") == "#d33d1b"`).
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*RichPasteTest'` → FAIL.
- [ ] **Step 3:** Implement `HtmlTokens.kt`, `RichPaste.kt`, `RichColors` (stack-based walk over tokens; block tags `p div li h1-h6 tr td th table ul ol br`; Word list detection by `mso-list` in style or `MsoListParagraph` class, kind from the ignored marker text).
- [ ] **Step 4:** Same command → PASS.
- [ ] **Step 5:** Commit `Benefits info: rich paste conversion`.

### Task 3: Pont entre `InfoBlock` et l'HTML de l'éditeur

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/InfoDocHtml.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/richdoc/InfoDocHtmlTest.kt`

**Interfaces:**
- Consumes: Task 1, Task 2 tokenizer.
- Produces: `object InfoDocHtml { fun toEditorHtml(paragraphs: List<InfoBlock>): String; fun fromEditorHtml(html: String): List<InfoBlock> }` (paragraphs only; `<ul>/<ol><li>`, `<p style="text-align">`, `<b><i><u><s>`, `<span style="font-size:Npx;color:#rrggbb">`, `<a href>`; reads rc10 output such as `color: rgba(r, g, b, 1.0)` and `font-size: 16.0px`). Empty paragraphs are written as `<p><br></p>` so the editor keeps them.

- [ ] **Step 1: Write failing tests:** `roundTripThroughRichTextState` (doc → `toEditorHtml` → `RichTextState().setHtml` → `toHtml()` → `fromEditorHtml` equals the cleaned doc, for bold, italic, underline, strike, size 24, colour `#d33d1b`, link, centered paragraph, bullet and numbered items), `emptyParagraphSurvives`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*InfoDocHtmlTest'` → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** PASS.
- [ ] **Step 5:** Commit `Benefits info: editor HTML bridge`.

### Task 4: Lecture du presse-papiers par plateforme

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichClipboard.kt`
- Create: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichClipboard.desktop.kt`
- Create: `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/components/richdoc/RtfToInfo.kt`
- Create: `shared/src/androidMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichClipboard.android.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/richdoc/RtfToInfoTest.kt`

**Interfaces:**
- Produces:
  - `data class ClipContent(val html: String? = null, val rtf: String? = null, val text: String? = null)` with `fun toBlocks(rtfReader: ((String) -> List<InfoBlock>)?): List<InfoBlock>` (html → `RichPaste.fromHtml`, else rtf → reader, else text → `RichPaste.fromPlainText`)
  - `fun interface RichClipboardReader { fun read(): ClipContent? }`
  - `@Composable expect fun rememberRichClipboardReader(): RichClipboardReader`
  - `expect fun rtfToBlocks(): ((String) -> List<InfoBlock>)?` (desktop: `RtfToInfo::convert`; Android: null)
  - Desktop: AWT system clipboard, flavors `text/html;class=java.lang.String` (`DataFlavor.allHtmlFlavor`), `text/rtf` as InputStream, `DataFlavor.stringFlavor`.
  - Android: `LocalContext` → `ClipboardManager.primaryClip.getItemAt(0)`: `htmlText`, else `Html.toHtml(text as Spanned, TO_HTML_PARAGRAPH_LINES_INDIVIDUAL)`, else `coerceToText`.
  - `object RtfToInfo { fun convert(rtf: String): List<InfoBlock> }` via `javax.swing.text.rtf.RTFEditorKit` into a `DefaultStyledDocument`, walking paragraph elements (bold, italic, underline, strike, size pt→px, foreground colour through `RichColors`, alignment).

- [ ] **Step 1: Write failing test** `rtfBoldItalicSizeAndAlignment` on a small hand-written RTF string (`{\rtf1\ansi{\fonttbl\f0 Helvetica;}{\colortbl;\red211\green61\blue27;}\qc\b Titre\b0\par\ql\i texte\i0 \cf1 orange\par}`).
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*RtfToInfoTest'` → FAIL.
- [ ] **Step 3:** Implement the four files.
- [ ] **Step 4:** PASS, then `./gradlew :shared:compileKotlinDesktop` and the Android compile (Global Constraints) succeed.
- [ ] **Step 5:** Commit `Benefits info: platform clipboard readers`.

### Task 5: Interception du collage et insertion au curseur

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichPasteClipboard.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichSplice.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/richdoc/RichSpliceTest.kt`

**Interfaces:**
- Consumes: Tasks 1-4.
- Produces:
  - `class RichPasteClipboard(outer: ClipboardManager, reader: RichClipboardReader, onPaste: (ClipContent) -> Boolean) : ClipboardManager` — `getText()`: reads `reader`, returns null when `onPaste` handled it, else `outer.getText()`; `hasText()` and `setText()` delegate to `outer` with no read of `reader`.
  - `@Composable fun RichPasteScope(onPaste: (ClipContent) -> Boolean, content: @Composable () -> Unit)` providing `LocalClipboardManager`.
  - `object RichSplice { const val MARK = '\uE000'; fun split(state: RichTextState): Pair<List<InfoBlock>, List<InfoBlock>>; fun write(state: RichTextState, before: List<InfoBlock>, inserted: List<InfoBlock>, after: List<InfoBlock>) }` — `split` removes the selection, inserts `MARK` at the caret, reads `fromEditorHtml`, cuts at the mark (the paragraph holding it is split in two, list and alignment kept on both halves) ; `write` sets the HTML with a mark after `inserted`, then removes that mark and puts the caret there. When the first inserted block is a plain paragraph it merges into the paragraph before the caret, and the last one merges with the text after the caret (Google Docs behaviour).

- [ ] **Step 1: Write failing tests:** `pasteReplacesSelection`, `pasteAtStartEndAndInEmpty`, `pasteInsideListItemKeepsList`, `caretEndsAfterPastedText`, `hasTextNeverReadsRichClipboard` (reader counts calls: 0 after `hasText()`), `getTextReturnsNullWhenHandled`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*RichSpliceTest'` → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** PASS.
- [ ] **Step 5:** Commit `Benefits info: paste interception and splice`.

### Task 6: Modèle de l'éditeur (segments, tableaux, annuler)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichDocEditorModel.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichHistory.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/richdoc/RichDocEditorModelTest.kt`

**Interfaces:**
- Consumes: Tasks 1, 3, 5.
- Produces:
  - `class RichHistory<T>(max: Int = 100) { fun record(snapshot: T); fun undo(current: T): T?; fun redo(current: T): T?; val canUndo; val canRedo }` (record ignores a snapshot equal to the last one).
  - `sealed interface DocSegment { class Text(val state: RichTextState); class Table(val rows: SnapshotStateList<SnapshotStateList<RichTextState>>, header: MutableState<Boolean>, widths: SnapshotStateList<Float>) }`
  - `data class CellRef(val segment: Int, val row: Int, val col: Int)`
  - `class RichDocEditorModel(initial: InfoDoc)` with `segments: SnapshotStateList<DocSegment>`, `var active: RichTextState?`, `var activeCell: CellRef?`, `fun toDoc(): InfoDoc` (cleaned), `fun load(doc: InfoDoc)`, `fun changeKey(): String`, `fun checkpoint()` (records a snapshot), `fun undo()`, `fun redo()`, `fun paste(target: RichTextState, blocks: List<InfoBlock>)` (tables split the text segment; in a cell, tables flatten to one paragraph per row with cells joined by two spaces), `fun insertTable(rows: Int, cols: Int)`, `fun addRow(below: Boolean)`, `fun addColumn(right: Boolean)`, `fun removeRow()`, `fun removeColumn()`, `fun toggleHeader()`, `fun removeTable()`, `fun nextCell(backwards: Boolean): RichTextState?` (Tab past the last cell adds a row). Invariant: a `Text` segment before and after every `Table`.

- [ ] **Step 1: Write failing tests:** `insertTableSplitsTextAtCaret`, `rowAndColumnEditing` (widths stay summing to 1), `removeTableMergesSurroundingText`, `undoAfterPasteRestoresPreviousDocInOneStep`, `undoAfterInsertTable`, `redoReappliesChange`, `blankSegmentsDroppedOnSave`, `tabInLastCellAddsRow`, `tablePastedInCellBecomesText`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*RichDocEditorModelTest'` → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** PASS.
- [ ] **Step 5:** Commit `Benefits info: editor model with tables and history`.

### Task 7: Barre d'outils partagée, éditeur de texte et fenêtre (sans tableaux)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichToolbar.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichTextActions.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichDocEditor.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/benefits/BenefitsInfoEditorDialog.kt`
- Modify: the 7 `strings.xml`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/components/richdoc/RichDocEditorRenderTest.kt` (PNG written to `$RICHDOC_RENDER_DIR` when set; same scene setup as `CatalogRenderTest`, runBlocking + `ImageComposeScene` with the test coroutine interceptor)

**Interfaces:**
- Consumes: Tasks 1-6.
- Produces:
  - `data class RichToolbarConfig(styles: Boolean, sizes: List<Int>?, strike: Boolean, colors: Boolean, numbered: Boolean, links: Boolean, tables: Boolean)` with `BENEFITS` (everything) and `CERTIFICATE` (no styles, sizes = null so the caller gives its own size menu, no strike, colours, numbered, links, tables).
  - `@Composable fun RichToolbar(state: RichTextState?, config: RichToolbarConfig, wrap: Boolean, canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit, onAction: () -> Unit, modifier: Modifier = Modifier, sizeMenu: @Composable () -> Unit = {}, tableMenu: @Composable () -> Unit = {}, extra: @Composable () -> Unit = {})` (`onAction` lets the model checkpoint after each toolbar action).
  - `object RichTextActions` : bold/italic/underline/strike toggles, `setSize(state, px)`, `size(state): Int`, `setColor(state, hex: String?)`, `setStyle(state, InfoStyle)` with `enum class InfoStyle(px: Int, bold: Boolean) { TITLE(28,true), SUBTITLE(20,true), BODY(16,false), SMALL(13,false) }` applied to every paragraph the selection touches, `align`, lists, `setLink(state, text, url)`.
  - `fun Modifier.richShortcuts(state: () -> RichTextState?, onUndo, onRedo, onAction): Modifier` (⌘/Ctrl B, I, U, Z, Shift+Z, Ctrl+Y).
  - `@Composable fun RichDocEditor(model: RichDocEditorModel, modifier: Modifier)` (page column, max width 820 dp, text segments with `RichPasteScope`).
  - `@Composable fun BenefitsInfoEditorDialog(initial: InfoDoc, onSave: (InfoDoc) -> Unit, onDismiss: () -> Unit)` (Dialog shell copied from `CertificateEditorDialog`: full screen under 600 dp, else 96 % × 94 %, max 1600 dp ; Esc/back = Annuler ; leave check when `toDoc()` differs ; save refused with `benefits_info_too_large` above `MAX_JSON_CHARS`).
  - Strings (fr shown, all 7 locales): `benefits_info_enabled` « Afficher les avantages bénévoles », `benefits_info_edit` « Modifier le texte », `benefits_info_title` « Avantages bénévoles », `benefits_info_too_large` « Le texte est trop long pour être enregistré. », `richdoc_undo` « Annuler », `richdoc_redo` « Rétablir », `richdoc_style_title` « Titre », `richdoc_style_subtitle` « Sous-titre », `richdoc_style_body` « Texte », `richdoc_style_small` « Petit », `richdoc_size` « Taille », `richdoc_strike` « Barré », `richdoc_color` « Couleur du texte », `richdoc_color_default` « Par défaut », `richdoc_numbered` « Liste numérotée », `richdoc_link` « Lien », `richdoc_link_text` « Texte », `richdoc_link_url` « Adresse », `richdoc_link_remove` « Retirer le lien ». Reuse `certificate_bold`, `certificate_italic`, `certificate_underline`, `certificate_align_*`, `certificate_bullets`, `cancel`, save and leave strings of the certificate editor.

- [ ] **Step 1: Write the render test** `rendersEditorDesktopAndPhone` (1280×800 and 390×844, sample doc with title, bold, colour, list, link) asserting the scene renders without exception and writing PNGs.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*RichDocEditorRenderTest'` → FAIL (unresolved).
- [ ] **Step 3:** Implement the five files and strings.
- [ ] **Step 4:** `RICHDOC_RENDER_DIR=<scratchpad> ./gradlew :shared:desktopTest --tests '*RichDocEditorRenderTest'` → PASS ; look at the PNGs ; send them to the owner (checkpoint promised before tables).
- [ ] **Step 5:** Commit `Benefits info: rich editor and toolbar`.

### Task 8: Tableaux dans l'éditeur

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichTableBlock.kt`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/richdoc/RichTableMenu.kt`
- Modify: `RichDocEditor.kt`, `BenefitsInfoEditorDialog.kt`, the 7 `strings.xml`
- Test: extend `RichDocEditorRenderTest` with `rendersTableDesktopAndPhone`

**Interfaces:**
- Consumes: Task 6 table operations, Task 7 toolbar `tableMenu` slot.
- Produces: `@Composable fun RichTableBlock(model, segmentIndex, table: DocSegment.Table)` (hairline grid, header row bold on a tinted background, column weights from `widths`, min cell width 96 dp, horizontal scroll when it does not fit, Tab / Shift+Tab through `model.nextCell`) ; `@Composable fun RichTableMenu(model)` (insert grid picker up to 8×8 showing « 3 × 4 » ; cell actions enabled only with `activeCell`).
  Strings: `richdoc_table` « Tableau », `richdoc_table_insert` « Insérer un tableau », `richdoc_row_above` « Ligne au-dessus », `richdoc_row_below` « Ligne en dessous », `richdoc_col_left` « Colonne à gauche », `richdoc_col_right` « Colonne à droite », `richdoc_row_remove` « Supprimer la ligne », `richdoc_col_remove` « Supprimer la colonne », `richdoc_header_row` « Ligne d'en-tête », `richdoc_table_remove` « Supprimer le tableau ».

- [ ] **Step 1:** Add `rendersTableDesktopAndPhone` (doc with a 3×4 table with header).
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run with `RICHDOC_RENDER_DIR` → PASS ; check PNGs.
- [ ] **Step 5:** Commit `Benefits info: tables in the editor`.

### Task 9: L'attestation sur le nouveau moteur

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/certificate/CertificatePaste.kt`
- Modify: `CertificateBlockEditors.kt` (`CertificateTextToolbar` → `RichToolbar(config = CERTIFICATE, sizeMenu = { SizeMenu(state) })`; `CertificateTextArea` wrapped in `RichPasteScope` and `richShortcuts`), `CertificateEditorModel.kt` and `CertificateReviewModel.kt` (a `RichHistory<Map<key, html>>`, `checkpoint()`, `undo()`, `redo()`, `paste(state, blocks)`), `CertificateEditorDialog.kt`, `CertificateReviewDialog.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/ui/certificate/CertificatePasteTest.kt`, existing `CertificateDocHtmlTest`, `CertificateEditorModelTest`, `CertificateReviewDialogTest`

**Interfaces:**
- Consumes: Tasks 2, 5, 6 (`RichHistory`), 7.
- Produces: `object CertificatePaste { fun toCertParagraphs(blocks: List<InfoBlock>): List<CertParagraph> }` (b/i/u kept, strike/colour/link dropped, size → nearest `CertSize` by px 12/16/20/28, `NUMBER` items → bullet false with « n. » prefix, tables → one paragraph per row with cells joined by two spaces) ; the paste inserts through `RichSplice` with `CertificateDocHtml.toHtml` for the inserted part.

- [ ] **Step 1: Write failing tests** `numberedListKeepsNumbersAsText`, `tableRowsBecomeLines`, `sizesSnapToFour`, `colorsAndLinksDropped`, plus `undoRestoresBlockText` in `CertificateEditorModelTest`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*Certificate*'` → new tests FAIL, old ones PASS.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** `./gradlew :shared:desktopTest --tests '*Certificate*'` → all PASS ; variables and agreements still insert (existing tests).
- [ ] **Step 5:** Commit `Certificate editor: shared toolbar, rich paste, undo and shortcuts`.

### Task 10: Réglage, stockage et synchronisation

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/data/sync/BenefitsInfoStore.kt` (copy of `CertificateTemplateStore`, file `benefits_info.json`, `installBenefitsInfoBridge(platformContext)` called next to `installCertificateTemplateBridge` in `InstitutionLogoStore.kt`)
- Modify: `PlatformFileManager.kt` + desktop + Android actuals (`saveBenefitsInfoJson(json: String?)`, `readBenefitsInfoJson(): String?`), `InstitutionSettings.kt` (`VOLUNTEER_PORTAL_BENEFITS_INFO_ENABLED = "volunteer_portal_benefits_info_enabled"`, `VOLUNTEER_PORTAL_BENEFITS_INFO_DOC = "volunteer_portal_benefits_info_doc"`, in both key sets next to the certificate keys), `SettingsManager.kt` (`isVolunteerPortalBenefitsInfoEnabled()`, `setVolunteerPortalBenefitsInfoEnabled(Boolean)`, `volunteerPortalBenefitsInfo(): InfoDoc?`, `saveVolunteerPortalBenefitsInfo(InfoDoc)`, read/write of both keys in the institution sync with the "unreadable never replaces a good one" rule), `EventManagerViewModel.kt` (`volunteerPortalBenefitsInfoEnabled: StateFlow<Boolean>`, `setVolunteerPortalBenefitsInfoEnabled`, `volunteerPortalBenefitsInfo(): InfoDoc`, `hasSavedBenefitsInfo()`, `saveVolunteerPortalBenefitsInfo(doc)`, each like its certificate twin incl. `republishVolunteerPortal()`), `SyncSettingsBindings.kt` (`volunteerPortalBenefitsInfoEnabled`, `onVolunteerPortalBenefitsInfoEnabledChange`, `benefitsInfoEditor: BenefitsInfoEditorHost`), `SyncOnlinePage.kt` (`BenefitsInfoOptions(b, canEdit)` right after `CertificateOptions`, same layout ; switching on with no saved doc opens the editor)
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/data/sync/BenefitsInfoSettingsTest.kt` (use the storage fake of existing SettingsManager tests)

**Interfaces:**
- Consumes: Task 1, Task 7 dialog.
- Produces: `VolunteerPortalHost.benefitsInfoEnabled(): Boolean = false`, `VolunteerPortalHost.benefitsInfo(): InfoDoc? = null`, implemented in the view model host next to `certificateEnabled()`.

- [ ] **Step 1: Write failing tests** `syncValueRoundTrips`, `unreadableRemoteDocIsIgnored`, `enabledDefaultsToFalse`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*BenefitsInfoSettingsTest'` → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** PASS ; `:shared:compileKotlinDesktop` and the Android compile succeed.
- [ ] **Step 5:** Commit `Benefits info: setting, storage and sync`.

### Task 11: Publication pour le portail

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/portal/VolunteerPortalService.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/portal/VolunteerPortalServiceTest.kt`

**Interfaces:**
- Consumes: Task 10 host functions.
- Produces: `INFO_COLLECTION = "portalInfo"`, `BENEFITS_DOC = "benefits"`, `private suspend fun publishBenefitsInfo(hashes)` called in `publishAll` after `publishCertificate` (doc `{ json, updatedAt }` when `benefitsInfoActive()` = enabled and doc not empty ; deleted once otherwise, hash key `"$orgId#benefits"`), `"benefitsInfo" to benefitsInfoActive()` in `publishBranding`, delete in `unpublishAll`, `"$orgId#benefits"` kept out of the QR hash filter like `certificateKey`.

- [ ] **Step 1: Write failing tests** `publishesBenefitsInfoWhenOn` (doc `portalInfo/benefits` has `json` parsable by `InfoDoc.parse`, branding `benefitsInfo == true`), `removesItWhenOffOrEmpty` (branding false, doc gone), `unchangedDocIsNotRewritten`.
- [ ] **Step 2:** `./gradlew :shared:desktopTest --tests '*VolunteerPortalServiceTest'` → new tests FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** All `VolunteerPortalServiceTest` PASS.
- [ ] **Step 5:** Commit `Benefits info: publish to the portal`.

### Task 12: Règles Firestore v28

**Files:**
- Modify: `firebase/firestore.rules` (header version 28 ; new `match /orgs/{orgId}/portalInfo/{docId}` after `portalBranding`), the Kotlin constant `NOCTULIST_FIRESTORE_RULES_VERSION` (28) and every bundled copy of the rules the app ships (find with `grep -rl "NOCTULIST_RULES_VERSION = 27"`)
- Test: `firebase/tests/rules/portal-benefits-info.test.mjs`

**Interfaces:** rule body from the spec §6.

- [ ] **Step 1: Write failing tests:** volunteer password session with `volunteerPortal/{uid}` reads ; linked Google volunteer reads ; guest with only `guestPortal/{uid}` refused ; portal off refused ; other docId refused ; any client write refused ; unverified e-mail refused.
- [ ] **Step 2:** Run the rules test (on a port-shifted copy if the owner's emulator holds the ports) → FAIL.
- [ ] **Step 3:** Implement the rule and the version bumps.
- [ ] **Step 4:** Whole rules suite PASS (no regression).
- [ ] **Step 5:** Commit `Rules 28: volunteers read the benefits document`.

### Task 13: NoctuSpace : lien et fenêtre

**Files:**
- Create: `webform/portal-richdoc.js` (pure: `richDocTree(doc, { dark })` → `{ tag, attrs, text, children }` nodes; no DOM, no Firebase)
- Modify: `webform/portal.js` (import with `?v=benefits-1`; after `qrButton()` in `benefitsTile()`, a `tile-link` button `t("benefitsInfo")` when `branding?.benefitsInfo === true` and `activeKind === "volunteer"`; click → `getDoc(orgs/{orgId}/portalInfo/benefits)`, `JSON.parse(json)`, `openSheet(t("benefitsInfo"), render(tree))` where `render` maps nodes with `el()`), `webform/portal.css` (`.richdoc` rules on existing tokens: headings, lists, `.richdoc-table` in an `overflow-x:auto` wrapper, hairline borders, header row tint), `webform/portal-i18n.js` (`benefitsInfo` in 9 languages: fr « Avantages bénévoles », en « Volunteer benefits », es « Ventajas para voluntarios », de « Vorteile für Freiwillige », it « Vantaggi per i volontari », zh-Hant « 志工福利 », zh-Hans « 志愿者福利 », hi « स्वयंसेवक लाभ », la « Commoda voluntariorum »), `webform/portal-sw.js` (`portal-v29` and the new file in its list), `GuestFormSiteBundle.kt` (add `"portal-richdoc.js"` after `"portal-certificate.js"`), the tracked copy under `shared/src/commonMain/composeResources/files/webform/`
- Test: `firebase/tests/site-unit/portal-richdoc.test.mjs`

**Interfaces:**
- Consumes: published JSON (Task 11), branding flag.
- Produces: `export function richDocTree(doc, opts)`; `export function readableColor(hex, dark)` (same hue, lightness raised until WCAG contrast ≥ 4.5 against `#111` in dark, lowered against `#fff` in light).

- [ ] **Step 1: Write failing tests:** `paragraphsListsAndHeadings` (runs ≥ 20 px all bold → `h3`), `tableInScrollWrapper`, `unsafeLinkNeverRendered` (`javascript:` → plain text node, safe link gets `target=_blank` and `rel=noopener`), `darkModeLightensDarkColors` (`readableColor("#1a237e", true)` contrast ≥ 4.5 on `#111`), `garbageDocGivesEmptyTree`.
- [ ] **Step 2:** `cd firebase/tests && npm run test:site` → FAIL.
- [ ] **Step 3:** Implement the module, the link, the window, CSS, strings, cache bumps, bundle entry and tracked copy.
- [ ] **Step 4:** `npm run test:site` PASS (incl. `portal-sw.test.mjs`) ; `./gradlew :shared:desktopTest --tests '*GuestFormSiteBundleTest'` PASS.
- [ ] **Step 5:** Commit `NoctuSpace: volunteer benefits link and window`.

### Task 14: Vérification d'ensemble

- [ ] **Step 1:** `./gradlew :shared:compileKotlinDesktop`, then the Android compile, then `:shared:desktopTest` (whole suite, one Gradle call at a time) → all green ; record any pre-existing failure separately.
- [ ] **Step 2:** `cd firebase/tests && npm run test:site` and the rules suite → green.
- [ ] **Step 3:** Render tests with `RICHDOC_RENDER_DIR` : editor, table, phone ; look at every PNG.
- [ ] **Step 4:** Portal check in the browser pane on the local preview (only if no owner emulator holds the ports, else a port-shifted copy) : link visible for a volunteer, window opens, table scrolls on 375 px, dark mode readable, one NoctuSpace-Temps look.
- [ ] **Step 5:** `grep -rn "—"` on the new strings and site text → nothing ; `git status` shows no dylib, `.DS_Store`, `.claude/`, `guides/`.
- [ ] **Step 6:** Update the memory note for this feature (branch, state, what the owner still has to check: real paste from Word, Google Docs and a PDF on Mac and Android, deploy rules 28 + site at the next release).
