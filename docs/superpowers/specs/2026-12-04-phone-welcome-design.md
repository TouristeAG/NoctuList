# Accueil téléphone dans le style tablette et desktop

## Pourquoi

L'accueil Android sur téléphone (grand logo dans une carte, boutons pilules empilés) ne ressemble pas à l'accueil tablette et desktop (`WideWelcomeContent`), jugé plus joli par le propriétaire. Le téléphone doit reprendre ce style.

## Décidé avec le propriétaire

- Variante A : nom NoctuList en Nunito, petit trait, phrase d'accroche en haut ; cartes de mode pleine largeur empilées en bas ; Admin en lien discret sous les cartes.
- Le grand logo hibou disparaît sur téléphone, comme sur tablette.
- La carte Vestiaire n'apparaît que si le Vestiaire est activé (même règle que sur tablette, `onCloakroomSelected` nul sinon). Aucune carte n'a de couleur spéciale.
- Libellés : « POS » sans « interne » ; descriptions :
  - Billetterie : « Gestion de la guestlist et avantages bénévoles »
  - POS : « Encaisser les ventes avec crédits internes »
  - Vestiaire : « Gestion des cartes du Vestiaire »
  Ces textes changent partout où ils servent (accueil Billetterie compris), dans les 7 langues.

## Approches envisagées

- A, cartes empilées (choisie) : passe de 2 à 3 cartes sans changer de mise en page, descriptions lisibles sur 360 dp.
- B, grille de deux cartes : la troisième carte se retrouve seule sur une ligne, et les descriptions doivent être raccourcies.

## Mes choix (à vérifier)

- Nouveau composable `CompactWelcomeContent` dans `WideWelcomeContent.kt`, qui réutilise `WideWelcomeBrand` (taille de police en paramètre) et une carte de mode horizontale.
- Utilisé quand `isLargeTablet()` est faux, donc aussi sur les petites tablettes qui avaient déjà l'écran téléphone.
- En paysage, les cartes passent côte à côte et le nom est plus petit.
- Conservés : fond animé, jour de la Pride (fond blanc et animation, comme sur tablette), sélecteur d'organisation en haut à droite, bandeau de synchronisation Admin sous l'accroche, vibration au toucher, retour qui ferme l'app.
- Base : la branche Vestiaire, rebasée sur `main` une fois celle-ci poussée.
