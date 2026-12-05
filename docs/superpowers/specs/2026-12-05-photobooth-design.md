# Espace PhotoBooth

Date : 2026-12-05 · Statut : approuvé par le propriétaire le 2026-12-05.

## 1. Objectif

Une tablette posée en backstage sert de photomaton. Un groupe se prend en photo, choisit ses
préférées et repart avec, par un QR code ou un e-mail. Les photos ont le rendu d'un vieil appareil
argentique choisi par l'admin dans un « musée » d'appareils.

Quatre parties :

1. Un espace « PhotoBooth » sur l'écran d'accueil : prise de vue, galerie de la session, récupération.
2. Une page web publique où l'on télécharge ses photos par un lien à durée limitée.
3. Une page admin « PhotoBooth » : apparence (musée des appareils), réglages, galerie complète, liens.
4. Une tâche serveur facultative : suppression automatique et état de l'envoi d'e-mails.

Plateformes : Android (tablette et téléphone) et ordinateur, comme le reste de l'app. Firebase
uniquement, comme le Vestiaire.

Les photos peuvent être sensibles (artistes, bénévoles, backstage). Personne ne doit pouvoir tomber
dessus en parcourant internet, et un groupe ne doit jamais voir les photos du groupe précédent.

## 2. Décisions validées par le propriétaire

| Sujet | Décision |
|---|---|
| Emplacement | Nouvelle carte « PhotoBooth » sur l'écran d'accueil. |
| Activation | Suit le nouveau réglage des espaces (branche `feature/space-toggles`). Désactivé par défaut. |
| Modes | Unique, Bande (4 photos à la verticale), Grille (4 photos en carré), Polaroid (une photo dans un cadre blanc). |
| Retardateur | Animation dédiée. Durées 3, 5 ou 10 s. En Bande et Grille, les 4 photos s'enchaînent seules avec un décompte entre chacune. |
| Après la photo | La photo s'affiche en grand avec « En reprendre une ? ». Oui : retour à la prise de vue. Non : galerie de la session. La photo est gardée dans les deux cas, une corbeille permet de jeter une photo ratée. |
| Galerie de session | Seulement les photos de la session en cours. On touche une photo pour la sélectionner, puis « Récupérer N photos ». |
| Récupération | Envoi des photos sélectionnées vers Firebase Storage, puis QR code vers la page de téléchargement. Champ e-mail pour recevoir le lien, seulement si l'envoi automatique d'e-mails est en place sur le serveur. |
| Durée du lien | Réglable par l'admin. Le lien reste valable jusqu'à l'heure annoncée. Il n'est pas fermé après un téléchargement (décision explicite : éviter la mauvaise surprise de quelqu'un qui attend). |
| Photos non sélectionnées | Effacées à la fin de la session. Elles ne quittent jamais l'appareil. |
| Fin de session | Bouton « Terminer », ou automatiquement après 3 minutes sans activité avec un décompte visible. |
| Écran allumé | Même option que dans les autres espaces. |
| Apparence | L'admin choisit un appareil d'époque dans un musée (fiche avec nom, année, description). L'appareil apporte tout son rendu, y compris la date incrustée seulement si le vrai modèle l'avait. Un mode manuel permet de régler chaque paramètre séparément. Le rendu s'applique aussi à l'aperçu en direct. « Aucun filtre » reste possible. |
| Éditeur | Aperçu en haut, réglages en bas. Le choix se fait sur des aperçus. |
| Logo de l'asso | Incrustation activable, placée selon le mode. Réglage indépendant de l'appareil. |
| Galerie admin | Nouvelle page : toutes les photos stockées, voir, télécharger, supprimer, supprimer tout ce qui est plus vieux qu'une date, recréer un lien avec une sélection. Réservée aux admins. |
| Suppression automatique | Après N jours, mois ou années. Désactivée par défaut. |
| Adresse e-mail | Jamais conservée après l'envoi. |
| Style | Base NoctuList (fond animé, cartes, typo, thème) avec les codes du photomaton (grand aperçu, décompte spectaculaire, bande photo, flash). De belles interfaces, au niveau du reste de l'app. |
| Maquettes | Disposition des cinq écrans validée sur le principe (section 5). |

## 3. Mes choix, à corriger à la relecture

Le propriétaire m'a laissé la main sur le reste. Ces points sont mes décisions, pas les siennes.

| Sujet | Choix | Raison |
|---|---|---|
| Collection du musée | 12 appareils (section 6.2). | Couvre un siècle de photo, avec des rendus bien distincts. |
| Le public choisit l'appareil | Option admin, désactivée par défaut. L'admin coche les appareils proposés. | Rend le musée visible des invités sans l'imposer. |
| Verrou de sortie | Option propre à l'appareil, désactivée par défaut : quitter le booth ou ouvrir ses réglages demande l'authentification admin existante. | La tablette est sans surveillance, à un geste de la Billetterie et du POS. |
| Miroir | Aperçu en miroir, photo finale non inversée. | Geste naturel du selfie, mais les textes restent lisibles sur la photo. |
| Limites | 30 photos par session, 20 photos par lien, 3 e-mails par session. | Borne le stockage et l'abus. |
| Durée du lien | 24 h par défaut. Choix proposés de 1 h à 7 jours. | Court par défaut, les règles plafonnent à 31 jours. |
| Éclairage d'appoint | L'écran passe au blanc au déclenchement. Option activée par défaut. | Backstage sombre. |
| Sons | Tic du décompte et obturateur, synthétisés comme les sons du Vestiaire. Option activée par défaut. | Pas de fichier audio à licencier. |
| Texte de soirée | Texte libre facultatif sur la Bande, la Grille et le Polaroid. | Souvenir daté d'un événement. |
| Liens actifs | Liste dans l'admin avec fermeture manuelle. | Répondre à une demande de retrait. |
| Images des appareils | Pas de photo ni de dessin des appareils en première version. La fiche montre la photo d'exemple avec le rendu. | Pas d'image sous licence sûre, et un dessin approximatif ferait amateur. |
| Noms de marques | Les vrais noms de modèles et de films sont cités, sans logo. Les films du mode manuel s'appellent « façon Portra 400 », etc. | Demande du propriétaire, usage descriptif. |
| Annonces | Pas de bouton d'annonce dans le booth. | L'écran est face au public. |
| Qui est « admin » | Pour la galerie et les liens, il faut les deux : être entré dans l'admin de l'app (badge ou biométrie) sur un appareil dont le compte Google a le rôle `admin` dans l'organisation. Sur un autre appareil, ces volets affichent « non disponible sur cet appareil ». | Seul le rôle du compte Google peut être vérifié par les règles. C'est déjà la règle des réglages d'organisation. |
| Information du public | Une ligne discrète sur l'écran de récupération et sur la page web : les photos récupérées sont conservées par l'association, les autres sont effacées. | Le lien expire mais les photos restent dans la galerie admin. Le public doit le savoir. |
| E-mail sans portail | Le champ e-mail ne dépend pas de l'interrupteur du portail bénévole. Il dépend seulement du serveur déployé avec l'envoi d'e-mails. | Le booth doit marcher pour une asso qui n'utilise pas le portail. |
| Sortie | Une seule mise en production, à la fin des trois étapes. Les étapes sont des jalons internes, derrière l'interrupteur désactivé. | Évite un booth à moitié fini chez les utilisateurs. |
| Valeurs par défaut | Appareil : Contax T2. Tous les modes proposés. Retardateur 5 s. Logo désactivé. Texte de soirée vide. | Rendu flatteur et neutre pour un premier essai. |

## 4. Objectifs, non-objectifs, anti-objectifs

Objectifs :

- Un parcours qu'un groupe comprend seul, sans staff.
- Ce que l'on voit dans l'aperçu est ce que l'on obtient sur la photo.
- Des photos introuvables sans le lien, illisibles après l'heure de fin.
- Un admin qui garde la main : voir, supprimer, fermer un lien, purger.

Non-objectifs :

- Impression papier.
- Vidéo, GIF ou rafale animée (à reprendre plus tard si le booth plaît).
- Retouche, autocollants, fonds verts.
- Compte ou identification des invités.
- Fonctionnement avec Google Sheets.
- Mise à jour obligatoire : les appareils en 3.4.1 ou avant ignorent l'espace.

Anti-objectifs, qui feraient de la fonction un échec même si elle marche :

- Un groupe voit les photos d'un autre groupe sur la tablette.
- Une photo reste lisible publiquement après la fin de son lien.
- Une adresse de photo se devine, se liste ou finit dans un moteur de recherche.
- L'aperçu saccade au point de gêner la pose.
- Une interface qui ressemble à un corps étranger dans NoctuList.

## 5. Parcours du booth

Les cinq écrans, en paysage sur tablette. En portrait et sur téléphone, les commandes passent sous
l'aperçu.

1. Prise de vue. Barre du haut : retour, titre, bouton écran allumé, réglages. Grand aperçu en
   direct avec le rendu de l'appareil et une étiquette discrète qui le nomme. Colonne de droite :
   modes, retardateur, gros déclencheur. Si le public peut choisir l'appareil, un bouton ouvre le
   musée.
2. Retardateur. L'aperçu occupe tout l'écran. Grands chiffres animés dans un anneau qui se vide,
   « Photo 2 / 4 » en Bande et Grille, « Regardez la caméra ». Au déclenchement : écran blanc
   (éclairage d'appoint), son d'obturateur.
3. Résultat. La photo en grand, « En reprendre une ? », « Oui, encore une », « Non, voir les
   photos », « Jeter cette photo ».
4. Galerie de la session. Grille des photos, sélection au toucher avec coche, compteur, « Reprendre
   des photos », « Récupérer N photos ».
5. Récupération. Progression de l'envoi, puis grand QR code, « Scannez pour télécharger », heure de
   fin du lien, champ e-mail avec « Envoyer le lien » si disponible, « Terminer ». Une ligne
   discrète indique que les photos récupérées sont conservées par l'association.

Règles du parcours :

- Une session commence à la première photo. Elle finit par « Terminer », par l'inactivité, ou quand
  on quitte l'espace. À la fin, toutes les photos de la session sont effacées de l'appareil.
- Inactivité : 3 minutes sans toucher l'écran. Le décompte s'affiche pendant la dernière minute sur
  tous les écrans. Il est suspendu pendant l'envoi des photos et pendant un retardateur.
- Les photos de session vivent en mémoire et dans le dossier privé de l'app. Ce dossier est vidé à
  la fin de session et au démarrage de l'app (reste d'un arrêt brutal). Rien dans Room.
- Sans réseau, la prise de vue marche. La récupération affiche une erreur claire avec « Réessayer »,
  sans perdre la session.
- Après « Récupérer », revenir en arrière pour ajouter des photos crée un nouveau lien pour la
  nouvelle sélection.

## 6. Appareils et rendu

### 6.1 Modèle

Le réglage d'apparence de l'organisation vaut soit un appareil du musée, soit « manuel », soit
« aucun filtre ».

Un rendu se compose de :

- la couleur : matrice de couleur, courbes par canal, saturation, noirs relevés, teinte des ombres
  et des hautes lumières (ou conversion noir et blanc) ;
- la matière : grain (force, taille), vignettage, halo autour des hautes lumières ;
- le tirage : format du cadrage (4:3, 3:2, carré, portrait), bord ou cadre éventuel ;
- la date incrustée : absente, orange à segments (dos dateur des compacts), jaune numérique.

Un appareil du musée fixe ces quatre blocs et ajoute sa fiche : nom, année, texte de quelques
lignes. Le mode manuel expose les mêmes blocs un par un : film (liste de rendus couleur « façon »),
grain, vignettage, cadre, date.

Le logo de l'asso et le texte de soirée sont des incrustations à part, valables avec tout rendu.
Sans logo enregistré dans l'app, l'option logo est grisée avec une explication.

### 6.2 Collection proposée

| Appareil | Année | Caractère du rendu |
|---|---|---|
| Photomaton | 1925 | Noir et blanc contrasté, la bande d'origine. |
| Leica M3 | 1954 | Noir et blanc de reportage, grain marqué (façon Tri-X). |
| Hasselblad 500C | 1957 | Carré, noir et blanc fin et doux. |
| Kodak Instamatic | 1963 | Carré, couleurs passées des années 60. |
| Polaroid SX-70 | 1972 | Tirage instantané carré à bord blanc, doux et laiteux. |
| Canon AE-1 | 1976 | Diapositive saturée (façon Kodachrome 64). |
| Lomo LC-A | 1984 | Vignettage fort, couleurs poussées. |
| Jetable Kodak à flash | 1987 | Flash dur, grain fort, tons chauds (façon Gold). |
| Contax T2 | 1990 | Tons chair doux, faible contraste (façon Portra). |
| Olympus mju-II Quartz Date | 1997 | Compact à flash, verts froids (façon Superia), date orange. |
| Fuji Instax mini | 1998 | Tirage instantané portrait à bord blanc. |
| Compact numérique | vers 2002 | Rendu numérique d'époque, date jaune. |

Les années et les textes des fiches sont à vérifier par le développeur avant écriture, puis relus
par le propriétaire. Aucune fiche n'affirme un fait qui n'a pas été vérifié.

### 6.3 Moteur de rendu

Un seul moteur, en Kotlin commun, qui transforme des pixels. Il sert à l'aperçu en direct (image
réduite) et à la photo finale (pleine taille). Les couleurs de l'aperçu et de la photo sont
identiques. Les effets coûteux (halo, grain) peuvent être simplifiés dans l'aperçu si la fluidité
l'exige.

Repères à tenir sur la tablette cible : aperçu à 20 images par seconde au moins, à 640 px de large
au moins ; photo finale prête en moins de 2 s. Le modèle de la tablette n'est pas encore connu du
propriétaire. En attendant, le repère se mesure sur une tablette Android de milieu de gamme.

Si le moteur ne tient pas ces repères, on cède dans cet ordre : d'abord les effets de matière dans
l'aperçu (grain, halo), puis la taille de l'aperçu, puis sa cadence jusqu'à 15 images par seconde.
La fidélité des couleurs entre aperçu et photo ne se négocie pas.

La composition (bande, grille, cadre, logo, date, texte) se fait aussi en code commun. Seuls la
caméra et l'encodage JPEG sont propres à chaque plateforme.

Photo finale : JPEG, grand côté de 2400 px au plus, plus une vignette de 400 px.

### 6.4 Modes et tirages

- Unique : une photo au format de l'appareil, avec son bord éventuel.
- Bande : 4 photos à la verticale sur fond blanc ou noir selon l'appareil, pied de bande pour le
  logo, le texte de soirée et la date.
- Grille : 4 photos en carré, même pied.
- Polaroid : une photo carrée dans un cadre blanc à large marge basse, qui porte logo et texte. Ce
  mode est masqué quand l'appareil choisi produit déjà un tirage instantané.

Placement du logo : coin bas en Unique (côté opposé à la date), pied en Bande et Grille, marge
basse en Polaroid.

## 7. Partage et sécurité

### 7.1 Principe

Chaque photo envoyée reçoit un identifiant aléatoire de 21 caractères (`NanoIdGenerator`), distinct
de l'identifiant du lien. Chaque fichier porte dans ses métadonnées sa propre date de fin de
lecture publique. Les règles Storage autorisent la lecture sans compte tant que cette date n'est
pas passée, puis la refusent, même à qui connaît l'adresse exacte. Aucune lecture publique ne
permet de lister quoi que ce soit.

### 7.2 Données

Storage, sous `orgs/{orgId}/photoBooth/` :

- `{photoId}.jpg` et `{photoId}_t.jpg` (vignette) ;
- métadonnée `openUntil` (millisecondes), `Content-Disposition: attachment` sur la photo.

Firestore, sous `orgs/{orgId}/` :

- `photoBoothPhotos/{photoId}` : date de prise, mode, appareil, dimensions, taille, `openUntil`.
  Sert à la galerie admin, pour ne jamais lister Storage.
- `photoBoothLinks/{linkId}` : `status` (`OPEN` ou `CLOSED`), `createdAtMillis`,
  `expiresAtMillis`, liste des photos (identifiant, dimensions), nom de l'organisation.

### 7.3 Règles

Les règles Firestore passent en version 24, la constante de l'app aussi.

| Cible | Public sans compte | Membre | Admin |
|---|---|---|---|
| Fichier photo | Lecture si `openUntil` n'est pas passé | Création (JPEG, taille bornée, nom au bon format, `openUntil` à 31 jours au plus) | Lecture, mise à jour des métadonnées, suppression |
| `photoBoothPhotos` | Rien | Création | Lecture, mise à jour, suppression |
| `photoBoothLinks` | `get` par identifiant si `OPEN` et non expiré, jamais de liste | Création | Lecture, mise à jour, suppression |

Point d'attention : la règle générale `match /orgs/{orgId}/{document=**}` donne aujourd'hui la
lecture de tout aux membres. Les deux collections doivent en être exclues, en lecture comme en
écriture, sinon la réserve aux admins ne tient pas.

Autres protections :

- La page web et l'app n'utilisent jamais d'adresse à jeton permanent (`getDownloadURL`). Si
  l'envoi en crée un, il est retiré.
- Page servie avec `X-Robots-Tag: noindex, nofollow` et `no-store`, balise `noindex`, et un
  `robots.txt` qui écarte les pages à lien.
- Lien expiré, fermé ou inconnu : même message neutre, sans distinction.

### 7.4 Page web

`/b/{orgId}/{linkId}`, dans le style des pages existantes (thème, langues de, en, es, fr, it).

- Nom de l'organisation, heure de fin en clair, grille des photos.
- La même ligne d'information que sur le booth : les photos sont conservées par l'association.
- Télécharger une photo, tout télécharger. Sur téléphone, le geste doit mener à la photothèque
  autant que le navigateur le permet.
- Les images se chargent par leur adresse simple, lisible tant que `openUntil` n'est pas passé.

### 7.5 E-mail

Le champ n'apparaît que si le serveur déclare l'envoi d'e-mails configuré (section 9). L'envoi
réutilise le relais existant (`SiteMailRelay`, `mailOutbox`), sans dépendre de l'interrupteur du
portail bénévole comme c'est le cas aujourd'hui (`siteMailTarget()`). Le message contient le lien et
l'heure de fin, dans la langue de l'app. L'adresse n'est écrite nulle part ailleurs, et le document
d'envoi est supprimé une fois le message parti.

## 8. Côté admin

Nouvelle page « PhotoBooth » dans les réglages admin complets, visible quand l'espace est
disponible. Cinq volets.

1. Apparence. Aperçu en haut (caméra en direct si disponible, sinon photo d'exemple libre de
   droits), réglages en bas. Onglets Musée, Manuel, Aucun filtre. Le musée est un carrousel de
   fiches, chacune avec l'aperçu rendu, le nom, l'année et le texte. Sous l'aperçu : logo, texte de
   soirée, et l'option « le public choisit l'appareil » avec les appareils autorisés. Un sélecteur
   de mode montre le rendu en Unique, Bande, Grille et Polaroid.
2. Réglages du booth. Modes proposés, retardateur par défaut, son, éclairage d'appoint, durée du
   lien, suppression automatique (grisée avec explication sans serveur).
3. Galerie. Toutes les photos par date, en vignettes. Ouvrir en grand, télécharger, supprimer.
   Sélection multiple pour supprimer, télécharger ou créer un lien. « Supprimer avant le… » avec
   le nombre de photos concernées et une confirmation.
4. Liens. Liens ouverts avec leur heure de fin et leur nombre de photos. Fermer un lien le passe
   à `CLOSED` et remet à zéro la date de lecture de ses photos, sauf celles qu'un autre lien ouvert
   couvre encore. Créer un lien depuis la galerie montre le QR code, l'adresse à copier, et l'envoi
   par e-mail si disponible.
5. Mise en service. État du site, des règles Firestore, des règles Storage et du serveur, avec ce
   qu'il faut republier.

Supprimer une photo supprime ses deux fichiers et son document. Un lien qui la contenait continue
de marcher pour les autres photos.

Réglages propres à l'appareil, ouverts par la roue du booth (nouvelle variante de réglages, comme
le Vestiaire) : caméra utilisée, écran allumé (ligne sur téléphone), verrou de sortie, langue, à
propos.

## 9. Serveur (facultatif)

Une fonction planifiée, la première du projet, tourne toutes les heures :

- applique la suppression automatique quand elle est activée (fichiers et documents) ;
- supprime les liens expirés ou fermés depuis plus de 7 jours ;
- complète `portalServer/status` avec l'état de l'envoi d'e-mails.

Sans serveur déployé : le booth, le QR code, la galerie admin et la purge manuelle marchent. Le
champ e-mail est masqué et la suppression automatique est grisée.

## 10. Intégration dans l'app

- Accueil : quatrième carte, « PhotoBooth », avec une description courte. La mise en page doit
  tenir avec 0 à 4 cartes, en large comme en compact.
- Réglage d'espace : clé `space_photobooth_enabled`, défaut `false`, réservée à Firebase,
  interrupteur sur la page « Espaces ». La branche `feature/space-toggles` contient déjà ce
  mécanisme (`AppSpace`, `EnabledSpaces`, page Espaces) mais n'est pas encore dans `main`. Le
  PhotoBooth y ajoute un quatrième espace. La caméra, le moteur de rendu et les écrans du booth
  n'en dépendent pas et peuvent commencer tout de suite ; le branchement à l'accueil et à
  l'interrupteur se fait sur ce mécanisme, une fois la branche fusionnée ou en partant de sa tête.
- Écran allumé : nouvel espace `PhotoBooth` dans `KeepAwakeSpace`.
- Réglages d'organisation synchronisés (Firebase uniquement) : apparence, appareils autorisés au
  public, logo, texte de soirée, modes proposés, retardateur par défaut, son, éclairage d'appoint,
  durée du lien, suppression automatique.
- Caméra : aucune prise de photo n'existe aujourd'hui. Android reçoit une vraie pile photo
  (l'actuelle ne sait que lire des QR codes), ordinateur réutilise la pile webcam existante avec la
  meilleure résolution disponible et un choix de caméra.
- Textes dans les 7 langues de l'app, sans tiret long, sans sous-titre redondant.

## 11. Approches

Rendu des filtres :

1. Moteur commun en Kotlin, aperçu et photo (choisie). Une seule version, testable, aperçu fidèle.
   Coût : calcul sur le processeur, d'où les repères de fluidité.
2. Effets sur la carte graphique. Plus rapide, mais deux versions à maintenir et Android 13
   minimum alors que l'app accepte Android 8.
3. Simple filtre de couleur sur l'aperçu, rendu complet sur la photo. Facile, mais l'aperçu ne
   montre ni les courbes, ni le grain, ni le cadre.

Protection des photos :

1. Règles Firebase et date de fin portée par chaque fichier (choisie). Pas de copie, pas de
   serveur requis pour le partage.
2. Téléchargement par une fonction serveur. Contrôle plus fin, mais le booth ne marche plus sans
   serveur déployé, et ce serait le premier point d'entrée HTTP du projet.
3. Un dossier de copies par lien. Règles simples, mais stockage doublé et recréer un lien oblige à
   recopier les fichiers.

## 12. Mise en service et compatibilité

- Une organisation doit republier depuis l'ordinateur : le site, les règles Firestore (version 24),
  les règles Storage, et le serveur si elle veut l'e-mail et la suppression automatique.
- Tant que ce n'est pas fait, le volet Mise en service le dit à l'admin, et le booth prévient avant
  la prise de vue plutôt qu'au moment du QR code.
- Mise à jour facultative. Les anciennes versions n'affichent pas l'espace.
- Aucune migration Room.

## 13. Vérification attendue

- Tests du moteur de rendu et de la composition en code commun.
- Tests de règles à l'émulateur, Firestore et Storage : lecture publique avant et après la date de
  fin, absence de liste, réserve aux admins malgré la règle générale, bornes de création.
- Tests de la fonction planifiée et de la page web.
- Rendus hors écran des écrans du booth et de l'admin, clair et sombre, paysage et portrait.
- À faire avec le propriétaire : fluidité et qualité sur la vraie tablette, parcours complet avec
  un téléphone qui scanne le QR code (iPhone et Android), réception de l'e-mail.

## 14. Étapes de construction

Trois étapes, chacune testable seule. Ce sont des jalons internes : une seule mise en production à
la fin. Avant l'étape 3, l'apparence et les réglages prennent leurs valeurs par défaut (section 3).

1. Le booth en local : espace, caméra, moteur de rendu, appareils, modes, retardateur, galerie de
   session, réglages de l'appareil. Pas encore de partage.
2. Le partage : envoi, liens, règles, page web, QR code, e-mail, mise en service.
3. L'admin : apparence et musée, réglages, galerie, liens, serveur et suppression automatique,
   choix de l'appareil par le public.

## 15. Laissé au développeur

- Valeurs exactes de chaque rendu (matrices, courbes, grain), à régler à l'œil sur des photos.
- Textes des fiches du musée, après vérification des faits.
- Police de la date incrustée et photo d'exemple, sous licence libre, source notée.
- Bibliothèque caméra sur Android.
- Mise en page de l'accueil selon le nombre de cartes.
- Moyen de détecter que le site et les règles sont à jour.
- Geste de téléchargement le plus fiable sur iPhone et Android.
- Animation exacte du retardateur et des transitions, dans l'esprit de la section 2.
