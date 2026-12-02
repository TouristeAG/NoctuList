# Créateur de PDF Guestlist

Date : 2026-12-01 · Statut : en attente d'approbation.
Maquette validée : https://claude.ai/artifact/7ujbTcvAX1cL1qki1MwRLU (source :
`webform/theme.css` pour les couleurs).

## 1. Objectif

Depuis Admin, Dashboard, sous la carte « Décompte POS », l'admin génère une guestlist en PDF pour
une soirée ou une période : qui a le droit d'entrer, avec combien de +1, et jusqu'à quand. Le PDF
sert à la porte, imprimé ou à l'écran. Il doit être sobre, lisible, et dans le style du site.

## 2. Décisions validées

| Sujet | Décision |
|---|---|
| Emplacement | Nouvelle carte sous `PosAccountingReportEntryCard` dans `DashboardScreen`, qui ouvre un écran de réglages comme le décompte POS. |
| Plateformes | Desktop et Android. |
| Types de profils | Invités temporaires, invités permanents, bénévoles : trois cases indépendantes. |
| Rangs | Visible si « bénévoles » est coché. Filtre par rang : Nova, Galaxie, Orion, Vétéran, Spécial. |
| Bénévoles listés | Seulement celles et ceux qui ont le droit guestlist, pas tout le rang. |
| Entrées uniques | Réglage « Inclure les bénévoles avec des entrées uniques ». Si activé, second réglage « Afficher le nombre d'entrées restantes ». |
| Lieu | Tous les lieux ou un seul. |
| Date | Une soirée ou une période. Par défaut une seule liste pour toute la période. |
| Accès partiels | Réglage « Inclure les accès sur une partie de la période », activé par défaut. Désactivé : seules les personnes autorisées sur toute la période restent. |
| +1 | On affiche ce qu'il y a dans NoctuList, sans plafond. |
| Hors NoctuList | Ajout manuel de personnes, enregistrées sur l'appareil. Type : invité, bénévole, ou type personnalisé (texte libre). |
| Retirer, remettre | L'admin peut décocher des personnes de la liste avant de générer. |
| Colonne Type | « Bénévole » sans le rang. Invité permanent : « Invité ». Invité temporaire : « Liste · {nom de la liste} ». Hors NoctuList : le type saisi. |
| Cases à cocher | Réglage, désactivé par défaut. Sans cases, les +1 s'écrivent « +1 », « +2 ». |
| Fond topographie | Réglage, activé par défaut. |
| PDF sombre | Réglage, désactivé par défaut. |
| Couleurs | Thème Sunset Mist du site, clair et sombre. Police Nunito. |
| Mentions | Aucune mention de marque. Pied de page : numéro de page seulement. |

## 3. Non-objectifs

- Pas de synchronisation des personnes hors NoctuList ni des réglages entre appareils.
- Pas d'écriture dans Firebase, Google Sheets ou Room : la fonction ne fait que lire.
- Pas de téléphone ni d'e-mail dans le PDF.
- Pas de QR ni de validation d'entrée.
- Pas de prévision au-delà des données connues : un droit qui dépend de shifts pas encore saisis
  (un Galaxie du mois suivant, par exemple) n'apparaît pas.

## 4. Anti-objectifs

- Une personne absente de la liste alors qu'elle entre aujourd'hui avec l'app, ou l'inverse.
- Un PDF chargé : cartes, pastilles, bandeaux, légendes. La maquette allégée fait foi.
- Des textes à tournure artificielle ou avec tirets cadratins dans l'interface et le PDF.

## 5. Approches

1. **Modèle de mise en page partagé, deux peintres fins (retenue).** Le code commun construit la
   liste, la pagine et produit des pages faites de primitives (texte, trait, rectangle, polyligne)
   en points PDF. Desktop les dessine avec OpenPDF (`PdfContentByte`), Android avec
   `android.graphics.pdf.PdfDocument` (`Canvas`). Chaque plateforme fournit seulement la mesure du
   texte et le dessin. Avantage : même rendu des deux côtés, règles et pagination testables sans
   PDF. Coût : un petit jeu de primitives à écrire.
2. **Deux moteurs indépendants, comme le décompte POS.** Simple à démarrer, mais la mise en page
   (fond, colonnes, pagination, mode sombre) serait écrite deux fois et divergerait.
3. **HTML converti en PDF.** Proche de la maquette, mais aucun moteur HTML commun fiable sur les
   deux plateformes.

Choix de l'auteur du document, pas du propriétaire : approche 1.

## 6. Règles de la liste

Tout se calcule dans un objet pur en `commonMain` (proposé : `data/guestlist/GuestListPdfBuilder`),
à partir de `guests`, `volunteers`, `jobs`, `jobTypeConfigs`, des réglages et de l'heure de
génération. Fuseau Europe/Zurich, décalage de jour `SettingsManager.getDateChangeOffsetHours()`,
comme `GuestListOccupancy`.

**Période.** `[début, fin]` en jours de soirée. Une soirée seule : début = fin.

**Invités permanents** (`!isTemporaryGuest && !isVolunteerBenefit`). Toujours valables sur toute la
période. Lieu : `venueName` ; la valeur technique « BOTH » vaut tous les lieux. +1 : `invitations`.

**Invités temporaires** (`isTemporaryGuest`). Présents si `temporaryEventDate` tombe dans la
période. Lieu : `temporaryVenueName`, vide = tous les lieux. Type : « Liste · `temporaryArtistName` ».
+1 : `invitations`. Sur une période de plusieurs jours, leur accès est partiel : validité
« Seulement {jour} ». Remarques : noms des accès (`temporaryAccessIdSet()` résolus via
`VenueAccessCatalog`).

**Bénévoles**. Le champ `isActive` enregistré n'est pas lu, car le contrôle à l'entrée ne le lit
pas non plus. Les droits sont évalués **soirée par soirée** : pour chaque jour de
la période, `BenefitCalculator` est appelé à deux heures de cette soirée, 23:59:59 du jour civil
et la fin du jour de soirée (décalage compris), avec tous les shifts déjà saisis, futurs compris.
Le calcul par soirée est nécessaire : l'accès Nova d'un shift n'existe que le jour du shift
(`calculateNovaBenefit`), donc un calcul « à l'heure de génération » oublierait les bénévoles du
soir même sur une liste préparée la veille. Les deux heures : un jour compte si l'une des deux
donne l'accès, et le +1 est le plus haut des deux. La fin du jour de soirée seule tombe dans le
mois suivant le dernier soir du mois et perdrait l'accès Galaxie que l'entrée accorde encore ce
soir-là. (Choix de l'auteur du document, à confirmer par le propriétaire.)
- Un jour compte si `GuestListOccupancy.hasGuestListAccess` est vrai avec un avantage actif
  (`isActive`), en lisant `activeBenefits` et pas seulement `benefits`.
- Tous les jours de la période : toute la période, validité vide.
- Une partie des jours : accès partiel. Validité : « Seulement {jour} » pour un jour, « Jusqu'au
  {jour} » ou « Dès le {jour} » pour une suite au bord de la période, sinon la liste des jours
  (« 11.12, 13.12 »).
- Aucun jour : absent, sauf entrées uniques ci-dessous.
- Entrées uniques : bénévole sans aucun jour d'accès dans la période (avant le filtre de rang) et avec
  `futureEventEntriesRemaining > 0` (évalué à l'heure de génération). Présent seulement si le
  réglage est activé. Validité : « {n} entrées restantes », ou rien si l'affichage est désactivé.
  Non concerné par le réglage des accès partiels. (Choix de l'auteur.)
- Filtre de rang : rang de l'avantage qui donne l'accès ce jour-là. Étoile (ancien rang) est rangé
  avec Nova. Un bénévole passe le filtre si au moins un de ses jours d'accès vient d'un rang coché.
- +1 : `GuestListOccupancy.friendInvitesFromBenefit`, valeur la plus haute parmi ses jours d'accès.
- Lieu : tous les lieux.

**Entrées miroir.** Les `Guest.isVolunteerBenefit` sont ignorés : le bénévole est déjà listé.

**Hors NoctuList.** Nom, +1, remarque, type. Présents si leur case est cochée. Toute la période.

**Filtre de lieu.** Avec un seul lieu choisi, restent les personnes de ce lieu et celles valables
partout (« BOTH », lieu vide, bénévoles, hors NoctuList). (Choix de l'auteur.)

**Entrée déjà validée.** Un invité temporaire dont l'entrée a déjà servi reste listé. (Choix de
l'auteur.)

**Accès partiels désactivés.** Toute ligne dont la validité est partielle est retirée.

**Exclusions manuelles.** Appliquées en dernier, par identifiant stable (id bénévole, `nanoId`
invité, id local pour les ajouts).

**Nom et tri.** Libellé = `"$name $lastNameAbbreviation".trim()` pour tous. Les profils stockent un prénom et une initiale (`name` + `lastNameAbbreviation`,
« Camille A. »). Le PDF affiche ce libellé et trie dessus, sans tenir compte des accents ni de la
casse. Il n'y a pas de nom de famille complet à mettre en gras : le libellé entier est en gras.

**Totaux.** Personnes, +1, bénévoles, invités (tout ce qui n'est pas bénévole), calculés sur la
liste finale.

## 7. Écran de réglages

Même structure que `PosAccountingReportScreen` : réglages, résumé en direct (nombre de personnes
et de +1), bouton « Générer », puis un dialogue pour ouvrir, partager, enregistrer. `PosReportPreviewDialog` prend un
`PosAccountingReport` et ne se réutilise pas tel quel : en faire un jumeau ou le généraliser.
`PosReportExportBridge` ne dépend que d'un fichier et se réutilise.

La carte du Dashboard a la même visibilité que la carte « Décompte POS ».

Sections :
1. **Soirée** : titre libre, lieu, mode « Soirée » ou « Période », dates.
2. **Qui** : trois cases de types, rangs, entrées uniques et leur affichage, accès partiels.
3. **Personnes** : liste complète issue des règles, avec recherche et case par ligne pour retirer
   ou remettre. Bouton « Ajouter une personne » (nom, +1, type, remarque). Les types déjà saisis
   sont proposés.
4. **Mise en page** : regroupement (A-Z avec lettres de séparation, ou par type), densité (aérée,
   compacte), cases à cocher, lignes vides en fin de liste (0, 5, 10, 20), fond topographie, PDF
   sombre avec une ligne d'aide : « Prévu pour l'écran, consomme beaucoup d'encre à l'impression. »

**Mémorisation locale** (clé d'appareil via `SettingsManager`, JSON, jamais synchronisé) : tous les
réglages sauf le titre, les dates et les exclusions ; les personnes hors NoctuList avec leur case.

**Textes.** `shared/src/commonMain/composeResources/values*` pour les 7 langues. Le PDF est écrit
dans la langue de l'app.

## 8. Document PDF

A4 portrait. Marges 46 pt côtés, 44 pt haut, 40 pt bas. Nunito depuis
`composeResources/font` (400, 600, 700, 800), embarquée dans le PDF. C'est nouveau dans le dépôt : les moteurs POS
utilisent Helvetica et `SANS_SERIF` sans police embarquée.

- **Page 1** : « Guestlist » (34 pt, 800), titre de la soirée dessous, à droite le lieu, la
  période, « Générée le … ». Une ligne de totaux : « 41 personnes · 24 +1 · 19 bénévoles · 22 invités ».
- **Pages suivantes** : rappel court « Guestlist · {titre} » et lieu, période.
- **Colonnes** : [case], Nom, Type, +1, Validité, Remarques. En-têtes en petites capitales grises,
  trait plein dessous. Lignes séparées par un trait fin. Pas de fond alterné.
- **Type** : « Bénévole » en couleur primaire, 700. Les autres en gris.
- **Séparateurs** : lettre (A-Z) ou nom de section avec le nombre de personnes (par type), en
  couleur primaire, jamais seuls en bas de page.
- **Fin** : lignes vides selon le réglage. Pied de page « 1 / 2 » à droite.
- **Hauteur de ligne** : 26 px aérée, 21 px compacte, à l'échelle de la maquette (794 px de large).
- **Texte trop long** : coupé avec points de suspension, une ligne par personne.

Couleurs (reprises de `webform/theme.css`) :

| Rôle | Clair | Sombre |
|---|---|---|
| Fond | `#ffffff` | `#0a1018` |
| Texte | `#151b23` | `#dce7f3` |
| Texte secondaire | `#3d4a57` | `#b9c9d9` |
| Texte discret | `#667788` | `#8799ab` |
| Trait fin | `rgba(102,119,136,.24)` | `rgba(135,153,171,.22)` |
| Trait fort | `#becbd8` | `#334353` |
| Primaire | `#e84a2a` | `#ffb59f` |

**Fond topographie.** Lignes de niveau vectorielles tracées derrière le contenu : champ de bruit
(`SimplexNoise3D`, déjà en `commonMain`) découpé en 11 niveaux, contours extraits par marching
squares, couleur selon le niveau parmi `--topo-0` à `--topo-3` du thème, opacité propre à chaque couleur
multipliée par 0,75 en clair et 0,6 en sombre (plus discret que le site, pour la lisibilité).
`TopographicBackgroundCpu` ne fait pas d'extraction de contours : c'est du code nouveau. Graine différente par page, fixe pour un rendu reproductible.

## 9. Laissé au constructeur

- Noms exacts des fichiers, classes et clés de réglages.
- Forme précise des primitives de dessin et de l'interface de mesure du texte.
- Pas de la grille du bruit et épaisseur des lignes, à régler à l'œil contre la maquette.
- Largeurs de colonnes en points, à partir de la maquette.
- Généraliser `PosReportExportBridge` ou en créer un jumeau.

## 10. Tests

- Règles de la liste : chaque cas du § 6 (accès complet, partiel, hors période, shift du soir même
  sur une liste générée la veille, entrées uniques,
  filtre de rang, lieu, miroirs ignorés, exclusions, accès partiels désactivés, totaux).
- Pagination : séparateur jamais orphelin, lignes vides, changement de densité.
- Rendu : un PDF est produit sur desktop avec et sans fond, clair et sombre, et contient le bon
  nombre de pages.
- Vérification manuelle par le propriétaire en session de test desktop, puis sur Android.

## 11. Avenant du 2026-12-02 (retours du propriétaire après essai)

Demandes du propriétaire, puis choix de l'auteur pour ce qu'elles laissent ouvert.

| Demande | Décision |
|---|---|
| Aperçu à droite | Sur écran large (≥ 900 dp), l'écran se coupe en deux : réglages à gauche, aperçu en direct à droite, avec navigation entre les pages. Sur téléphone, un bouton « Aperçu » l'ouvre en plein écran. L'aperçu dessine les mêmes pages que le PDF. (Seuil et bouton téléphone : choix de l'auteur.) |
| Colonne Validité | Retirée quand aucune ligne n'a de texte de validité. Sa largeur va à Remarques. |
| Ordre des colonnes | Avec cases : [case], Nom, +1, Type, Validité, Remarques. |
| Sans cases à cocher | Plus de colonne +1 : le nom s'écrit « Camille A. (+1) », la parenthèse en graisse normale et couleur secondaire. La largeur libérée va au Nom. |
| Ligne de totaux illisible | Remplacée par des phrases. Ligne 1 : « 3 personnes sur la liste : 1 bénévole et 2 invités » ; s'il n'y a qu'une catégorie : « 3 bénévoles sur la liste » ou « 3 invités sur la liste » ; liste vide : « Personne sur la liste ». Ligne 2, seulement s'il y a des +1 : « 1 accompagnant possible, soit 4 entrées au maximum ». Même texte dans le résumé de l'écran. (Formulation : choix de l'auteur.) |
| Logo de l'association | Réglage « Logo de l'association », activé par défaut, que l'association peut désactiver ; absent s'il n'y a pas de logo (`SettingsManager.getInstitutionLogoPng()`). Logo à gauche du titre en page 1, hauteur 40 pt, largeur proportionnelle, 90 pt au plus. Aussi en tête du décompte POS, desktop et Android, avec le même réglage mémorisé. (Position : choix de l'auteur.) |
| Second logo | Pour les soirées avec une association partenaire : réglage « Second logo », désactivé par défaut, avec un bouton pour choisir une image. L'image est enregistrée sur l'appareil et reste disponible d'une fois à l'autre, sans nouvel envoi ; on peut la remplacer ou la retirer. Elle s'affiche à droite du premier logo, même hauteur, 8 pt d'écart, et seule si le premier logo est désactivé. Guestlist seulement, pas le décompte POS. (Placement et portée : choix de l'auteur.) |
| Thèmes de couleurs | Sous la mise en page : thèmes « Clair » et « Sombre » fournis (rendu actuel, non modifiables), plus des thèmes personnels créés par copie, nommés, modifiables et supprimables, enregistrés sur l'appareil. Six couleurs par thème : Fond, Titre, Texte, Accent, Lignes, Topographie. Le réglage « PDF sombre » disparaît au profit du choix du thème ; un ancien réglage sombre devient le thème « Sombre ». La ligne d'aide sur l'encre s'affiche pour tout thème à fond foncé. |

Dérivation d'un thème personnel vers la palette : si ses six couleurs sont exactement celles de « Clair » ou de « Sombre » (copie non modifiée), on utilise la palette de ce thème fourni, à l'identique. Sinon : texte secondaire = Texte mélangé à 18 % vers le Fond ; texte discret = 38 % ; trait fort = Lignes ; trait fin = Lignes à 45 % d'opacité ; topographie = [Accent 30 %, Topographie 34 %, Accent 22 %, Topographie 42 %], puis × 0,75 si le fond est clair, × 0,6 s'il est foncé (luminance < 0,4). Les thèmes fournis gardent exactement leurs palettes actuelles ; « Titre » y vaut la couleur du texte.

## 12. Avenant du 2026-12-02 : colonnes et type affiché

Demandes du propriétaire : mettre plusieurs colonnes de personnes pour éviter les longues listes
(150 personnes = 5 pages en 1 colonne) ; et un réglage on/off pour afficher ou non le type de chaque
personne, valable pour toutes les dispositions, car toutes les structures ne veulent pas le montrer.
Essais validés par le propriétaire sur une maquette (150 personnes : 3 pages en 2 colonnes, 2 en 3).

| Réglage | Décision |
|---|---|
| Colonnes | 1, 2 ou 3. Par défaut 2. Mémorisé sur l'appareil. |
| Afficher le type | Activé par défaut. Mémorisé sur l'appareil. |

**1 colonne** : le tableau actuel (§ 8 et § 11), inchangé.

**2 colonnes** : pas d'en-têtes de colonnes. Fiche par personne :
- ligne 1 : [case] nom et « (+n) » à gauche ; type à droite, taille 7,5 (« Bénévole » en couleur
  primaire, gras ; les autres en texte secondaire) ;
- ligne 2, seulement s'il y a une validité ou une remarque : « validité · remarque » en petit
  (7,2), couleur discrète, retrait de 8 pt, coupé avec « … » à la largeur de la colonne ;
- hauteur 15 pt sur une ligne, 23 pt sur deux ; séparateur de lettre 16 pt.

**3 colonnes** : pas d'en-têtes. Une ligne de 14 pt par personne :
- [case], puis un symbole de type, puis le nom en gras 8,5 suivi de « +n » ;
- symboles : ● bénévole (couleur primaire), ◆ liste temporaire, ★ ajouté à la main, aucun pour un
  invité permanent ; une légende d'une ligne sous les totaux, en page 1 ;
- validité partielle abrégée à droite en couleur primaire, gras 7 : un jour « sam. » (jour court),
  une suite jusqu'à un jour « → 12.12 », depuis un jour « 12.12 → », plusieurs jours « 11.12, 13.12 »
  coupé si besoin, entrées uniques « 2 entr. » ;
- remarques et noms des listes temporaires non affichés ; séparateur de lettre 15 pt.

**Règles communes aux colonnes**
- Largeur : contenu de la page divisé en n colonnes, 18 pt d'écart, trait vertical fin au milieu
  de chaque écart.
- Ordre : de haut en bas dans une colonne, puis la suivante (lecture comme un annuaire).
- Une personne n'est jamais coupée entre deux colonnes ; un séparateur n'est jamais le dernier
  élément d'une colonne.
- Regroupement par type : titres de section dans la colonne, comme les lettres.
- Cases à cocher : petite case devant chaque personne ; les +1 restent en texte (« +2 »).
- Lignes vides : à la suite, en fin de liste, de la hauteur d'une ligne simple.
- L'aperçu suit le réglage (même mise en page).

**Type masqué (toutes dispositions)**
- 1 colonne : pas de colonne Type ; sa largeur va aux Remarques.
- 2 colonnes : pas de type à droite.
- 3 colonnes : pas de symboles ni de légende.
- Totaux : seulement les personnes, sans répartition (« 150 personnes sur la liste »), et la ligne
  des accompagnants inchangée.
- Regroupement « Par type » indisponible : le choix est masqué dans l'écran et la liste est en A-Z.
  (Choix de l'auteur : les titres de section révéleraient le type.)
- Les validités, remarques et +1 restent affichés.
