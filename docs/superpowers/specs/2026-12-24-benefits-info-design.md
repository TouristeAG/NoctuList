# Avantages bénévoles dans NoctuSpace (éditeur riche dans l'app)

Branche `feature/benefits-info`, depuis le `main` local (f672f74c8). Design validé par le
propriétaire le 2026-12-24. Lire aussi : 2026-11-10-volunteer-portal-design.md,
2026-11-22-volunteer-certificate-design.md, 2026-12-20-portal-clean-style-design.md.

## 1. Intention

L'association a un document qui explique les avantages bénévoles (règlement, rangs, ce qu'on
gagne et comment). Aujourd'hui il vit ailleurs (Word, Google Docs, PDF) et les bénévoles ne le
voient pas. L'admin doit pouvoir écrire ou coller ce document dans l'app, et les bénévoles le
lire dans NoctuSpace, juste sous leur QR code.

L'éditeur doit ressembler à Google Docs (gras, italique, tailles, couleurs, listes, tableaux) et
accepter un copier-coller depuis Word, Google Docs ou un PDF en gardant la mise en forme.
L'interface ne parle jamais du collage.

Le propriétaire demande aussi d'améliorer au passage l'éditeur des attestations : il passe sur le
même moteur.

## 2. Objectifs, non-objectifs, anti-objectifs

Objectifs
- Réglages > NoctuSpace : interrupteur « Afficher les avantages bénévoles » et bouton
  « Modifier le texte » (même schéma que l'attestation).
- Éditeur dans l'app (Compose), desktop et Android, avec tableaux, collage riche, annuler et
  rétablir, raccourcis clavier.
- Le texte se synchronise entre les appareils comme le modèle d'attestation.
- NoctuSpace : lien « Avantages bénévoles » sous le bouton QR de la carte Avantages, qui ouvre
  le document dans une fenêtre du portail.
- L'éditeur d'attestation gagne le collage riche, annuler et rétablir, les raccourcis et la
  nouvelle barre d'outils.

Non-objectifs
- Pas d'images dans le document (celles collées depuis Word ou Google Docs sont souvent des
  liens locaux ou temporaires).
- Pas de texte par langue : un seul document pour tout le monde.
- Pas de tableaux, couleurs ni listes numérotées dans l'attestation : le PDF du serveur ne sait
  pas les imprimer, et le changer demande un déploiement des functions. Possible plus tard.
- Pas de sélection qui traverse un tableau : chaque tableau est un bloc à part.
- Pas de cellules fusionnées, pas de listes imbriquées (aplaties au premier niveau).
- Le lien n'apparaît pas dans les espaces invités (permanents ou temporaires).

Anti-objectifs (échec même si ça marche)
- Un éditeur web ou un onglet de navigateur : refusé par le propriétaire (« pas optimal »).
- Un texte collé illisible en mode sombre (noir sur fond sombre) ou qui casse le style des looks
  NoctuSpace-Temps.
- Toute mention du collage dans l'interface.
- Un texte qui sonne IA (pas de tiret cadratin, pas de sous-titres inutiles).
- Une attestation qui perd une fonction existante (variables, accords, aperçu, langues).

## 3. Approches

1. **Éditeur web** (contenteditable, WebView sur Android, navigateur sur ordinateur) : meilleur
   collage, mais refusé par le propriétaire.
2. **Chromium embarqué** dans l'app ordinateur : éditeur dans la fenêtre, collage fidèle, mais
   environ 150 Mo par installeur et un risque sur les builds de release. Écarté.
3. **Éditeur Compose dans l'app**, construit sur compose-rich-editor (rc10, déjà utilisé par
   l'attestation). **Choisi par le propriétaire.** La bibliothèque n'a ni tableaux, ni annuler, ni
   collage riche : on les construit autour d'elle.

## 4. Ce que voit l'admin

### Réglages
Dans la page NoctuSpace des réglages, sous le bloc de l'attestation : un interrupteur
« Afficher les avantages bénévoles » et un bouton texte « Modifier le texte » (utilisable même
interrupteur éteint). Activer l'interrupteur sans texte enregistré ouvre l'éditeur.

### Éditeur
Même coque que l'éditeur d'attestation : plein écran sous 600 dp, sinon grande fenêtre arrondie.
En haut, le titre « Avantages bénévoles » et les boutons Annuler et Enregistrer. Puis la barre
d'outils, puis la page (colonne centrée, largeur de lecture, fond surface).

Barre d'outils (une ligne qui passe à la ligne sur écran large, défile de côté sur téléphone) :
- Annuler, Rétablir.
- Style : Titre, Sous-titre, Texte, Petit (préréglages de taille et de graisse sur tout le
  paragraphe).
- Taille : 12, 14, 16, 18, 20, 24, 28, 32.
- Gras, Italique, Souligné, Barré.
- Couleur du texte : « Par défaut » et une petite palette (dont l'orange #D33D1B).
- Alignement gauche, centre, droite, justifié.
- Liste à puces, liste numérotée.
- Lien (petite fenêtre : texte et adresse ; http, https, mailto et tel seulement).
- Tableau ▾ : « Insérer un tableau » (grille de choix lignes × colonnes, jusqu'à 8 × 8). Quand le
  curseur est dans un tableau : ajouter une ligne au-dessus ou en dessous, une colonne à gauche
  ou à droite, supprimer la ligne ou la colonne, ligne d'en-tête (oui/non), supprimer le tableau.

Raccourcis : ⌘/Ctrl + B, I, U ; ⌘/Ctrl + Z ; ⌘/Ctrl + Maj + Z et Ctrl + Y ; Tab et Maj + Tab
passent d'une case à l'autre (Tab dans la dernière case ajoute une ligne, comme Google Docs).

Fermer avec des changements non enregistrés demande confirmation (comme l'attestation). Un
document trop gros (plus de 400 000 caractères JSON, même limite que l'attestation) refuse
l'enregistrement avec un message.

### Collage (jamais mentionné dans l'interface)
- Gardé : titres (en taille et gras), gras, italique, souligné, barré, tailles, couleurs, listes à
  puces et numérotées, liens, alignement, tableaux (avec la ligne d'en-tête et les largeurs de
  colonnes relatives).
- Enlevé : polices, fonds et surlignages, images, styles cachés de Word (mso-*, commentaires
  conditionnels, `<o:p>`), classes, scripts.
- Le noir, le blanc et les gris (couleurs peu saturées) deviennent la couleur par défaut.
- Les tailles sont ramenées à la grille de l'éditeur : la taille la plus fréquente du texte collé
  devient 16, les autres gardent leur rapport et prennent la valeur de la grille la plus proche.
- Cellules fusionnées : séparées, le contenu dans la première case.
- Listes imbriquées : aplaties au premier niveau.
- Depuis un PDF (texte brut le plus souvent) : les lignes d'un même paragraphe sont recollées,
  une ligne vide ou une ligne qui commence par une puce ou « 1. » commence un nouveau
  paragraphe ou un élément de liste.
- Coller un tableau dans une case de tableau : le contenu devient du texte (pas de tableau dans
  un tableau).

## 5. Le document

Modèle commun `portal/info/InfoDoc.kt` (kotlinx.serialization, clés courtes) :

```
InfoDoc(v = 1, blocks: List<InfoBlock>)
InfoBlock(t = "p" | "table",
          // paragraphe
          align: L|C|R|J, list: none|bullet|number, runs: List<InfoRun>,
          // tableau
          header: Boolean, widths: List<Float>, rows: List<List<InfoCell>>)
InfoCell(paras: List<InfoBlock>)           // paragraphes seulement
InfoRun(text, b, i, u, s, size: Int?, color: "#rrggbb"?, link: String?)
```

Stockage : comme le modèle d'attestation, le JSON vit dans un fichier
(`benefits_info.json`), les Preferences ne gardent qu'un marqueur. Deux clés de réglages
d'institution synchronisées : `volunteer_portal_benefits_info_enabled` et
`volunteer_portal_benefits_info_doc`. Un JSON illisible reçu d'un autre appareil ne remplace
jamais un bon document.

## 6. Publication et règles

- Le service du portail publie `orgs/{orgId}/portalInfo/benefits` = `{ json, updatedAt }` quand
  l'option est active et le document non vide, et le supprime une fois sinon (même règle de hash
  que `publishCertificate`). Le JSON est une chaîne : Firestore n'accepte pas les tableaux de
  tableaux.
- Le document `portalBranding/default` gagne `benefitsInfo: true|false`, pour que le portail
  sache s'il doit afficher le lien sans tenter une lecture refusée.
- Règles v28 :
  `match /orgs/{orgId}/portalInfo/{docId}` → `get` si `portalOn(orgId)`, `docId == 'benefits'`
  et la session est celle d'un bénévole : `isPortalUser()` avec `volunteerPortal/{uid}` existant,
  ou `isPortalGoogleUser(orgId)` avec `volunteerPortal/{portalUidOf(orgId)}` existant. Aucune
  écriture client. `NOCTULIST_RULES_VERSION` passe de 27 à 28 (fichier et constante Kotlin).
- À la prochaine version : publier le site, les règles 28 (et les functions si elles ont changé)
  sur les deux projets.

## 7. NoctuSpace

- Carte Avantages d'un bénévole : sous le bouton « Mon QR code » (ou à sa place s'il n'y a pas
  de QR), un lien discret (`tile-link`) « Avantages bénévoles », seulement si
  `branding.benefitsInfo === true`.
- Clic : lecture de `portalInfo/benefits`, puis fenêtre du portail (`openSheet`) avec le titre
  « Avantages bénévoles » et le document rendu.
- Rendu par un nouveau module `portal-richdoc.js` qui construit le DOM avec `el()` (jamais
  `innerHTML`) : titres (paragraphes dont tout le texte fait au moins 20 et est gras → h3/h4),
  listes, liens (`target=_blank`, `rel=noopener`), tableaux dans un conteneur qui défile de
  côté. Tailles en `rem` relatives à 16.
- Les couleurs restent lisibles : en thème sombre, une couleur trop sombre est éclaircie (même
  teinte) jusqu'à un contraste suffisant.
- Styles dans `portal.css` sur les jetons existants, pour suivre les looks NoctuSpace-Temps.
- Libellé dans les 9 langues du portail (fr, en, es, de, it, zh-Hant, zh-Hans, hi, la).
- Nouveau fichier de site : l'ajouter à `GuestFormSiteBundle.files` et à la copie suivie dans
  `composeResources/files/webform` ; monter les versions de cache (service worker et `?v=`).

## 8. L'attestation sur le nouveau moteur

- Même barre d'outils partagée, configurée avec ce que le PDF imprime : gras, italique,
  souligné, ses 4 tailles, alignement, puces, plus ses outils (variables, accord) et Annuler /
  Rétablir.
- Collage riche par le même chemin, puis ramené au modèle `CertParagraph` : gras, italique,
  souligné, taille la plus proche des 4, alignement, puces. Une liste numérotée garde son numéro
  en texte (« 1. »). Un tableau devient une ligne de texte par rangée.
- Raccourcis clavier et annuler/rétablir sur tous les blocs du modèle et dans la fenêtre de
  relecture d'une attestation.
- Rien ne change dans le JSON du modèle ni côté serveur.

## 9. Comment le collage est intercepté (choix du constructeur)

- compose-rich-editor fournit son propre `LocalClipboardManager` à son champ et délègue
  `getText()` au gestionnaire extérieur. On fournit autour de chaque éditeur un gestionnaire
  qui, sur `getText()`, lit le presse-papiers riche de la plateforme, insère le contenu nous-mêmes
  et renvoie `null` (le champ n'insère alors rien). `hasText()` délègue sans effet, sinon le menu
  contextuel déclencherait un collage. Le raccourci, le menu clic droit et la barre Android
  passent tous par `getText()`.
- Lecture du presse-papiers (`expect`/`actual`) : HTML, puis RTF (desktop, via `RTFEditorKit`,
  pour Pages, TextEdit, Acrobat), puis texte brut. Android : `htmlText` du clip, sinon
  `Html.toHtml` d'un texte stylé, sinon texte.
- Insertion à la position du curseur : un caractère marqueur privé est inséré au curseur, l'état
  est relu en modèle, coupé au marqueur, le fragment est inséré, puis l'état est réécrit et le
  curseur placé après le contenu collé. Un fragment avec tableau coupe le segment de texte en
  deux autour des tableaux.
- L'éditeur tient une liste de segments : texte (un `RichTextState`) ou tableau (une grille de
  `RichTextState`). Il y a toujours un segment de texte avant et après chaque tableau ; les
  segments vides disparaissent à l'enregistrement.
- Annuler/rétablir : pile d'instantanés du document entier (100 au plus), prise après une pause
  de frappe ou à chaque action de la barre, restaurée en réécrivant chaque segment.

## 10. Tests

- Unitaires (commonTest) : conversion du collage sur des exemples réalistes (Google Docs avec
  tableau, Word Mac et Windows avec listes mso, LibreOffice, texte brut de PDF), aller-retour
  modèle ↔ HTML de l'éditeur, normalisation des tailles et des couleurs, conversion vers
  l'attestation.
- Desktop : RTF → modèle ; test de rendu de l'éditeur (captures pour le propriétaire).
- Portail : test site-unit du rendu du document (pas d'`innerHTML`, liens filtrés).
- Règles : lecture par un bénévole, refus pour un invité, un autre org, une écriture.

## 11. Laissé au constructeur

Noms exacts des fichiers et des composants, palette exacte, aspect de la grille d'insertion de
tableau, seuil d'éclaircissement des couleurs en thème sombre, heuristique précise de recollage
des lignes de PDF. Ces décisions suivent le kit admin harmonisé pour l'aspect de l'app et
le style épuré du portail.
