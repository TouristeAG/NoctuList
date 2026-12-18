# Espace « Intégration » : suivre les nouvelles personnes, du formulaire au compte

## Pourquoi

Une association reçoit des inscriptions par un formulaire en ligne (Google Forms, Tally, formulaire de son site…). Entre cette inscription et le premier shift, il y a des étapes : un contact, une visite, une formation, puis la création d'une adresse de l'association et d'un compte NoctuList. Aujourd'hui ce suivi se fait dans un tableur à côté, et des personnes se perdent en route.

L'espace Intégration met ce suivi dans l'admin : les inscriptions arrivent seules dans un tableau à colonnes, chaque personne avance de colonne en colonne, et ses comptes se créent depuis sa fiche avec ce qu'elle a déjà rempli.

## Décidé avec le propriétaire

- Une page admin en tableau à colonnes (comme un gestionnaire de tâches). Une colonne d'arrivée reçoit les nouvelles réponses. Les colonnes se renomment, les cartes se glissent d'une colonne à l'autre.
- Les inscriptions ne sont pas des profils NoctuList. Ce sont des fiches à part.
- Plusieurs sources de formulaire. Vérification à la connexion à l'admin, et par le serveur quand le site est déployé avec ses fonctions.
- Les champs varient d'un formulaire à l'autre. On relie chaque question à un champ, on choisit lesquels sont actifs, et on peut ajouter des champs remplis à la main.
- Des cases de suivi aux noms libres (« Visite », « Formation »), visibles sous le nom sur la carte.
- La carte montre le nom. Un clic ouvre la fiche avec toutes les réponses, les données personnelles mises en avant par rapport aux réponses secondaires.
- Ajout à la main, suppression, archivage. Un bouton Archives en bas ouvre la liste des personnes archivées.
- Création d'un compte Google Workspace depuis la fiche, avec le compte Google connecté s'il administre le domaine, et un suivi clair des étapes. Cette fonction a son propre interrupteur dans les réglages.
- Création d'un compte NoctuList depuis la fiche : par envoi du formulaire de création de compte, avec préremplissage au choix et relecture avant envoi, ou à la main.
- Le compte créé par le formulaire est provisoire. Un admin le valide. Un refus supprime le compte déjà créé. Cela vaut pour tous les formulaires de création de compte bénévole, y compris ceux envoyés depuis l'écran Bénévoles. Aucun mail n'est envoyé à la validation.
- L'Intégration est réservée aux admins : la page n'existe que dans l'admin de l'app, qui demande déjà une carte admin.
- La fin du formulaire de création de compte dit à la personne qu'elle peut ouvrir son profil sur Noctuspace, avec un lien.
- L'espace s'active ou se désactive dans « Espaces ».
- Tout est synchronisé entre les appareils : cartes, colonnes, cases, archives, réglages.
- L'interface suit le style de l'app et doit être soignée. Les réglages sont rangés au bon endroit et se comprennent sans aide. Les maquettes validées le 18 décembre 2026 font référence : `.superpowers/brainstorm/5503-1797607606/content/integration-v1.html`.

## Buts, hors périmètre, à éviter

Buts :
- Aucune inscription perdue : chaque réponse au formulaire devient une carte, une seule fois.
- Savoir d'un coup d'œil où en est chaque personne.
- Créer les comptes sans ressaisir ce que la personne a déjà donné.

Hors périmètre :
- Supprimer, suspendre ou modifier un compte Workspace depuis NoctuList.
- Écrire dans le formulaire d'origine ou y répondre.
- Envoyer des e-mails sans un clic d'un admin.
- Plusieurs formulaires reliés en même temps (un seul formulaire relié, plus l'import CSV et l'ajout manuel).
- Backend Sheets : l'espace demande Firebase, comme le Vestiaire et le PhotoBooth.

À éviter :
- Une réponse importée deux fois, ou qui revient après avoir été supprimée.
- Des fiches de candidats lisibles par les appareils de porte ou de bar. (Les valeurs préremplies d'un formulaire envoyé restent lisibles par les membres pendant sa validité, comme les réponses d'inscription aujourd'hui.)
- Un ancien appareil qui active un compte en attente de validation.
- Un mot de passe conservé quelque part après son envoi.

## Contraintes trouvées dans le projet

- L'admin tourne sur ordinateur et Android, avec deux racines et deux écrans de réglages distincts. Les écrans de `ui/screens` sont partagés.
- Il n'existe ni tableau à colonnes ni glisser-déposer. Compose 1.7.3, aucune bibliothèque de réordonnancement.
- Les onglets admin ne dépendent aujourd'hui d'aucun interrupteur, et Android les numérote en dur.
- La règle générale `orgs/{orgId}/{document=**}` laisse tout membre (y compris `door` et `pos`) lire et écrire une nouvelle collection.
- `institutionSettings` est lisible par tous les membres : aucun secret ne peut y aller.
- Sur Android, l'app n'a pas d'accès durable aux API Google de l'utilisateur (`UnsupportedGoogleUserApiAuth`). Sur ordinateur oui (`GoogleUserApiAuth`, consentement incrémental).
- Le serveur n'a aucun point d'entrée HTTP, et une seule tâche planifiée (`photoBoothHourly`).
- Le site `webform/` existe en double dans `shared/src/commonMain/composeResources/files/webform/`, avec `functions/lib/index.js` construit. Les règles Firestore existent aussi en double. Les deux copies doivent rester identiques, des tests le vérifient.
- Le formulaire de création de compte crée aujourd'hui le profil sans validation, côté serveur (`onSignupDocument`) ou côté appareil après un délai (`processSignup`).
- Quand le verrou de mise à jour obligatoire est actif (`RequiredUpdateLock`), aucune écriture ne part.
- Textes : 7 langues dans l'app, 5 dans les pages web. Pas de tirets longs, pas de sous-titre qui répète le titre.

## Approches envisagées

### Où vivent les données

1. Collections Firestore écoutées en direct, sans copie Room (choisie). Même modèle que NoctuSpace et le PhotoBooth : `listenCollection` et `setPlainDocument`. Un déplacement apparaît ailleurs en quelques secondes, pas de migration Room, pas de passage par Sheets. Limite : le tableau se lit hors ligne avec les dernières données reçues, mais ne se modifie pas.
2. Tables Room synchronisées comme les invités. Fonctionne hors ligne, mais demande une migration, la file d'écritures, le codec Sheets, pour une page qu'on utilise au bureau avec du réseau.
3. Un gros réglage d'institution en JSON. Deux admins qui bougent deux cartes en même temps s'écraseraient.

### Qui vérifie le formulaire

1. Les appareils à l'ouverture de l'admin, et le serveur toutes les 15 minutes quand il est là. Les deux écrivent avec un identifiant déterministe par réponse et une création « seulement si absent » (choisie). Fonctionne sans serveur, et sans appareil ouvert quand le serveur existe.
2. Serveur seul. Impose les fonctions (offre Blaze) à toutes les associations.
3. Appareils seuls. Rien n'arrive tant que personne n'ouvre l'admin, et Android ne sait pas lire Google Forms.

### Qui crée le compte Workspace

1. L'appareil, avec le compte Google connecté de l'admin et un consentement supplémentaire (choisie, demandée par le propriétaire). Aucun pouvoir permanent n'est confié au serveur. Limite : ordinateur seulement, tant qu'Android n'a pas d'accès aux API Google.
2. Le serveur par délégation à l'échelle du domaine. Marcherait sur Android, mais donne au serveur le droit permanent de créer des comptes, et ajoute une étape de configuration dans la console d'administration.

### Comment retenir un compte en attente de validation

1. Un statut distinct `REVIEW` écrit par la page du formulaire quand la validation est demandée (choisie). Les anciens appareils et un ancien serveur ne traitent que `SUBMITTED` : ils ignorent ces réponses sans mise à jour obligatoire.
2. Un drapeau sur une réponse `SUBMITTED`. Un appareil pas à jour créerait le profil au bout de deux minutes.

## Découpage

Quatre parties, livrables l'une après l'autre. Chacune a son plan.

1. Le tableau : espace, onglet, colonnes, cartes, fiche, cases, ajout manuel, archives, réglages de base, règles.
2. Les formulaires : Google Forms, Google Sheets, CSV, vérification par le serveur, lien de réception.
3. Le compte NoctuList : création à la main, envoi du formulaire prérempli, validation, message de fin, doublons.
4. Le compte Google Workspace.

## Données

Tout est sous `orgs/{orgId}/`. Chaque document porte `schema: 1` et `lastModified` (millisecondes).

### `onboardingPeople/{personId}`

| Champ | Contenu |
|---|---|
| `status` | `ACTIVE`, `ARCHIVED` ou `DELETED` |
| `columnId` | colonne actuelle |
| `order` | nombre, position dans la colonne (ordre croissant) |
| `seen` | `false` tant que personne n'a ouvert la fiche d'une réponse importée |
| `createdAt`, `archivedAt` | millisecondes |
| `source` | `{ kind, responseId, receivedAt }`, `kind` parmi `GOOGLE_FORMS`, `GOOGLE_SHEETS`, `WEBHOOK`, `CSV`, `MANUAL` |
| `fields` | `{ fieldId: texte }`, uniquement les champs actifs |
| `edited` | `{ fieldId: true }` pour chaque champ corrigé à la main dans la fiche. Une table et non une liste, pour que deux corrections faites en même temps sur deux appareils se cumulent au lieu de s'écraser |
| `checks` | `{ checkId: { on, at, by } }`. Une case décochée garde sa clé avec `on: false`, parce qu'une écriture par fusion ne peut pas retirer une clé |
| `note` | texte libre, 2000 caractères au plus |
| `noctulist` | `{ state, formId, volunteerId, at }` |
| `workspace` | `{ state, address, createdAt, mailSentAt, signedInAt, errorCode }` |

Identifiant :
- Réponse importée : `r_` suivi des 24 premiers caractères hexadécimaux du SHA-256 de `kind|sourceId|responseId`. `sourceId` est l'identifiant du formulaire, de la feuille ou du lien.
- Ajout manuel : un NanoID.

Suppression : le document devient une pierre tombale. Il garde `status: DELETED`, `source`, `schema`, `lastModified`, et perd tout le reste. C'est ce qui empêche la réponse de revenir à la vérification suivante. Une personne ajoutée à la main est supprimée pour de bon.

Position : une carte déposée entre deux autres prend la moyenne de leurs `order`. En tête, le plus petit moins 1. Une nouvelle réponse arrive en tête de la colonne d'arrivée.

`noctulist.state` : `NONE`, `FORM_SENT`, `TO_REVIEW`, `ACTIVE`, `REFUSED`. Les états `FORM_SENT` et `TO_REVIEW` se déduisent aussi du document du formulaire (voir partie 3) : l'affichage se fie au formulaire quand il existe.

`workspace.state` : `NONE`, `CREATED`, `MAIL_SENT`, `DONE`, `FAILED`.

### `onboardingConfig/board`

- `columns` : liste ordonnée de `{ id, name }`, 12 au plus.
- `arrivalColumnId`.
- `checks` : liste ordonnée de `{ id, name }`, 8 au plus.

Créé à la première activation de l'espace, dans la langue de l'admin : colonnes « Nouvelles », « Contactées », « En intégration », « Comptes à créer », « Intégrées » ; cases « Visite » et « Formation ».

### `onboardingConfig/fields`

`fields` : liste ordonnée de champs.

| Propriété | Contenu |
|---|---|
| `id` | stable, généré |
| `label` | nom affiché |
| `target` | `FIRST_NAME`, `LAST_NAME`, `FULL_NAME`, `EMAIL`, `PHONE`, `BIRTH_DATE`, `AGE`, `GENDER` ou `CUSTOM` |
| `primary` | mis en avant dans la fiche |
| `active` | importé et affiché |
| `sourceKey` | clé de la question dans la source, vide pour un champ rempli à la main |

Les cibles autres que `CUSTOM` sont uniques. Seules `FIRST_NAME`, `LAST_NAME`, `EMAIL`, `PHONE`, `BIRTH_DATE` et `GENDER` servent à créer les comptes. `FULL_NAME` est coupé au premier espace quand prénom et nom manquent.

Le nom affiché sur la carte : prénom et nom, sinon nom complet, sinon e-mail, sinon « Sans nom ».

### `onboardingConfig/source`

`{ kind, sourceId, title, questions: [{ key, label }], serverAccount }`.

`questions` ne contient que des intitulés, jamais de réponses.

### `onboardingConfig/intake`

`{ cursor, lastCheckAt, lastCheckBy, lastCheckCount, lastErrorCode }`. L'état de la dernière vérification, écrit par l'appareil ou le serveur qui vient de vérifier. `lastCheckBy` vaut `DEVICE` ou `SERVER`. Séparé de `source` pour qu'un appareil de rôle `member` puisse vérifier le formulaire sans pouvoir le changer.

### `onboardingPrivate/webhook`

`{ token, createdAt }`. Le jeton du lien de réception. Lisible et modifiable par un admin d'organisation seulement.

### Réglages d'institution

Clés ajoutées à `InstitutionSettingsKeys`, toutes dans `FIREBASE_ONLY_KEYS` :

| Clé | Défaut | Rôle |
|---|---|---|
| `space_onboarding_enabled` | `false` | l'espace |
| `onboarding_server_check` | `false` | vérification par le serveur |
| `onboarding_prefill_enabled` | `true` | préremplir le formulaire NoctuList |
| `onboarding_prefill_fields` | prénom, nom, e-mail, téléphone | champs préremplis par défaut |
| `onboarding_workspace_enabled` | `false` | création de comptes Workspace |
| `onboarding_workspace_template` | vide | modèle d'adresse, vide = celui de NoctuSpace |
| `onboarding_workspace_mail` | vide | texte du mail d'accueil, vide = texte par défaut |
| `onboarding_duplicates_enabled` | `true` | signaler les personnes déjà bénévoles |
| `onboarding_archive_months` | `12` | suppression des archives, `0` = jamais |
| `volunteer_signup_review_enabled` | `true` | valider les comptes bénévoles créés par formulaire, avec ou sans l'Intégration |

### Règles Firestore (version 26)

Rappel : dans l'app, le rôle `member` est celui d'un appareil d'équipe, et l'admin de l'app demande en plus une carte admin sur l'appareil. Les règles ne voient que le rôle du compte de l'appareil, pas la carte. La restriction « admins seulement » est donc tenue par l'app (la page n'existe que dans l'admin), comme pour les bénévoles et les invités aujourd'hui. Les règles ajoutent une barrière de plus : les anciens rôles `door` et `pos` n'ont aucun accès.


- `onboardingPeople`, `onboardingConfig/board` et `onboardingConfig/intake` : lecture et écriture pour les membres de rôle `admin` ou `member`.
- `onboardingConfig/fields` et `onboardingConfig/source` : lecture pour `admin` et `member`, écriture pour l'admin d'organisation.
- `onboardingPrivate` : admin d'organisation seulement.
- Les trois collections sont retirées de la règle générale, en lecture (expression régulière) et en écriture (liste d'exclusion).
- `volunteerSignupForms` reste lisible par les membres comme aujourd'hui (les anciens appareils en ont besoin pour traiter les inscriptions). Ajout à la règle générale : modifier ou supprimer un formulaire au statut `REVIEW` demande le rôle `admin` ou `member`.
- Mêmes changements dans la copie de `composeResources`, et tests dans `firebase/tests`.

## Partie 1 : le tableau

### Espace et onglet

- Nouvel `AppSpace.ONBOARDING` et champ `onboarding` dans `EnabledSpaces`, disponible seulement avec Firebase. Interrupteur « Intégration » dans la page Espaces, sous le PhotoBooth, modifiable par un admin d'organisation.
- Nouvel `AdminTab.Onboarding`, entre Avantages et Paramètres. Icône `HowToReg`. Libellé « Intégration ».
- L'onglet n'existe que si l'espace est activé. Les deux racines doivent construire leurs onglets à partir de la liste visible, et non plus d'indices fixes. Un appareil qui est sur l'onglet quand l'espace est désactivé ailleurs revient au tableau de bord.
- Pastille sur l'onglet : nombre de cartes `seen: false`.
- L'espace n'a pas de carte sur l'écran d'accueil : il vit dans l'admin.

### Tableau

- Barre du haut : titre, état de la dernière vérification avec un bouton pour vérifier, recherche (nom, e-mail), bouton « Ajouter ».
- Colonnes côte à côte, défilement horizontal. Largeur d'une colonne entre 240 et 280 dp. En-tête : nom, nombre de cartes, menu.
- Menu de colonne : Renommer, Déplacer à gauche, Déplacer à droite, Supprimer. Supprimer une colonne qui contient des cartes demande confirmation et les envoie dans la colonne d'arrivée. La colonne d'arrivée se renomme mais ne se supprime pas.
- Bouton « + » après la dernière colonne.
- Carte : pastille aux initiales, nom, point de couleur si jamais ouverte, cases de suivi, et une étiquette d'état quand un compte est en cours (« Formulaire envoyé », « À valider », « Compte actif », « Refusé », « Lien expiré »).
- Les cases se cochent sur la carte, sans ouvrir la fiche.
- Pied : bouton « Archives » avec leur nombre, et le total des personnes en cours.
- Tableau vide : une phrase et un bouton vers les réglages du formulaire pour un admin d'organisation, « Ajouter » pour les autres.

### Glisser-déposer

- À la souris : le déplacement commence après quelques pixels. Au doigt : après un appui long.
- La carte suit le pointeur au-dessus du tableau, la colonne survolée se colore, un trait montre où elle se posera. Le tableau défile quand on approche d'un bord.
- Au dépôt : écriture de `columnId` et `order`. Sortir une carte de la colonne d'arrivée met `seen` à `true`.
- Chaque carte a aussi un menu « Déplacer vers », pour le clavier et le téléphone.
- Construit à la main avec `pointerInput`. Pas de nouvelle bibliothèque.

### Téléphone

Sous 600 dp de large : une colonne par écran, on passe de l'une à l'autre en balayant, avec les noms de colonnes en haut. Pas de glisser-déposer entre colonnes, le menu « Déplacer vers » le remplace. La fiche s'ouvre en plein écran.

### Fiche

Panneau à droite sur écran large (au moins 840 dp), plein écran sinon. De haut en bas :

1. Nom, date et origine de l'inscription, sélecteur de colonne.
2. Bloc des champs mis en avant. E-mail et téléphone ont un bouton copier.
3. Suivi : une ligne par case, avec la date et la personne qui l'a cochée quand elles sont connues.
4. Comptes : NoctuList et Google Workspace (parties 3 et 4). Le bloc n'apparaît que lorsqu'au moins une de ces parties est disponible.
5. Autres réponses : les champs actifs non mis en avant, dans un style plus discret.
6. Note.
7. En bas : Archiver, Supprimer.

Chaque valeur se corrige sur place, et le champ est alors noté dans `edited`. Ouvrir la fiche met `seen` à `true`.

### Ajouter, archiver, supprimer

- « Ajouter » ouvre une fenêtre avec les champs actifs. La personne arrive dans la colonne d'arrivée, `source.kind = MANUAL`, déjà vue.
- Archiver : `status = ARCHIVED`, la carte quitte le tableau et garde sa colonne.
- Fenêtre Archives : liste avec recherche, « Restaurer » et « Supprimer ».
- Supprimer demande toujours confirmation et dit que c'est définitif.
- Archives plus anciennes que `onboarding_archive_months` : supprimées à l'ouverture de l'admin par un appareil, et par le serveur quand il tourne.

### Service et synchronisation

- Un `OnboardingService` dans `commonMain`, sur le modèle de `VolunteerPortalService` : il écoute `onboardingPeople` et `onboardingConfig`, expose des `StateFlow`, et porte toutes les écritures. Le ViewModel le crée quand l'espace est actif et l'admin ouvert, et l'arrête sinon.
- Les écritures de carte sont des fusions de champs (`merge`), pour que deux admins qui modifient deux aspects d'une même carte ne s'écrasent pas.
- Nouvelle méthode de passerelle « créer si absent » (transaction), utilisée par les imports.
- Verrou de mise à jour obligatoire actif : le tableau s'affiche, toutes les actions sont inactives.
- Hors ligne : dernières données reçues, actions inactives, avec le message hors ligne habituel de l'app.

### Réglages

Page « Intégration » dans les paramètres, visible quand l'espace est activé (comme PhotoBooth), sur ordinateur et Android, construite avec `SettingsKit`. Blocs, dans cet ordre :

1. Formulaire (partie 2).
2. Champs : un tableau question, champ NoctuList, « En avant », « Actif », et « Ajouter un champ rempli à la main ». En partie 1, seuls les champs manuels existent, avec les cibles prénom, nom, e-mail, téléphone créées par défaut.
3. Colonnes : liste réordonnable, renommer, supprimer, ajouter.
4. Cases de suivi : étiquettes, ajouter, supprimer. Supprimer une case la retire de toutes les fiches, après confirmation (son état reste dans les documents et n'est plus lu).
5. Comptes (parties 3 et 4).
6. Données : doublons (partie 3), suppression des archives.

Colonnes et cases se modifient par `admin` et `member`. Le reste par l'admin d'organisation ; les autres voient les blocs grisés avec la phrase déjà utilisée dans Espaces.

## Partie 2 : les formulaires

### Relier un formulaire

Bloc « Formulaire » des réglages. Quatre choix :

| Source | Comment | Vérification |
|---|---|---|
| Google Forms | choisi avec le compte Google connecté, sur ordinateur | appareils (ordinateur) et serveur |
| Google Sheets | adresse de la feuille de réponses, première ligne = questions | appareils (ordinateur) et serveur |
| Lien de réception | une adresse à coller dans Tally, Typeform, Jotform ou le formulaire d'un site | serveur, à l'arrivée |
| Fichier CSV | import à la main | à chaque import |

Une fois la source reliée, ses questions sont lues et deviennent des champs :
- reconnaissance automatique par l'intitulé pour prénom, nom, nom complet, e-mail, téléphone, date de naissance, âge, genre (français, anglais, et les autres langues de l'app quand c'est simple) ;
- les autres questions deviennent des champs libres, actifs, non mis en avant ;
- l'admin corrige dans le bloc « Champs ».

Changer de formulaire garde les cartes existantes. Les champs sans question correspondante deviennent des champs manuels.

« Réimporter les réponses » (Google Forms, Sheets) relit tout et met à jour `fields` des cartes existantes, sans toucher à leur colonne, leurs cases, leur note ni leurs comptes, ni aux valeurs corrigées à la main (`edited`). Utile après une correction des champs.

### Vérification par un appareil

- Déclenchée à l'ouverture de l'admin (`setAdminPanelActive(true)`), à l'ouverture de l'onglet si la dernière vérification a plus de 2 minutes, et par le bouton.
- Seulement si l'appareil a un accès Google avec le bon consentement. Sinon l'état affiché le dit, sans erreur.
- Google Forms : API Forms, `forms.get` pour les questions, `forms.responses.list` filtré sur `cursor` moins 10 minutes. Consentements `forms.body.readonly` et `forms.responses.readonly`, demandés au moment de relier le formulaire.
- Google Sheets : lecture de la feuille avec `spreadsheets.readonly`, déjà connu de l'app. `responseId` = la valeur de la première colonne quand c'est un horodatage (cas des feuilles de réponses Google Forms, Tally, Typeform et Jotform), sinon le SHA-256 de la ligne entière. Dans ce second cas, corriger une ligne dans la feuille crée une nouvelle carte : les réglages le signalent quand la feuille n'a pas de colonne d'horodatage.
- Pour chaque réponse : calcul de l'identifiant, création si absent. Puis mise à jour de `onboardingConfig/intake` (`cursor`, `lastCheck…`).
- Une réponse modifiée après coup dans le formulaire ne met pas la carte à jour. « Réimporter les réponses » le fait.
- Les valeurs sont nettoyées : espaces, longueur maximale de 2000 caractères par champ, 60 champs au plus.

### Vérification par le serveur

- Fonction planifiée `onboardingCheck`, toutes les 15 minutes, pour les organisations qui ont l'espace et `onboarding_server_check` activés et une source Google Forms ou Sheets.
- Le serveur lit le formulaire sous son propre compte de service. L'admin partage le formulaire (collaborateur) ou la feuille (lecteur) avec l'adresse de ce compte. Le serveur écrit cette adresse dans `source.serverAccount`, et les réglages l'affichent avec un bouton copier et l'explication du partage dès que l'interrupteur est activé.
- Jeton : demandé au serveur de métadonnées avec les portées voulues. À confirmer par un essai au début de cette partie ; si cela ne marche pas, signature par IAM Credentials comme dans `workspace.ts`.
- Même logique d'import que l'appareil, avec `create()` qui échoue si le document existe.
- La même tâche supprime les archives trop anciennes.
- Journal : identifiants et codes seulement, jamais de contenu.

### Lien de réception

- Première fonction HTTP du projet : `onboardingHook`, appelée par une réécriture d'hébergement `/h/**`. Adresse donnée à l'admin : `https://<site>/h/{orgId}/{token}`.
- Le jeton (32 caractères aléatoires) est créé dans `onboardingPrivate/webhook` quand l'admin choisit cette source. Bouton « Nouveau lien » pour le remplacer.
- La fonction accepte `POST` en JSON ou en formulaire encodé, 64 Ko au plus. Jeton comparé en temps constant, mauvais jeton = 404.
- Formats reconnus : Tally (`data.fields`, `data.responseId`), Typeform (`form_response.answers` et `definition.fields`, `token`), Jotform (`submissionID`, champs à plat), et tout objet JSON à plat. Sans identifiant fourni, `responseId` = SHA-256 du corps.
- Elle met à jour `source.questions` avec les intitulés reçus. Pour préparer les champs, l'admin envoie une réponse de test : les réglages le demandent tant qu'aucune question n'est connue.
- Limite : 60 réponses par heure et par organisation, comptées dans un document. Au-delà, 429.
- Disponible seulement quand le site est déployé avec ses fonctions. Sinon le choix est grisé avec l'explication.
- Risque : certaines organisations Google Cloud interdisent les fonctions publiques. Dans ce cas le déploiement de cette fonction échoue seul, sans bloquer les autres, et l'admin passe par Google Sheets (Tally, Typeform et Jotform savent tous écrire dans une feuille).

### CSV

Choix du fichier, première ligne = questions, mêmes champs, même création si absent, `responseId` calculé comme pour Google Sheets. Séparateur virgule ou point-virgule détecté, UTF-8.

## Partie 3 : le compte NoctuList

Le bloc « Comptes » de la fiche propose « Envoyer le formulaire » et « Créer à la main ». « Envoyer le formulaire » demande NoctuSpace activé et le site public, comme les liens d'inscription actuels (`isVolunteerSignupLinkAvailable`).

### Créer à la main

Ouvre la fenêtre d'ajout de bénévole existante, préremplie avec prénom, nom, e-mail, téléphone, date de naissance et genre de la fiche. À la confirmation, le bénévole est créé par le chemin habituel (l'accès NoctuSpace automatique s'applique s'il est activé), et la carte passe à `ACTIVE` avec `volunteerId`. Pas de validation : c'est un admin qui crée.

### Envoyer le formulaire

Fenêtre « Envoyer le formulaire » :
- interrupteur « Préremplir avec ses réponses », selon `onboarding_prefill_enabled` ;
- une ligne par champ possible (prénom, nom, e-mail, téléphone, date de naissance, genre) avec case, valeur, et correction sur place. Cases cochées selon `onboarding_prefill_fields` ;
- le lien, avec copie et code QR ;
- « Envoyer par e-mail » à l'adresse de la fiche, par le Gmail de l'appareil, sinon par le relais du site (`SiteMailRelay`). Texte fixe et traduit, au nom de l'association.

Le document `volunteerSignupForms/{formId}` gagne trois champs, écrits par l'app à la création :
- `prefill` : les valeurs choisies ;
- `onboardingPersonId` ;
- `reviewRequired` : selon `volunteer_signup_review_enabled`.

Le genre libre du formulaire d'origine n'est prérempli que s'il se reconnaît sans doute parmi les valeurs du formulaire NoctuList.

La page `signup.js` remplit ses champs avec `prefill`. La personne peut tout modifier, et choisit son mot de passe comme aujourd'hui.

Le lien reste valable 7 jours. Passé ce délai sans réponse, la carte affiche « Lien expiré » et on peut renvoyer un formulaire.

Note : les valeurs préremplies sont lisibles par qui possède le lien, pendant sa validité. C'est le même niveau de confiance que le lien lui-même, et l'admin choisit ce qu'il y met.

### Validation

Le réglage « Valider les comptes avant de les activer » (`volunteer_signup_review_enabled`, activé par défaut) concerne tous les formulaires de création de compte bénévole : ceux envoyés depuis une fiche d'Intégration et ceux créés depuis l'écran Bénévoles. Il se trouve dans la page « En ligne », dans le bloc NoctuSpace, parce qu'il ne dépend pas de l'espace Intégration. Le bloc Comptes des réglages d'Intégration affiche son état avec un raccourci vers cette page. Les formulaires d'invités gardent leur comportement actuel.

`reviewRequired` est écrit sur chaque nouveau formulaire bénévole selon ce réglage.

Les comptes à valider se lisent dans la collection `volunteerSignupForms` (statut `REVIEW`), écoutée en direct, et non dans la liste locale à l'appareil : la validation se fait depuis n'importe quel appareil.

Où valider :
- formulaire envoyé depuis une fiche : sur la carte et dans la fiche ;
- formulaire créé depuis l'écran Bénévoles : une ligne « Comptes à valider » avec leur nombre en haut de cet écran, qui ouvre la même fenêtre de relecture, sans comparaison avec un préremplissage.

Quand `reviewRequired` est vrai :
- la page écrit `status: REVIEW` au lieu de `SUBMITTED`. La règle Firestore l'impose : `REVIEW` si et seulement si `reviewRequired` ;
- ni le serveur ni les appareils ne traitent une réponse `REVIEW` ;
- la carte (ou la ligne de l'écran Bénévoles) affiche « À valider » et ouvre la fenêtre de relecture : les valeurs envoyées, celles que la personne a changées par rapport au préremplissage, la photo. Si un bénévole existe déjà avec cet e-mail, la fenêtre l'annonce : valider reliera le compte à ce profil au lieu d'en créer un. La maquette montrait « e-mail confirmé » : retiré, l'app n'a aucun moyen de le savoir sans mécanisme serveur de plus, et NoctuSpace exige déjà un e-mail confirmé pour s'ouvrir ;
- valider et refuser se font depuis l'admin de l'app ;
- « Valider » passe le document à `SUBMITTED` avec `reviewedAt`. Aucun mail n'est envoyé, ni à la validation ni au refus : la personne ouvre Noctuspace avec le lien reçu à la fin du formulaire. Le traitement habituel crée le bénévole. Le traitement, serveur ou appareil, écrit ensuite `noctulist.state = ACTIVE` et `volunteerId` sur la fiche quand `onboardingPersonId` est présent ;
- « Refuser et supprimer » passe le document à `REFUSED`. Le serveur supprime la photo et le document, et le compte de connexion seulement s'il a été créé par ce formulaire : créé après le formulaire, et relié à aucun bénévole ni invité. Un compte NoctuSpace qui existait déjà n'est pas supprimé : il sert à un autre profil (un invité permanent, par exemple), et le supprimer lui retirerait un accès sans rapport avec cette demande. Dans tous les cas, la demande refusée n'ouvre aucun accès : aucun profil bénévole n'est créé ni relié. Sans serveur, l'appareil supprime la photo et le document après 2 minutes ; le compte de connexion reste, sans aucun accès. La carte passe à `REFUSED`.

Pendant l'attente, l'écran de fin du formulaire dit que le compte sera activé après validation par l'équipe. Le texte de NoctuSpace pour une personne connectée sans profil doit rester juste dans ce cas, à vérifier et ajuster.

### Message de fin

L'écran de fin du formulaire nomme Noctuspace : le compte est prêt, la personne retrouve son profil sur Noctuspace, avec le bouton qui y mène. Affiché pour tous les formulaires de création de compte, puisque ce formulaire ouvre toujours un accès NoctuSpace. Variante « après validation » quand `reviewRequired`. Textes dans les 5 langues de `portal-i18n.js`, dans les deux copies du site.

### Doublons

Si `onboarding_duplicates_enabled` : une fiche dont l'e-mail ou le téléphone correspond à un bénévole existant affiche un bandeau « Déjà bénévole » avec son nom et « Lier à ce profil », qui met la carte à `ACTIVE`. La comparaison se fait sur l'appareil, sur les bénévoles déjà en mémoire.

## Partie 4 : le compte Google Workspace

### Activation

Interrupteur « Créer des comptes Google Workspace » dans le bloc Comptes des réglages, désactivé par défaut. Éteint, rien n'apparaît sur les fiches.

Sous l'interrupteur :
- Adresse : le modèle, avec la mention « comme pour NoctuSpace » tant que `onboarding_workspace_template` est vide. Même syntaxe et même code que `PortalGoogleAddressTemplate`.
- Mail d'accueil : texte modifiable, avec les repères `{prénom}`, `{adresse}`, `{mot de passe}`, `{association}`.
- Une aide « ? » qui explique les prérequis : API Admin SDK activée dans le projet Google de l'association, compte connecté administrateur du domaine, et le coût éventuel d'une licence selon l'offre (gratuit avec Workspace for Nonprofits).

Ordinateur seulement. Sur Android, la fiche montre l'état du compte et indique que la création se fait depuis un ordinateur.

### Créer

Bouton « Créer le compte » sur la fiche. Au premier usage sur un appareil, demande du consentement `admin.directory.user`.

Fenêtre :
- adresse proposée d'après le modèle, modifiable ;
- adresse personnelle qui recevra le mail d'accueil, prise sur la fiche ;
- bouton « Créer ».

Déroulé, montré en trois étapes dans la fenêtre et rappelé sur la fiche :

1. Compte créé. `users.insert` avec prénom, nom, adresse, mot de passe aléatoire de 16 caractères, changement de mot de passe obligatoire à la première connexion, e-mail de récupération. État `CREATED`.
2. Mail d'accueil envoyé, par le Gmail de l'appareil ou le relais du site. État `MAIL_SENT`. Si l'envoi échoue, le mot de passe provisoire est montré une seule fois à l'admin avec un bouton copier.
3. Première connexion faite et mot de passe choisi. Lu avec `users.get` (`lastLoginTime`, `changePasswordAtNextLogin`) à l'ouverture de la fiche et à chaque vérification, sur un appareil qui a le consentement. État `DONE`.

Les maquettes montraient quatre étapes. Google fait choisir le mot de passe pendant la première connexion, donc les deux dernières n'en font qu'une.

Le mot de passe provisoire n'est jamais écrit dans la fiche ni dans un réglage. Par le relais du site, il passe dans le mail en attente (`mailOutbox`) jusqu'à l'envoi.

« Renvoyer le mail » crée un nouveau mot de passe provisoire (`users.update`) et renvoie le mail.

Erreurs, en clair :
- compte connecté non administrateur ;
- adresse déjà prise : la fenêtre propose la suivante libre (`lea.martin2`) ;
- domaine inconnu de ce Workspace ;
- limite de licences atteinte ;
- API non activée, avec le renvoi vers l'aide.

Archiver ou supprimer une fiche ne touche jamais au compte Workspace.

## Textes

- Clés ajoutées dans les 7 langues de `composeResources`, et dans le jeu Android quand la racine Android en a besoin (libellé de l'onglet). `scripts/check-i18n.py` doit passer.
- Pages web : 5 langues.
- Ton de l'app : phrases courtes, tutoiement en français, pas de tirets longs, sous-titre seulement quand il apporte une information.

## Tests

- Unitaires (`commonTest`) : identifiant de réponse, position des cartes, reconnaissance des intitulés, nettoyage des valeurs, lecture CSV, états déduits d'un formulaire, `EnabledSpaces`, réglages.
- Fonctions (`node --test`) : analyse des quatre formats du lien de réception, jeton, limite, import idempotent, validation et refus d'un compte, refus qui épargne un compte déjà existant.
- Règles (`firebase/tests`) : un appareil `door` ne lit pas les fiches et ne valide pas un compte, un `member` ne modifie pas la source mais écrit l'état de vérification, la page publique n'écrit `REVIEW` que si `reviewRequired`, et ne touche ni à `prefill` ni à `reviewRequired`.
- Copies identiques du site et des règles : tests existants.
- À la main, en session de test isolée : glisser-déposer à la souris et au doigt, deux appareils côte à côte, téléphone, thème clair et sombre.

## Mise en ligne

- Règles version 26 (partie 1) à déployer avant d'activer l'espace. La partie 3 ajoute la règle sur les formulaires de compte et monte encore la version.
- Parties 2 (serveur, lien de réception) et 3 : hébergement et fonctions à redéployer ensemble.
- Mise à jour facultative. Un ancien appareil ne voit pas l'espace et ne traite pas les réponses `REVIEW`.
- Règles et site doivent partir ensemble : avec les nouvelles règles et l'ancienne page, un formulaire soumis à validation ne peut pas être envoyé. À vérifier par le constructeur : si l'app connaît la version du site déployé, n'écrire `reviewRequired` que lorsque le site la gère.
- Changement de comportement à annoncer : après la mise à jour, les comptes créés par formulaire attendent une validation. Le réglage se désactive dans « En ligne ».
- L'espace Intégration est désactivé par défaut.

## Laissé au constructeur

- La forme exacte de la refonte des onglets Android.
- Le détail des animations du glisser-déposer.
- Le découpage en fichiers de l'écran et du service.
- L'identité affichée dans « cochée par » : le nom du membre connecté quand il existe, sinon rien.
- Le texte par défaut du mail d'accueil et du mail d'envoi du formulaire.

## Mes choix, à vérifier

Ces points n'ont pas été discutés. Je les ai tranchés ainsi :

- Formulaire relié, champs et réglages de comptes : modifiables par l'admin d'organisation seulement, comme la page Espaces.
- La validation est activée par défaut, donc aussi pour les associations déjà en service.
- Les formulaires d'invités ne passent pas par la validation.
- Un seul formulaire relié à la fois.
- Sans serveur, un compte refusé garde un identifiant de connexion orphelin, sans accès.
- Trois étapes Workspace au lieu de quatre.
- La fenêtre de validation n'indique pas si l'e-mail est confirmé.
- Un refus ne supprime jamais un compte NoctuSpace qui existait avant le formulaire.
- Une réponse corrigée dans le formulaire d'origine ne change la carte qu'avec « Réimporter », et jamais une valeur corrigée à la main dans la fiche.
- Création Workspace et lecture de Google Forms par un appareil : ordinateur seulement.
- Les cartes se réordonnent aussi à l'intérieur d'une colonne.
- Supprimer une réponse importée laisse une trace sans donnée personnelle, pour qu'elle ne revienne pas.
- Pas de modification du tableau hors ligne.
