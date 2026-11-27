# Accès à la guestlist temporaire sur une période et par type de shift

Date : 2026-11-26 · Branche : `feature/guest-list-periods` · Statut : en attente de validation.
S'appuie sur `2026-11-21-guest-list-access-design.md` (accès d'une date, page `guestListPortal`,
modifications `guestListEdits`, règles v19) et `2026-11-22-guest-list-review-design.md`
(validation des demandes, règles v20).

## 1. Objectif

Aujourd'hui, l'admin donne l'accès complet à la guestlist temporaire d'**une date**. Pour finir la
fonctionnalité, deux cas manquent :

1. **Une période ou un accès sans fin.** Par exemple, la personne gère la guestlist temporaire de
   toutes les soirées du 1er au 10 décembre, ou de toutes les soirées sans limite (responsable
   des listes).
2. **Un accès donné par un type de shift.** Un type de shift (automatique ou manuel) peut donner
   l'accès à la guestlist temporaire, soit pour le jour du shift (par exemple « Accueil
   artiste »), soit pendant un nombre de jours à partir du shift (par exemple un shift de
   comité Orion qui donne l'accès pendant 365 jours, la durée du mandat).

Côté plateforme, quand la personne a accès à beaucoup de jours, on ne montre plus une section par
jour mais **une seule liste avec un choix de date**.

## 2. Décisions validées

| Sujet | Décision |
|---|---|
| Types d'accès donnés à la main | Une date (existant), une période (du … au …), sans fin. |
| Accès par type de shift | Réglage sur le type de shift, automatique ou manuel : aucun, le jour du shift, ou N jours à partir du jour du shift. |
| Libellé d'un accès par shift | « Via le shift {nom du type de shift} ». Jamais un nom de shift codé en dur. |
| Retrait | Tout accès peut être retiré, y compris un accès donné par un shift. |
| Accès par shift dans la fenêtre | Une ligne par shift, chacune avec « Retirer ». Retirer une ligne laisse les autres shifts actifs, et un nouveau shift du même type redonne l'accès. |
| Jours passés | Jamais montrés sur la plateforme. Un jour disparaît à `visibleUntil` (fin de journée avec le décalage synchronisé), comme aujourd'hui. |
| Affichage plateforme | Une seule liste avec un choix de date dès que le compte a accès à plus d'un jour (voir §6.2). |
| Publication | Une page de résumé par compte et une page par jour (approche B, §4). |

## 3. Non-objectifs et garde-fous

- Pas d'historique des soirées passées sur la plateforme.
- Pas de changement de ce que la personne peut faire sur un jour : ajouter, modifier, supprimer,
  valider les demandes, comme dans les specs du 21 et du 22.11.
- Pas d'e-mail automatique.
- Pas d'écriture dans Google Sheets : ni pour les accès (déjà le cas), ni pour le nouveau réglage
  du type de shift.
- Échec à éviter : qu'une personne garde l'accès après le retrait, ou voie un jour hors de ses
  accès. L'appareil revérifie chaque modification avec la même définition des jours couverts que
  la publication.

## 4. Approches

| | Principe | Pour | Contre |
|---|---|---|---|
| A | Une seule page par compte avec toutes les soirées à venir qui ont des invités | Peu de changements | Limite de 1 Mo par document atteinte vers 30 à 40 soirées remplies avec un accès sans fin ; chaque modification republie toutes les soirées |
| **B (retenue)** | Une page de résumé par compte et une page par jour qui a du contenu | Pas de limite de taille, republication du seul jour touché, un jour n'est chargé que s'il est choisi | Nouvelle collection, nouvelles règles, chargement du jour côté plateforme |
| C | Une page limitée aux 14 prochains jours | Simple | Impossible de préparer une soirée lointaine avec un accès sans fin : écartée |

## 5. Modèle de données

### 5.1 Accès accordés à la main (`guestListGrantsJson`)

`GuestListGrant` gagne deux champs, compatibles avec les accès existants :

```
{ id, eventDateMillis,           // premier jour (existant)
  untilDateMillis: 0,            // dernier jour inclus ; 0 = même jour que eventDateMillis
  unlimited: false,              // true = sans fin, untilDateMillis ignoré
  venueName, grantedBy, grantedAt, revokedAt, revokedBy,
  jobNanoId: "" }                // non vide : retrait d'un accès venant d'un shift (§5.3)
```

- **Jours couverts** d'un accès : chaque jour de `eventDateMillis` à `untilDateMillis` (ou sans
  fin), à la granularité du jour, comme `covers` aujourd'hui.
- **En cours** : `revokedAt == 0` et `now < visibleUntil(dernier jour)` ; toujours vrai pour un
  accès sans fin non retiré. Sinon, historique.
- Un accès sans fin donné à la main n'a pas de date de début dans l'interface : `eventDateMillis`
  vaut le jour où il est donné.

### 5.2 Réglage du type de shift

Champ `guestListAccessDays: Int = 0` sur `JobTypeConfig` (Room 57 → 58, synchronisé dans
Firestore avec le type de shift, pas dans Google Sheets) :

- `0` : aucun accès ;
- `1` : le jour du shift ;
- `N > 1` : N jours à partir du jour du shift, ce jour compris (365 = jusqu'à la veille du même
  jour l'année suivante).

Valable pour les deux systèmes d'avantages (stellaire et manuel). Limite : 1 à 3660 jours.

Un import Google Sheets d'un type de shift ne doit pas remettre ce champ à 0 : il garde la valeur
locale.

### 5.3 Accès venant d'un shift : calculés, pas copiés

Les accès venant des shifts ne sont **pas** écrits dans le profil. À chaque publication et à
chaque traitement de modification, l'appareil les calcule :

- pour chaque shift (`Job`) d'un bénévole dont le type a `guestListAccessDays > 0`, un accès
  virtuel `id = "shift:" + jobNanoId`, du jour du shift sur `guestListAccessDays` jours, tous les
  lieux, `grantedBy` vide ;
- le jour du shift est celui des avantages : `DateTimeUtils.getStartOfDayWithOffset(job.date,
  offsetHours)` avec le décalage synchronisé (même règle que les mandats Orion dans
  `Models.kt`). Toutes les comparaisons de jours de cette spec passent par cette même fonction
  (c'est la clé de jour, §5.4) ;
- le type est retrouvé par `Job.jobTypeName` (comme les avantages) ; un type désactivé ou supprimé
  ne donne plus d'accès ;
- supprimer le shift ou changer son type retire l'accès ; changer `guestListAccessDays` modifie
  tous les accès en cours de ce type ;
- **retrait** : l'admin ajoute dans `guestListGrantsJson` une entrée `{ id: "shift:" + jobNanoId,
  jobNanoId, eventDateMillis: jour du shift, revokedAt, revokedBy }`. Un accès virtuel dont l'id
  porte un retrait est ignoré. Ce retrait reste même si le shift est modifié ; il disparaît avec le
  shift.

Seuls les bénévoles avec un compte plateforme (`portalEnabled`, `portalUid`) sont concernés,
fusion par adresse incluse.

### 5.4 Jours couverts d'un compte

Une seule fonction pure, utilisée par la publication **et** par le traitement des modifications :

```
coveredDays(accès manuels + accès des shifts, now, offset) -> {
  days: liste des jours à venir couverts, chacun avec son lieu ("" = tous) et l'accès qui le
        couvre (un accès "tous les lieux" l'emporte sur un accès limité du même jour),
  unlimited: true si un accès sans fin est en cours (avec son lieu),
}
```

Les jours passés (`now >= visibleUntil(jour)`) sont exclus. Pour un accès sans fin, on ne liste
pas les jours : le compte couvre tout jour à venir.

**Lieux d'un jour** (mon choix) : chaque jour porte une liste `venueNames` ; vide = tous les
lieux. C'est l'union des lieux des accès qui couvrent ce jour ; un accès « tous les lieux » donne
une liste vide. Exemple : un accès sans fin pour le lieu A et un accès d'un jour pour le lieu B le
5 décembre donnent `["A", "B"]` le 5 et `["A"]` les autres jours. Une modification est acceptée
si son lieu (celui de l'invité, ou de la nouvelle liste pour ADD) est dans `venueNames` ou si la
liste est vide. Le `grantId` retenu pour le journal est celui du premier accès qui couvre le jour et
le lieu.

**Clé de jour** (mon choix) : `yyyymmdd` du jour calculé par
`DateTimeUtils.getStartOfDayWithOffset(millis, offsetHours)` dans le fuseau de Genève (`GENEVA_TIMEZONE`, comme partout dans `DateTimeUtils`). Elle
sert aux ids de pages de jour, aux clés de hash et aux modifications. La plateforme ne calcule
jamais de jour à partir de millisecondes : elle manipule des clés.

### 5.5 Page de résumé `guestListPortal/{uid}`, schema 3

```
payload: {
  association,
  unlimited: { venueNames: [..] } | null,  // [] = tous les lieux
  ranges: [ { fromKey, untilKey, venueNames: [..] } ],  // suites de jours consécutifs, mêmes lieux
  todayKey,                                 // jour en cours côté appareil, début du calendrier
  accesses: [ { id, name, venueName } ],    // accès des lieux couverts, pour l'ajout
  daysWithContent: [ "2026-12-05", … ],     // jours qui ont une page de jour
}
champs du document : schema, payload, contentHash, updatedAt,
  expiresAtMillis    (visibleUntil du dernier jour couvert ; sans fin : now + 400 jours, republié),
  coverFromKey       (clé du premier jour couvert, chaîne "yyyymmdd"),
  coverUntilKey      (clé du dernier jour couvert ; "" si sans fin),
  coverUnlimited     (bool)
```

Les clés `yyyymmdd` se comparent comme des chaînes. `coverFromKey` et `coverUntilKey` sont une enveloppe grossière pour les règles. Les trous (un jour hors
accès entre deux périodes) sont refusés par l'appareil, pas par les règles.

### 5.6 Pages de jour `guestListPortalDays/{uid}_{yyyymmdd}`

Collection plate (le gateway écrit `orgs/{orgId}/{collection}/{docId}`). Une page par jour couvert
qui a des invités temporaires ou des demandes à valider, dans le lieu couvert :

```
payload: { dayKey, date, venueNames: [..] ([] = tous), visibleUntil,
           lists: [ { name, venueName } ],
           guests: [ … même forme qu'aujourd'hui … ],
           reviews: [ … ] (si la validation est active) }
champs : uid, schema, payload, contentHash, updatedAt, expiresAtMillis (= visibleUntil du jour)
```

Un jour couvert sans contenu n'a pas de page : la plateforme l'affiche vide et permet d'ajouter.

Les clés de hash par appareil sont `"$orgId/$uid#list"` pour le résumé et
`"$orgId/$uid#listDay@yyyymmdd"` pour chaque jour. Une page de jour dont la clé n'est plus produite
(jour passé, accès retiré, plus d'invités) est supprimée, comme pour les autres pages.

### 5.7 Modifications `guestListEdits`

Un champ `dayKey` (`yyyymmdd`) s'ajoute ; `eventDateMillis` reste pour les anciennes versions et
l'appareil l'ignore quand `dayKey` est présent. `grantId` devient facultatif dans la
vérification : l'appareil cherche l'accès qui couvre `dayKey` (et le lieu) dans `coveredDays`. Il refuse avec `NO_GRANT` si aucun
accès en cours ne couvre ce jour et ce lieu. La plateforme envoie l'id de l'accès qui couvre le
jour (lu dans la page du jour ou le résumé), pour le journal.

## 6. Parcours

### 6.1 App

**Fenêtre « Gérer les accès à la guestlist »** :

- **Accès en cours** : une ligne par accès :
  - « mercredi 10 décembre · Tous les lieux » ;
  - « du 1er au 10 décembre · Tous les lieux » ;
  - « Sans fin · Tous les lieux » ;
  - « Via le shift {nom du type} · du 3 décembre au 2 décembre 2027 » (ou la date seule) ;
  - chacun avec « Retirer ».
- **Historique** : comme aujourd'hui, avec les retraits d'accès venant d'un shift.
- **Ajouter un accès** : choix « Une date », « Une période », « Sans fin », puis date ou
  dates (du, au ; au ≥ du), lieu optionnel, « Ajouter ».

**Type de shift** (écran de gestion des types, pour les deux systèmes d'avantages) : bloc « Gère
la guestlist temporaire » avec « Non », « Le jour du shift », « Pendant N jours à partir du
shift » (champ nombre). Le mot « accès à la guestlist » n'est pas utilisé seul, car il désigne
déjà le fait d'être sur la guestlist dans les avantages.

### 6.2 Plateforme

Une section « Guestlist temporaire » sous le reste, à la place des sections par date :

- **Un seul jour couvert** : comme aujourd'hui, titre « Guestlist du mercredi 10 décembre ».
- **2 à 5 jours couverts, tous dans les 14 prochains jours** : une rangée de boutons de jour en
  haut (« ven. 5 », « sam. 6 », …), le premier jour à venir sélectionné.
- **Plus de 5 jours, ou des jours au-delà de 14 jours** : un sélecteur de date avec les seuls
  jours couverts choisissables, et des flèches jour précédent / suivant couvert.
- **Sans fin** : un calendrier simple à partir d'aujourd'hui, tout jour à venir choisissable.
- Les jours qui ont du contenu (`daysWithContent`) portent un point dans le sélecteur et les
  boutons.
- Sous le choix de date : la liste du jour exactement comme aujourd'hui (recherche, compteur,
  ajout, modifier, supprimer, demandes à valider). Un jour sans page affiche « Aucun invité pour
  ce jour » et le bouton d'ajout.
- Changer de jour charge la page du jour. Une page absente (`not-found`) est un jour vide, pas une
  erreur.
- Un compte avec seulement un accès hors plateforme d'invités garde l'écran actuel
  « guestlist seule ».

### 6.3 Appareil : traitement

Comme aujourd'hui, avec `coveredDays` à la place de la recherche par `grantId`. Après une
modification, il republie le résumé et la page du jour touché.

La publication doit aussi être relancée quand un shift ou un type de shift change (accès calculés),
et à `visibleUntil` du premier jour couvert (`nextTemporaryExpiry`).

## 7. Règles Firestore (v22)

```
match /orgs/{orgId}/guestListPortal/{uid}
  get : inchangé (session, expiresAtMillis)

match /orgs/{orgId}/guestListPortalDays/{dayId}
  get : tempGuestPortalOn && guestListSessionOk(orgId, resource.data.uid)
        && dayId.matches('^' + resource.data.uid + '_[0-9]{8}$')
        && now < expiresAtMillis

guestListEdits create : on remplace
  d.eventDateMillis in page.grantDates
par
  d.dayKey is string && d.dayKey.matches('^[0-9]{8}$')
  && d.dayKey >= page.coverFromKey
  && (page.coverUnlimited || d.dayKey <= page.coverUntilKey)
(et 'dayKey' rejoint la liste des clés permises)
```

La page de jour est lisible seulement par le compte dont elle porte l'`uid`. Aucune `list`, aucune
écriture côté web. `NOCTULIST_RULES_VERSION = 22` (la v21 existe déjà). Livraison : règles v22, hébergement et appareils
ensemble.

## 8. Migration

- Room 57 → 58 : `ALTER TABLE job_type_configs ADD COLUMN guestListAccessDays INTEGER NOT NULL
  DEFAULT 0`.
- Les accès existants (un jour) se lisent sans changement (`untilDateMillis = 0`).
- Au premier passage, l'appareil publie le schema 3 et les pages de jour. Une plateforme ancienne
  qui lit un schema 3 n'affiche pas la section (le portail est livré avec les règles).

## 9. Tests

- **Kotlin** :
  - codec : date, période, sans fin, retrait, retrait d'un accès de shift, lecture d'un ancien
    accès ;
  - accès des shifts : jour du shift, N jours, type désactivé, shift supprimé, retrait ;
  - `coveredDays` : jours passés exclus avec le décalage, union des lieux, « tous les lieux »
    l'emporte, sans fin ;
  - publication : résumé et pages de jour, jour sans contenu sans page, suppression des pages de
    jour obsolètes, pas de `nanoId` ;
  - traitement : ADD sur un jour vide d'un accès sans fin, jour dans un trou entre deux périodes
    (`NO_GRANT`), jour passé (`NO_GRANT`), accès de shift retiré (`NO_GRANT`) ;
  - migration 57 → 58.
- **Règles** : page de jour lisible par son compte seulement, page échue non ; demande dans
  l'enveloppe oui, avant `coverFromKey` non, après `coverUntilKey` non, sans fin oui.
- **Portail** : fonctions pures (mode d'affichage selon les jours couverts, jours choisissables),
  puis navigateur sur les émulateurs.

## 10. Textes

Dans les 7 langues de l'app et les 5 du portail, sans tiret cadratin :

- **App** : « Une date », « Une période », « Sans fin », « Du », « Au », « du %1$s au %2$s »,
  « Via le shift %1$s », « Gère la guestlist temporaire », « Non », « Le jour du shift »,
  « Pendant %1$d jours à partir du shift ».
- **Portail** : « Guestlist temporaire », « Choisir une date », « Aucun invité pour ce jour »,
  « Jour précédent », « Jour suivant ».

## 11. Laissé au builder

- Le composant exact du sélecteur de date côté portail (natif `input type=date` avec validation,
  ou petit calendrier maison), tant que seuls les jours couverts sont choisissables.
- La fréquence de republication d'un résumé sans fin (`expiresAtMillis` glissant).
