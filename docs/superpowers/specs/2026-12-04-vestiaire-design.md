# Mode Vestiaire

Date : 2026-12-04 · Statut : en attente d'approbation.

## 1. Objectif

Au vestiaire, le public reçoit une carte NFC qui porte un numéro imprimé, lié à son vêtement. Des
cartes se perdent régulièrement. Quand une carte perdue est remplacée, l'ancienne reste
physiquement valable : quelqu'un qui la retrouve peut récupérer la veste d'une autre personne lors
d'un autre événement.

Le mode Vestiaire ajoute un contrôle au moment du rendu. Le staff scanne la carte et l'app dit si
c'est bien la carte active de ce numéro, pour ce lieu. Une carte perdue ou remplacée est refusée.

Trois parties :

1. Un mode « Vestiaire » sur l'écran d'accueil, pour tout le monde : scan NFC à la chaîne.
2. Une page admin « Vestiaire » dans Catalogue et lieux : les cartes de chaque lieu.
3. Une catégorie POS « Vestiaire ».

Plateformes : desktop et Android, comme le reste de l'app.

## 2. Décisions validées par le propriétaire

| Sujet | Décision |
|---|---|
| Scan | NFC uniquement. Pas de caméra, pas de QR. |
| Résultat valide | Fond vert, coche animée comme au scanner billetterie, numéro affiché en très grand, lisible de loin. |
| Enchaînement | Aucun bouton « Suivant ». Retour automatique à l'attente après 10 s. Un nouveau scan pendant l'affichage remplace le résultat et rejoue l'animation, même si c'est la même carte. |
| Autres résultats | Rouge « carte désactivée » (ancienne carte remplacée), rouge « carte déclarée perdue », rouge « carte inconnue », orange « carte d'un autre lieu ». |
| Anciennes cartes | Jamais effacées lors d'un remplacement. Elles restent liées à leur numéro avec le statut désactivée, pour être reconnues au scan. |
| Déclarer une perte | Possible depuis le mode Vestiaire, par tout le monde, en tapant le numéro. Commentaire facultatif. |
| Annuler une perte | Possible depuis le Vestiaire et depuis l'admin (« refuser la perte »), tant que la carte n'a pas été remplacée. La carte redevient active. |
| Avertissement admin | En haut de la page admin Vestiaire, la liste des cartes perdues à refaire, avec date et commentaire. Une entrée disparaît quand une nouvelle carte est associée ou que la perte est refusée. |
| Page admin | Dans Catalogue et lieux. Liste des numéros par lieu avec leur carte NFC, filtre par lieu, ajout d'une plage de numéros (1 à 100 par exemple), remplacement de la carte d'un numéro. |
| Association à la chaîne | L'app dicte le numéro : « Scanne la carte n°1 ». L'admin prend la carte physique marquée 1 et la scanne, puis l'app passe au numéro suivant. Numéro de départ au choix, possibilité de sauter un numéro ou de revenir en arrière. |
| Inventaire | Dans les réglages du Vestiaire. On scanne toutes les cartes, l'app liste les numéros manquants. L'inventaire ne change jamais l'état d'une carte : pas de marquage en masse comme perdues. |
| Pas de scan au dépôt | L'app ne sait pas si une veste est déposée ou rendue. |
| Pas d'historique | Pas de journal des remplacements par numéro. |
| Hors ligne | Le scan et la déclaration de perte marchent sans réseau. |
| Droits | Aucun droit particulier pour le mode Vestiaire. La page de gestion est dans l'admin, donc protégée comme le reste de l'admin. |
| Retour sonore | Bip et vibration à chaque scan. |
| Emplacement du mode | Troisième carte sur l'écran d'accueil, à côté de Billetterie et POS. |
| Écran de scan | En haut à droite : bouton écran allumé et roue des réglages. En bas à droite : accès rapide au POS et bouton d'annonce. |
| Lieu | Choisi dans les réglages du Vestiaire, propre à l'appareil. |
| POS | Nouvelle catégorie « Vestiaire ». |

## 3. Non-objectifs

- Pas de suivi dépôt / rendu, pas de « veste déjà rendue ce soir ».
- Pas d'historique ni de journal d'audit.
- Pas de lien entre une carte de vestiaire et une personne (invité, bénévole).
- Pas de synchronisation Google Sheets des cartes.
- Pas d'écriture sur les cartes (NDEF). On ne lit que l'UID, comme partout dans l'app.
- Pas de nouveau matériel à gérer : on utilise les lecteurs déjà pris en charge (NFC du téléphone,
  lecteurs ACS en USB et Bluetooth sur Android, PC/SC sur desktop).

## 4. Anti-objectifs

- Une carte désactivée ou perdue ne doit jamais afficher du vert. En cas de doute entre plusieurs
  correspondances, voir la règle de priorité en 6.3.
- Le rendu d'une veste ne doit jamais demander un appui sur l'écran.
- Aucune « fausse perte » : seule une action volontaire d'une personne sur un numéro précis peut
  déclarer une carte perdue. L'inventaire et le scan ne modifient rien.
- Pas de textes qui sonnent artificiels, pas de tiret cadratin, pas de sous-titre qui répète le
  titre (règles habituelles du projet).

## 5. Approches étudiées

**A. Une fiche par numéro et par lieu (retenue).** La fiche contient la carte active, l'état de
perte et la liste des anciennes cartes. Deux appareils qui agissent sur deux numéros différents
ne s'écrasent pas, même hors ligne. Il ne peut pas y avoir deux cartes actives pour un numéro.
Un identifiant de fiche déterministe évite les doublons si deux appareils créent la même plage.

**B. Une fiche par carte physique.** Plus souple, mais l'unicité « une seule carte active par
numéro » ne tient que par discipline du client, et deux appareils hors ligne peuvent la casser.

**C. Tout dans la fiche du lieu.** Une seule écriture, mais chaque changement réécrit toute la
liste : une perte déclarée au vestiaire pendant que l'admin associe des cartes écrase l'un des
deux. La fiche du lieu est en plus écrite en continu par le compteur de personnes.

Le propriétaire a laissé le choix technique. A est retenue.

## 6. Conception

Les noms de code sont en anglais avec la racine `Cloakroom`. Les points marqués « choix » sont
des décisions de conception, pas des décisions du propriétaire.

### 6.1 Données

Une fiche = un numéro dans un lieu (`CloakroomCard`).

| Champ | Rôle |
|---|---|
| lieu | Référence au lieu, de la même manière que les produits POS et `getPosSelectedVenue` (nom du lieu, qui est aussi l'identifiant du document Firestore du lieu). |
| numéro | Entier positif, unique dans le lieu. |
| carte active | UID normalisé (`NfcUid.normalize`), ou vide si le numéro n'a pas encore de carte. |
| perte | Date de la déclaration et commentaire facultatif. Vide si la carte n'est pas déclarée perdue. |
| anciennes cartes | Liste de `{uid, date de désactivation, raison}`. Raison : remplacée ou perdue. |
| dates techniques | Création, mise à jour, comme les autres entités synchronisées. |

États d'un numéro, déduits des champs :

- **sans carte** : pas de carte active ;
- **active** : une carte active, pas de perte ;
- **perdue** : une carte active et une perte déclarée. La carte reste dans la fiche pour pouvoir
  être réactivée et pour être reconnue au scan.

Transitions :

| Action | Effet |
|---|---|
| Associer une carte à un numéro sans carte | La carte devient active. |
| Remplacer la carte d'un numéro actif | L'ancienne carte passe dans les anciennes cartes (raison : remplacée). |
| Déclarer perdue | Enregistre la date et le commentaire. La carte active ne change pas. |
| Annuler ou refuser la perte | Efface la date et le commentaire. |
| Associer une nouvelle carte à un numéro perdu | L'ancienne carte passe dans les anciennes cartes (raison : perdue), la perte est effacée. |
| Supprimer un numéro | Supprime la fiche et ses anciennes cartes, après confirmation. Ces cartes deviennent inconnues. |

Stockage (choix) :

- Room : nouvelle entité et nouvelle table, base en version 60 avec migration. La liste des
  anciennes cartes peut être une colonne JSON, comme `posItemsJson`.
- Firestore : nouvelle collection `orgs/{orgId}/cloakroomCards`, identifiant de document
  déterministe construit à partir du lieu et du numéro. À ajouter aux collections écoutées
  (`GitLiveFirestoreGateway`) et à `FirestoreChangeApplier`.
- Écritures par la file durable existante (`PendingRemoteWriteQueue`) et par le gateway, pour
  respecter le verrou de mise à jour obligatoire (`RequiredUpdateLock`).
- Les UID sont stockés en clair. Ce ne sont pas des données personnelles, contrairement aux
  cartes des invités et bénévoles.
- Si la page de gestion des lieux permet de renommer un lieu, le renommage doit suivre pour les
  cartes, comme il le fait (ou non) pour les produits POS. À vérifier par la personne qui
  construit, et à aligner sur le comportement existant.

Deux appareils sur le même numéro (choix). La synchronisation existante remplace la fiche
entière par la dernière écriture. Ici ça ne suffit pas : un téléphone resté hors ligne pourrait
remettre en service une carte déjà remplacée. Résultats attendus :

- Une perte déclarée depuis un appareil en retard s'applique à la carte active actuelle du
  numéro, pas à celle que l'appareil connaissait. Déclarer et annuler une perte n'écrivent donc
  que les champs de perte, jamais la carte active ni les anciennes cartes.
- Seuls l'association et le remplacement écrivent la carte active et les anciennes cartes.
- Une carte présente dans les anciennes cartes ne redevient jamais active par la
  synchronisation. Elle ne peut le redevenir que par une association volontaire (6.8).
- Une suppression de numéro gagne sur une déclaration de perte en retard : elle ne recrée pas la
  fiche. Une association faite en retard par un admin sur un numéro supprimé le recrée, parce
  que c'est une action volontaire.
- Ces règles ont leurs propres tests, y compris à l'arrivée d'un changement distant.

Organisations (choix) :

- Le Vestiaire n'existe que sur le backend Firebase, comme les sous-catégories POS. Sur le
  backend Google Sheets, la carte de l'accueil, la page admin et le bouton POS du Vestiaire ne
  sont pas affichés. La catégorie POS « Vestiaire » reste disponible sur les deux backends.
- Dans la vue « toutes les organisations », le Vestiaire reste lié à une seule organisation.
  Le lieu choisi dans les réglages enregistre aussi son organisation, le sélecteur affiche
  l'organisation à côté du lieu, et le scan comme les écritures ne concernent que les cartes
  de cette organisation. La page admin suit l'organisation active, comme la gestion des lieux.

### 6.2 Règles Firestore

- Aucun changement de règles n'est nécessaire (choix). La règle générale
  `match /orgs/{orgId}/{document=**}` autorise déjà les membres à lire et écrire une nouvelle
  collection. La version des règles reste à 23 et le propriétaire n'a rien à publier.
- La déclaration de perte vient de n'importe quel membre, donc l'écriture ouverte aux membres
  est le comportement voulu.
- Ajouter un test émulateur qui le prouve pour `cloakroomCards` : un membre lit et écrit, un
  non-membre est refusé.

### 6.3 Résolution d'un scan

Fonction pure : (cartes de l'organisation, lieu sélectionné, UID scanné) → verdict. La
comparaison passe par `NfcUid.matches`, parce qu'un même badge peut être lu en 4 ou 7 octets
selon le lecteur.

Si plusieurs fiches correspondent, on garde le premier cas dans cet ordre (choix) :

1. carte active d'un numéro perdu du lieu sélectionné → **déclarée perdue** ;
2. carte active d'un numéro du lieu sélectionné → **valide** ;
3. ancienne carte d'un numéro du lieu sélectionné → **désactivée** ;
4. carte active, perdue ou ancienne d'un autre lieu → **autre lieu** ;
5. rien → **inconnue**.

Le cas 1 passe avant le cas 2 pour respecter le premier anti-objectif.

UID complet. Le type des cartes du vestiaire n'est pas connu (le propriétaire ne les a pas sous
la main), donc on construit pour le cas le plus exigeant : des UID de 7 octets. Sur Mac, le
lecteur PC/SC demande d'abord 4 octets (`WIRED_GET_UID_APDU_VARIANTS`). Une carte à UID de 7
octets y est donc lue tronquée, et deux cartes d'un même lot peuvent partager ces 4 octets. Une
ancienne carte pourrait alors être prise pour la carte active d'un autre numéro.

- Le Vestiaire lit et enregistre l'UID complet sur toutes les plateformes, au scan comme à
  l'association, sans changer la lecture utilisée pour les cartes des invités et des bénévoles.
- Si un lecteur ne peut rendre que 4 octets, une lecture qui correspond à plusieurs numéros ne
  donne jamais du vert : l'écran demande de représenter la carte.
- Ces deux points ont leurs tests. Des cartes à UID de 4 octets marchent sans rien de plus.

### 6.4 Écran de scan

```
┌──────────────────────────────────────────────────────────┐
│ ←  Vestiaire · Groove                         [☀]  [⚙]  │
│                                                          │
│                          ✓                               │
│                                                          │
│                         3 7                              │
│                                                          │
│ [Carte perdue]                        [Annonce]  [POS]   │
│ ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓░░░░░░░░░░░░  (retour dans 10 s)  │
└──────────────────────────────────────────────────────────┘
```

- **Attente** : fond sombre du scanner billetterie, « Présente une carte ». L'état du lecteur
  est visible (lecteur non connecté, NFC désactivé), avec les messages déjà utilisés ailleurs.
- **Valide** : fond vert, coche avec l'animation à ressort du scanner billetterie, numéro en
  très grand. Le numéro doit occuper l'essentiel de la hauteur disponible.
- **Désactivée** : fond rouge, numéro barré, « Carte désactivée », et « Remplacée le … » ou
  « Perdue le … ».
- **Déclarée perdue** : fond rouge, numéro barré, « Carte déclarée perdue », le commentaire s'il
  existe, et un bouton « Réactiver » (avec confirmation).
- **Autre lieu** : fond orange, numéro, « Carte de {lieu} ».
- **Inconnue** : fond rouge, « Carte inconnue ».
- Tous les résultats disparaissent après 10 s. Un nouveau scan remplace le résultat en cours et
  rejoue l'animation d'entrée. Toucher le résultat revient tout de suite à l'attente (choix).
- Une barre fine en bas montre le temps restant (choix).
- Son : un bip court pour valide, un son différent pour les autres cas. Vibration sur Android.
  Il n'existe aucun code de son dans l'app aujourd'hui : il faut une petite abstraction
  commune avec une implémentation Android et une implémentation desktop.
- Écoute NFC par `NfcUidListenerEffect`, comme le POS, active en continu tant que l'écran est
  affiché et qu'aucune boîte de dialogue n'est ouverte.
- En haut à droite : `KeepScreenAwakeToggle` avec un nouvel espace `KeepAwakeSpace` propre au
  Vestiaire, puis la roue des réglages.
- En bas à droite : bouton d'annonce (`SendAnnouncementButton`, visible selon le même réglage
  que sur l'accueil billetterie) et bouton POS. Le bouton POS ouvre le POS, sur la catégorie
  Vestiaire si au moins un produit la porte (choix). Retour depuis le POS : on revient au
  Vestiaire.
- En bas à gauche : « Carte perdue » (choix d'emplacement : l'action doit être rapide pendant
  la soirée, sans passer par les réglages).
- Si aucun lieu n'est choisi : sélection du lieu avant le premier scan. Si un seul lieu a des
  cartes, il est choisi automatiquement. Si le lieu choisi n'a aucune carte : message qui
  renvoie vers Admin, Catalogue et lieux, Vestiaire.

### 6.5 Déclarer une carte perdue (mode Vestiaire)

Boîte de dialogue : numéro (clavier numérique), commentaire facultatif, bouton de validation.

- Numéro inexistant dans le lieu, numéro sans carte, ou déjà perdu : message clair, rien n'est
  écrit.
- Sous le formulaire, la liste des cartes actuellement perdues du lieu, chacune avec
  « Réactiver ».
- L'écriture est locale d'abord, puis synchronisée : ça marche hors ligne.

### 6.6 Réglages du Vestiaire

- Lieu (propre à l'appareil, nouvelle clé dans `SettingsManager`, sur le modèle du POS).
- Son activé ou non. Vibration activée ou non (Android).
- Garder l'écran allumé (ligne de réglage existante, nouvel espace).
- Inventaire.

### 6.7 Inventaire

- Porte sur le lieu sélectionné. On scanne les cartes une à une, avec le même retour visuel et
  sonore que le scan normal, sans attendre 10 s.
- Affiche un compteur « 62 sur 100 » et la liste des numéros manquants : les numéros à l'état
  actif dont la carte n'a pas été scannée. Les numéros déjà perdus ou sans carte sont listés à
  part.
- Les scans anormaux (désactivée, perdue, autre lieu, inconnue) sont signalés et listés.
- L'inventaire en cours est gardé sur l'appareil et survit à la fermeture de l'app.
  « Terminer l'inventaire » l'efface.
- L'inventaire n'écrit rien dans les cartes et n'est pas synchronisé.

### 6.8 Page admin « Vestiaire »

Nouvelle carte dans la section Catalogue et lieux (desktop : `DesktopManagementCard` dans
`SettingsScreen.desktop.kt`, Android : carte équivalente), qui ouvre une page comme la gestion
des lieux.

```
Vestiaire                                             [Groove ▾]

┌ Cartes à refaire ────────────────────────────────────────────┐
│ n°37 · Groove · perdue le 04.12 · « partie sans la rendre »  │
│                      [Associer une nouvelle carte] [Refuser] │
│ n°12 · Le Terreau · perdue le 29.11                          │
│                      [Associer une nouvelle carte] [Refuser] │
└──────────────────────────────────────────────────────────────┘

[Ajouter des numéros]  [Associer les cartes à la chaîne]

 1    04 A3 1F 22 9B 80      active                    [⋮]
 2    04 77 0C 22 9B 80      active                    [⋮]
 3    sans carte                                       [⋮]
 …
```

- **Avertissement** : toutes les cartes perdues, tous lieux confondus, avec le lieu, la date et
  le commentaire (choix : il ne suit pas le filtre, pour ne rien rater). Absent s'il n'y a
  aucune perte.
- **Filtre par lieu** pour la liste.
- **Liste** : numéro, UID lisible, état. Actions par numéro : remplacer la carte, déclarer
  perdue, refuser la perte, supprimer le numéro.
- **Ajouter des numéros** : de X à Y, pour le lieu filtré. Les numéros qui existent déjà sont
  ignorés. L'app propose ensuite l'association à la chaîne.
- **Association à la chaîne** : numéro de départ au choix, par défaut le premier numéro sans
  carte. Grand affichage « Scanne la carte n°N ». À chaque scan réussi : bip, puis passage au
  prochain numéro sans carte. Boutons « Passer » et « Précédent », et fin quand il n'y a plus
  de numéro sans carte ou sur « Terminer ».
- **Remplacer la carte d'un numéro** (depuis la liste ou depuis l'avertissement) : même écran
  d'attente de carte pour un seul numéro.
- **Saisie manuelle de l'UID** possible en plus du scan, avec le composant existant
  (`NfcUidComponents`), pour un admin sans lecteur.
- **Contrôles à l'association** (choix) :
  - la carte est déjà la carte active d'un autre numéro, dans n'importe quel lieu : refus avec
    le numéro et le lieu concernés ;
  - la carte est une ancienne carte d'un numéro : confirmation, puis elle est retirée des
    anciennes cartes de ce numéro et devient active sur le nouveau.

### 6.9 Accueil et navigation

- Troisième carte « Vestiaire » dans `WideWelcomeContent` et dans l'accueil téléphone.
- Nouveau drapeau racine côté desktop (`AppRootContent.desktop.kt`, `DesktopNavigationHolder`
  avec ses index de sauvegarde) et côté Android (`AppRootContent.kt`), avec la gestion du
  retour sur les deux plateformes.
- Sous-écrans du mode : scan, réglages, inventaire. Retour depuis le scan : écran d'accueil.
- L'écran reste allumé pendant tout le mode si le réglage est actif, inventaire compris.

### 6.10 Catégorie POS « Vestiaire »

- Nouvelle valeur `VESTIAIRE` dans `SalesCategory`, placée avant `OTHER`.
- Mettre à jour tous les `when` exhaustifs : icône (cintre, `Icons.Default.Checkroom`) et
  libellé dans `PosScreen`, les trois endroits de `SalesSheetItemManagementScreen`, couleurs et
  libellés de `PosStatsGraphs`, `PosDashboardStats`.
- Nouvelle chaîne `sales_category_*` dans les 7 langues.
- Vérifier `SheetsColumnContract` et la synchronisation Sheets : les catégories y sont stockées
  par nom.
- Les sous-catégories POS marchent pour la nouvelle catégorie comme pour les autres.

### 6.11 Compatibilité avec les anciennes versions

- Une ancienne version ignore la collection `cloakroomCards`.
- Une ancienne version ignore la catégorie `VESTIAIRE` à la lecture. Si un admin modifie et
  enregistre un produit Vestiaire depuis une ancienne version, la catégorie est perdue sur ce
  produit. Rien ne casse sur les anciens appareils, donc la mise à jour reste facultative
  (règle du propriétaire). À mentionner dans les notes de version.

### 6.12 Textes

Toutes les chaînes dans les 7 langues (en, fr, es, zh-TW, zh-CN, la, hi), dans les ressources
Compose partagées. Ton direct, phrases courtes, pas de tiret cadratin.

## 7. Tests

- Tests unitaires de la résolution d'un scan, avec tous les cas de 6.3, les UID en 4 et 7
  octets, et les correspondances multiples.
- Tests unitaires des transitions de 6.1 et des contrôles d'association de 6.8.
- Test unitaire du calcul de l'inventaire.
- Tests des écritures concurrentes de 6.1 (perte en retard, carte ancienne jamais réactivée,
  suppression qui gagne).
- Test de forme codec existant étendu à la nouvelle collection.
- Test émulateur des règles pour `cloakroomCards` (6.2).
- Migration Room 59 vers 60 testée selon la pratique du projet.

Vérifications manuelles à faire par le propriétaire, avec du vrai matériel :

- scan à la chaîne avec un lecteur ACS sur desktop et avec le NFC d'un téléphone Android ;
- sur Mac, l'UID lu pour une carte du vestiaire a la même longueur que sur le téléphone ;
- la même carte lue par deux lecteurs différents donne le même numéro ;
- scan et déclaration de perte en mode avion, puis synchronisation au retour du réseau ;
- lisibilité du numéro à distance sur l'écran réellement utilisé au vestiaire.

## 8. Laissé à la personne qui construit

- Le découpage exact en fichiers et composables, en suivant les écrans existants.
- La forme de l'identifiant de document Firestore et l'encodage de la liste des anciennes
  cartes.
- La plage maximale de numéros acceptée par « Ajouter des numéros ».
- Les sons exacts et la façon de les produire sur chaque plateforme.
- La taille précise du numéro selon la taille d'écran, tant qu'il reste le plus grand possible.
- Le libellé final des textes dans chaque langue.
