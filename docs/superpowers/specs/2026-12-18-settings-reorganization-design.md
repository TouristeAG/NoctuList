# Rangement des paramètres : spec de conception

Date : 2026-12-18 · Statut : rangement et maquettes validés en discussion.

## 1. Objectif

Les paramètres admin ont trop grossi. Sur ordinateur, la barre latérale est une liste plate de
18 entrées sans groupes. Sur Android, tout tient sur une seule page très longue faite de 16 cartes
repliables qui s'ouvrent sur place, et on s'y perd dès qu'une carte est ouverte.

On range les paramètres en trois groupes, on rend les catégories dépliables pour atteindre une
sous-partie en un clic, on remplace la page unique du téléphone par un accueil et de vraies pages,
et on déplace quelques réglages mal placés.

## 2. Buts, hors périmètre, à éviter

Buts :

- trois groupes (Association, Données, Appareil) sur les deux plateformes, avec le même rangement ;
- catégories dépliables sur ordinateur, avec accès direct aux sous-parties ;
- accueil + pages + recherche sur téléphone ;
- animations de dépliement courtes et peu coûteuses ;
- quelques pages mieux rangées (section 6).

Hors périmètre :

- la page « Intégration » (elle n'existe pas encore ; sa place est prévue dans le groupe
  Association, après Espaces) ;
- le contenu des pages Synchronisation, E-mails, Lecteur NFC, Développeur, au-delà des ancres ;
- les variantes réduites (Billetterie, POS, Vestiaire, PhotoBooth) : elles gardent leurs entrées et
  leur rendu actuels.

À éviter :

- perdre un réglage ou changer une condition d'affichage (rôle admin, backend Firebase ou Sheets,
  espaces activés) ;
- des animations qui font recomposer toute la page ou qui tournent quand rien ne bouge ;
- du texte sous les titres qui n'apporte rien (règle du projet), et des tirets cadratins dans les
  libellés.

## 3. Le rangement (variante complète)

Chaque catégorie peut avoir des enfants de trois sortes :

- **sous-page** : l'enfant est une page à part entière ;
- **ancre** : l'enfant est un bloc de la page, on y défile ;
- **lien** : l'enfant ouvre un écran de gestion existant.

| Groupe | Catégorie | Enfants | Sorte |
|---|---|---|---|
| Association | Association | Logo, Noms des rangs, Devise et crédits | ancre |
| | Espaces | | |
| | Catalogue | Types de shifts, Articles de vente, Lieux, Vestiaire, Formulaires guestlist | lien |
| | E-mails | (la page a déjà ses onglets Bénévoles / Guests) | |
| | PhotoBooth | | |
| Données | Synchronisation | Firebase : Connexion, Équipe, Sauvegarde. Sheets : Connexion, Synchronisation | sous-page |
| | En ligne | Site public, Fonctions | ancre |
| | Maintenance | Bénévoles, Mises à jour, Réinitialisation | ancre |
| Appareil | Apparence | Thème, Animations, Affichage | ancre |
| | Langue et dates | | |
| | Lecteur NFC | Ordinateur seulement : Première configuration, Dépannage | ancre |
| | Annonces | | |
| | À propos | | |
| | Développeur | | |

Les conditions actuelles restent : PhotoBooth seulement si l'espace est activé, les liens Articles
de vente, Vestiaire et Formulaires guestlist selon leurs conditions actuelles, Équipe / En ligne /
Sauvegarde seulement en Firebase avec les droits actuels, Devise et crédits : la marge de crédit
seulement si l'espace POS est activé. Une catégorie dont il ne reste qu'un enfant, ou aucun, n'est
pas dépliable.

Les ancres suivent les blocs qui existent déjà : la page En ligne garde ses deux blocs (site
public, fonctions) sans être redécoupée, et le Lecteur NFC n'a pas d'enfants sur Android, où sa
page est un seul bloc. Le modèle reçoit donc aussi la plateforme.

« En ligne » est la page « Fonctions en ligne » actuelle, renommée dans le menu et dans son titre.

## 4. Approches

1. **Modèle de navigation partagé + rendu par plateforme (retenue).** Un modèle pur dans
   `commonMain` décrit groupes, catégories et enfants selon la variante, le backend, le rôle et les
   espaces. La barre latérale ordinateur et l'accueil Android le lisent tous les deux. Les deux
   écrans gardent leur gros composable et son état local : on ne fait que changer ce qui est
   affiché. Le rangement est testable sans interface et ne peut pas diverger entre plateformes.
2. **Réécrire les deux écrans en pages `commonMain`.** Plus propre à terme, mais l'écran Android
   fait 5 100 lignes avec un état local partagé par toutes les cartes : le risque de régression est
   sans rapport avec la demande.
3. **Ne toucher que la présentation de chaque plateforme, sans modèle commun.** Le plus court, mais
   deux rangements écrits à la main qui divergeront à la prochaine page ajoutée.

## 5. Comportement

### Ordinateur

- La barre latérale montre le titre, puis les trois groupes avec un petit titre de groupe chacun.
- Une catégorie dépliable porte un chevron à droite.
  - Clic sur la ligne : ouvre la page et déplie la catégorie ; les autres se replient. Pour une
    catégorie à sous-pages, c'est la première sous-page qui s'ouvre.
  - Clic sur le chevron : déplie ou replie sans changer de page.
  - Clic sur un enfant : sous-page, elle s'ouvre ; ancre, la page s'ouvre et défile jusqu'au bloc ;
    lien, l'écran de gestion s'ouvre.
- La sélection est mise en avant sur l'enfant s'il y en a un de sélectionné, sinon sur la catégorie.
- La page ouverte à l'arrivée est la première de la liste (Association en variante complète).
- Les variantes réduites gardent une liste plate, sans titres de groupe ni chevrons.
- La liste défile toujours dans une fenêtre basse (le test existant doit continuer à passer).

### Téléphone et tablette Android (variante complète)

- **Accueil** : titre, champ de recherche, puis une carte par groupe avec une ligne par catégorie
  (icône, nom, chevron). Sous le nom, une ligne grise seulement quand elle informe : la liste des
  enfants (« Logo, rangs, devise ») ou la langue actuelle pour Langue et dates.
- **Page** : barre du haut avec retour et nom de la catégorie. Le retour système revient à
  l'accueil. Sous la barre, une rangée de puces quand la catégorie a des enfants : pour des
  sous-pages elles servent d'onglets, pour des ancres elles font défiler jusqu'au bloc. Catalogue
  affiche ses liens en lignes, sans puces.
- **Recherche** : filtre catégories et enfants par leur nom, sans tenir compte des majuscules ni
  des accents. Toucher un résultat ouvre la page au bon endroit. Aucun résultat : une ligne le dit.
- L'ouverture demandée de la page Association (déjà existante) ouvre directement cette page.
- L'état « carte ouverte » mémorisé par catégorie ne sert plus en variante complète.
- Les variantes réduites gardent leur page actuelle avec ses cartes repliables.
- Style : celui des pages Synchronisation actuelles (`SettingsKit` : `SettingsBlock`,
  `SettingsRow`), cartes plates à coins arrondis, lignes séparées par un filet. Le texte de cette
  section fait référence ; il n'y a pas de maquette au pixel près.

### Animations

- Dépliement : apparition des enfants par extension verticale et fondu, environ 160 ms ; le
  chevron tourne de 90° sur la même durée. Seuls les enfants de la catégorie touchée sont animés.
- Téléphone : passage accueil ↔ page par fondu et léger glissement, environ 180 ms. Les cartes
  repliables qui restent dans les variantes réduites prennent le même dépliement.
- Défilement vers une ancre : animé.
- Tout est coupé net quand le réglage « Animations de pages » est désactivé.
- Aucune animation infinie, aucun flou, aucune ombre animée.

## 6. Pages mieux rangées

1. **Devise et marge de crédit** quittent Langue pour un bloc « Devise et crédits » dans
   Association (variante complète, deux plateformes). Le message « réservé aux admins » les suit.
   Dans les variantes réduites, rien ne bouge.
2. **Langue** devient « Langue et dates » : langue, format de date et d'heure, changement de jour.
3. **Apparence** est découpée en trois blocs titrés : Thème (mode, couleurs, disposition du menu
   admin), Animations (animations de pages, fonds animés), Affichage (compteur de personnes,
   horloge, graphiques). Sur Android, la carte « Animations » séparée y est fusionnée en variante
   complète, et les réglages propres à Android se rangent ainsi : icône de l'application dans
   Thème, animations saisonnières dans Animations, échelle de résolution dans Affichage.
4. **Maintenance** est découpée en trois blocs titrés : Bénévoles (voir les actifs, nettoyer les
   inactifs), Mises à jour (rechercher, sources), Réinitialisation (vider le cache, réinitialisation
   d'usine, désinstallation des données). En variante complète, la réinitialisation n'apparaît
   qu'ici ; dans les variantes réduites elle reste dans À propos comme aujourd'hui.
5. **Synchronisation** regroupe Connexion, Équipe et Sauvegarde sous une seule entrée.

## 7. Contraintes

- Libellés nouveaux dans les ressources Compose partagées, dans les 7 langues.
- Pas de changement de données, de règles Firebase ni de clés de réglages synchronisés.
- Le modèle de navigation est couvert par des tests unitaires : contenu par variante, par backend,
  par rôle, par espaces activés, et recherche.

## 8. Laissé à l'implémentation

- Noms des types, découpage en fichiers, mécanisme d'ancre (par exemple `BringIntoViewRequester`
  enregistré par identifiant).
- Titre de l'en-tête de page sur ordinateur pour une sous-page.
- Suppression ou non des méthodes « carte ouverte » devenues inutiles dans `SettingsManager`.
- Icônes des nouvelles entrées.

## 9. Écarts constatés à l'implémentation

- E-mails n'a pas de sous-catégories : la page a déjà ses onglets Bénévoles / Guests.
- Android, Apparence : les blocs se suivent dans l'ordre Thème, Affichage, Animations, et l'échelle
  de résolution reste dans Thème (elle est imbriquée dans le sélecteur de couleurs).
- Android, Catalogue : la page garde ses cartes actuelles avec leur bouton, plutôt que des lignes.
- Une sous-catégorie touchée reste mise en avant même si on défile ensuite à la main.
