# Settings and catalogues redesign: plan

Mockup approved 2026-12-23: https://claude.ai/artifact/13WECgearNqK6miV7UqR1n (pages Général and Catalogues).
Owner comments kept: neutral wording "Demander si la personne peut profiter de la soirée"; sales items filter and sort by venue.

The settings grouping (Association / Données / Appareil, nav model) does not change. Only the look and the catalogue screens change.

## Shared rules
- Admin kit only (`ui/components/admin`): adminCardColor, adminFieldColor, adminBorderColor, AdminShapes, PillSearchField, AdminFilterPill, AdminAddButton, adminPress, adminEntrance, panelEnter, AdminDialog (bottom sheet under 600 dp).
- Pages are transparent so the admin animated background shows; content sits on opaque cards (ui opacity setting applies).
- Motion follows the Animations setting (adminMotionOn / LocalSettingsNavAnimated).
- No new explanatory copy unless it carries information. No em dashes. 7 locales for every new string.

## 1. Catalogue kit (new `ui/screens/catalog/CatalogKit.kt`, common)
- `CatalogScaffold`: header (back, "Catalogue" over the title, count pill, add button), toolbar slot, list slot, panel slot.
  Wide (>= 900 dp): list left, panel right (440-500 dp card). Phone: list only, panel shown in AdminDialog (bottom sheet).
- `CatalogTag`, `CatalogListCard` (rows in one card, selected row highlighted with a primary bar), `CatalogPanel` (title row, scroll body, footer Supprimer / Annuler / Enregistrer).

## 2. Catalogue screens (signatures unchanged)
- Types de shifts: rows with tags (Nova / Galaxie, Orion, Récompenses manuelles, Guestlist ...), filters Tous / Nova-Galaxie / Orion / Désactivés. Panel reuses the current form fields. Label renamed (neutral).
- Lieux: venue cards, panel with name, description, active, special accesses (existing VenueAccessEditor).
- Articles de vente: category pills, venue pills row (new), sort menu gains "Par lieu", sub-category row, rows with emoji, sub line, tags, price. Panel starts with the POS tile preview.
- Vestiaire: venue tabs, state filters with counts, legend, number tiles coloured by state; wide shows details panel (CloakroomNumberDetails), phone keeps the sheet.
- Formulaires guestlist: status tabs with counts, search, row cards with date block, status pill and copy link; wide shows a details panel.

## 3. Settings shell
- Desktop: transparent background, top bar (back to admin is not part of settings, so: title "Paramètres", search field, nothing else), sidebar as a card with group labels, icon tiles, chevrons, child rail. Detail: page title with icon tile and anchor pills; blocks in cards; toggle rows restyled.
- Android phone: SettingsHome rows in cards with icon tiles and current value on the right; page bar with anchor pills.
- Android tablet (>= 840 dp wide): two panes, home list on the left as sidebar, page on the right.
- Search also matches settings inside pages (keyword index in the nav labels), result shows the path.
- Catalogue page: one card per catalogue with its count, opening the management screen.

## Checks
- Desktop compile + render tests of the new screens (desktopTest, renders to a dir), Android compile.
- Not possible here: real phone, real tablet.
