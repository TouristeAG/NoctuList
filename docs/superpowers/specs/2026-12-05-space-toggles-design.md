# Activer ou désactiver les espaces Billetterie, POS et Vestiaire

## Pourquoi

Une organisation n'utilise pas forcément tous les espaces. Un espace inutilisé encombre l'accueil, les réglages et les autres espaces (bouton POS dans la Billetterie, par exemple). L'admin doit pouvoir le retirer complètement.

## Décidé avec le propriétaire

- Trois interrupteurs dans les réglages admin : Billetterie, POS, Vestiaire.
- Par défaut : Billetterie et POS activés, Vestiaire désactivé.
- Un espace désactivé disparaît partout : carte de l'accueil, réglages, boutons qui y mènent depuis les autres espaces.
- POS désactivé, option A : on masque le POS et ce qui en dépend directement. Les crédits continuent d'exister (soldes, crédits de shift, comptes des invités temporaires, solde sur le portail). Rien n'est effacé, réactiver le POS remet tout comme avant.
- Approche 1 : réglage d'organisation synchronisé, modifiable par un admin d'organisation, suivi par tous les appareils.

## Approches envisagées

1. Réglage d'organisation synchronisé (choisie) : réutilise le mécanisme des réglages d'institution (`InstitutionSettingsKeys`, Firestore `institutionSettings/{key}`, onglet Settings de Sheets). Un admin règle une fois, tous les appareils suivent. Pas de changement de règles Firestore : `institutionSettings/{key}` accepte déjà toute clé en écriture pour un admin d'organisation.
2. Réglage par appareil : permettrait une tablette « Billetterie seulement », mais chaque appareil devrait être réglé à la main. Ne correspond pas à « un module qu'on n'utilise pas ».
3. Approche 1 plus verrou serveur (règles Firestore qui refusent les ventes POS) : protège contre les anciennes versions, mais demande une modification et un déploiement des règles, et bloquerait une ancienne tablette en plein service. Trop lourd.

## Ce qui change

### Réglage

- Trois clés d'institution : `space_ticketing_enabled` (défaut `true`), `space_pos_enabled` (défaut `true`), `space_cloakroom_enabled` (défaut `false`).
- Billetterie et POS sont synchronisés avec Firebase et avec Sheets. Le Vestiaire reste réservé à Firebase : sa clé va dans `FIREBASE_ONLY_KEYS`, et l'espace n'est disponible que si le backend est Firebase **et** l'interrupteur est activé.
- Un seul état lu partout : un `StateFlow` des espaces disponibles dans le ViewModel, recalculé quand le réglage change localement ou arrive par la synchronisation. `isCloakroomEnabled()` devient « Firebase et interrupteur activé ».

### Page « Espaces » dans les réglages admin

- Nouvelle page dans les réglages admin complets (barre latérale sur ordinateur, catégorie sur Android), avec trois interrupteurs. Chaque interrupteur reprend la description de la carte d'accueil (« Gestion de la guestlist et avantages bénévoles », etc.).
- Une ligne en haut : un espace désactivé disparaît de l'accueil et des réglages sur tous les appareils de l'organisation.
- Modifiable seulement par qui peut modifier les réglages d'organisation (`canEditSyncedInstitutionSettings`) ; les autres voient les interrupteurs grisés.
- Sur Sheets, l'interrupteur Vestiaire n'apparaît pas.

### Billetterie désactivée

- Carte Billetterie retirée de l'accueil (ordinateur, tablette, téléphone).
- Réglage « la Billetterie peut accepter ou refuser les formulaires » (page En ligne) masqué.

### POS désactivé

- Carte POS retirée de l'accueil.
- Boutons POS retirés de l'accueil Billetterie (téléphone, et les emplacements de l'accueil large) et de l'écran de scan du Vestiaire.
- Dashboard : carte du rapport comptable POS et graphiques de ventes POS masqués.
- Réglages admin : gestion des articles du POS (Catalogue) et tampon de crédit d'achat (Langue et région) masqués.

### Vestiaire désactivé

- Carte Vestiaire retirée de l'accueil (déjà le cas quand il n'est pas disponible).
- Gestion des cartes du Vestiaire (Catalogue) masquée.

### Les trois désactivés

- Le réglage Annonces « envoi depuis la Billetterie, le bar et le Vestiaire » est masqué : plus aucun espace ne peut envoyer.

### Pendant l'utilisation

- Si un espace est désactivé pendant qu'un appareil s'y trouve, l'appareil revient à l'accueil. Même chose au démarrage si l'état restauré ouvre un espace désactivé.

## Non-objectifs

- Les crédits, les soldes et le portail web ne changent pas (option A).
- La catégorie de produits POS « Vestiaire » reste : on peut vendre un vestiaire au POS sans utiliser les cartes NFC.
- Les avantages bénévoles (onglet Avantages, « Boissons gratuites aujourd'hui ») restent : ils existent sans le POS.
- Les appareils en 3.4.1 ou avant ignorent le réglage et continuent d'afficher les trois espaces.

## À noter pour la mise en production

- Le Vestiaire étant désactivé par défaut, il disparaît de tous les appareils mis à jour jusqu'à ce qu'un admin le réactive dans la page Espaces.

## Laissé au développeur

- Mise en page de l'accueil avec une seule carte ou aucune (l'Admin reste toujours).
- Ordre exact de la page Espaces dans la barre latérale (proposé : juste après Association).
- Textes dans les 7 langues, sans tiret long.
