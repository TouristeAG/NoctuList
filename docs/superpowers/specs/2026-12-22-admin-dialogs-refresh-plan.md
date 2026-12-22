# Petites fenêtres admin : plan de construction (2026-12-22)

Statut : plan validé, rien de construit. Maquette approuvée comme base :
https://claude.ai/artifact/5ssACdGZUbzXoVDp2P8uTx

## Point de départ

- Construire sur une nouvelle branche `feature/admin-dialogs` partie de
  `feature/admin-harmonization`, **une fois que la session « Admin pages harmonization » a commité**.
  Le kit `ui/components/admin/` (AdminMotion, AdminSurfaces, AdminControls...) n'existe que là.
- Aujourd'hui, seule `ShiftsAddDialog` est au nouveau style. Toutes les autres fenêtres
  ouvertes depuis les pages refaites sont des `AlertDialog` Material ou d'anciens `Dialog` + `Card`,
  sans animation. Le kit n'a aucune coque de fenêtre commune.

## Décisions du propriétaire

1. La maquette est la base (confirmation, formulaire, choix, QR code, feuille téléphone).
2. Montants rapides gardés : 5 / 10 / 20 / 50 CHF dans « ajuster le compte »,
   0 / 25 / 50 / 75 / 100 % dans « changer le rabais ». On peut toujours taper une autre valeur.
3. Sur téléphone (largeur < 600 dp), **toutes** les petites fenêtres deviennent des feuilles
   qui montent du bas, avec poignée. Tablette et ordinateur : fenêtre centrée.
4. Les menus déroulants des pages admin font partie du chantier.

Règles qui restent : aucune fonction retirée, aucun nouveau texte sauf nécessité,
pas de sous-titre inutile, pas de tiret cadratin, 7 langues si un texte est ajouté.

## 1. La coque commune : `ui/components/admin/AdminDialogs.kt`

| Pièce | Rôle |
|---|---|
| `AdminDialog` | Coque unique : carte `surface`, rayon 24, ombre, titre `titleLarge` gras, bouton fermer rond, contenu, rangée d'actions. Bascule seule en `AdminSheet` sur téléphone. |
| `AdminSheet` | Feuille du bas : rayon 28 en haut, poignée 36 × 4, glisser vers le bas pour fermer, actions en 2 colonnes de 48 dp. |
| `AdminConfirmDialog` | Icône ronde teintée (rouge pour supprimer), titre, liste courte des éléments concernés, Annuler / action. |
| `AdminChoiceTile` | Grande tuile cliquable : icône dans un carré arrondi, titre, description, flèche qui glisse au survol. |
| `AdminDialogField` | Champ pilule/arrondi 16 avec bordure `outlineVariant`, anneau `primary` au focus. Remplace les `OutlinedTextField` des fenêtres. |
| `AdminDialogButton` | Pilule 44 dp : `Primary`, `Secondary` (bordure), `Danger`. Enfoncement à 96 %. État chargement (rond qui tourne) puis réussite (coche, fond vert). |
| `AdminQuickChips` | Rangée de pilules de valeurs rapides. |
| `AdminSuccess` | Coche verte qui apparaît et se dessine, puis fermeture seule après ~1,3 s. |
| `AdminMenu` / `AdminMenuItem` | `DropdownMenu` rayon 14, bordure, ombre douce, ouverture fondu + léger agrandissement, élément danger en rouge. |
| Segmenté | Réutiliser `MainSwitch` du kit (pas de nouveau contrôle). |

### Animations (toutes coupées si « Animations des pages » est éteint)

- Ouverture : voile 0 → 0,32 en 200 ms ; carte 94 % → 100 %, monte de 14 dp, courbe `AdminEasing`.
- Contenu : chaque bloc arrive avec 30 à 40 ms d'écart (réutiliser `adminEntrance`).
- Fermeture : 160 ms, carte à 97 % et fondu. La coque appelle `onDismiss` **après** l'animation
  (état interne `visible`, attente par horloge d'images, jamais `delay()` : bloque les tests de rendu).
- Feuille : monte de 100 % en 360 ms, redescend en 200 ms.
- Valeur refusée : la carte tremble de 6 dp (3 allers-retours, 320 ms).
- Nombres qui changent (nouveau solde, rabais) : `RollingNumber` du kit.

## 2. Fenêtres à refaire, par lot

Les lots touchent des fichiers différents : ils peuvent avancer en parallèle une fois la coque faite.

**Lot A, Shifts** (`screens/shifts/ShiftsComponents.kt`, `ShiftsPhone.kt`, `screens/JobTrackingScreen.kt`, `components/DateTimePicker.kt`)
- Supprimer des shifts, changer le type, déplacer
- Ajouter un type de job (`AddJobDialog`)
- Choix de la date (`EventDatePickerDialog`)
- Feuille d'un shift sur téléphone (`ModalBottomSheet` → `AdminSheet`)
- Menus de la page

**Lot B, Guest-List** (`screens/guestlist/*`, `GuestListScreen.desktop.kt`, `androidMain/.../GuestListScreen.kt`, `components/GuestFormUi.kt`)
- Changer le rabais (+ montants rapides)
- Ajouter / modifier un·e invité·e, ordinateur et Android
- Chronologie des temporaires (ordinateur et Android)
- Créer un formulaire, lien d'inscription invité, revue d'un formulaire reçu
- Confirmations, menus d'ajout et de vue

**Lot C, Bénévoles et profils** (`screens/VolunteerScreen.kt`, `components/profile/*`, `VolunteerPortalUi.kt`, `AccountInfoSection.kt`, `LocalAdminRightsSection.kt`, `GuestListGrantsUi.kt`, `PortalInvitesUi.kt`, `NfcUidComponents.kt`, `BiometricAdminVerificationDialog.kt`, `ProfilePhotoUi.kt`, `MissingUiStubs.kt`, `TemporaryGroupPortalDialog.kt`, `TemporaryGuestSendChoiceDialog.kt`, `desktopMain/.../DesktopDetailPanelHelpers.kt`, panneaux Android)
- Choix d'ajout, ajouter / modifier / supprimer un bénévole
- Lien d'inscription, comptes à valider, résultat de l'accès portail
- Date de naissance, demande de photo
- Ajuster le compte (+ montants rapides, nouveau solde animé, réussite), vérification biométrique
- Droits admin, accès guestlist, invitations portail, badge NFC
- Attestation à valider (`CertificateReviewDialog`)
- QR code (envoi avec chargement puis « Envoyé »), confirmation et saisie d'e-mail
- Espace de groupe temporaire, choix d'envoi
- Confirmations dans les profils, menu « Plus d'actions »

**Lot D, Avantages et Dashboard**
- Aide sur le système d'avantages
- Comptes à valider depuis le Dashboard (même fenêtre que le lot C, à faire une seule fois)

Les grandes fenêtres qui sont de vraies fenêtres système sur ordinateur (`DialogWindow` : comptes à valider,
attestation, revue de formulaire) restent des fenêtres séparées ; seul leur contenu prend le nouveau style.

## 3. Effets de bord à savoir

Certaines fenêtres sont partagées et changeront aussi ailleurs, ce qui est voulu pour la cohérence :
- Choix de la date : aussi dans PhotoBooth et l'attestation (Paramètres).
- Date de naissance, badge NFC : aussi dans la première configuration (AdminSetupScreen).
- Vérification biométrique : aussi dans Paramètres et l'inscription biométrique.
- Résultat portail : aussi dans Intégration.

## 4. Vérifications

- Compilation ordinateur et Android, tests ordinateur.
- Un test de rendu `AdminDialogsRenderTest` : chaque pièce en clair, sombre, ordinateur et téléphone,
  animations coupées et en cours.
- Essai dans l'app ordinateur de quelques fenêtres par lot, puis APK sur le Pixel pour les feuilles.
