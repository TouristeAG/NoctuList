# Announcements redesign (Annonces)

Date: 2026-12-25. Mockup approved by the owner: https://claude.ai/artifact/FT1HL12cMVh272cDxZLwUo
("Tu peux passer à l'intégration").

## Why

Announcements are how the door, the bar, the cloakroom and the admin warn each other during a
night. Today they are easy to miss and sometimes wrong:

- the received popup says "De : <venue>" with the *target* venue, so nobody knows who sent it;
- it closes by itself after 5 minutes and that counts as read;
- each venue holds one announcement: a second send overwrites the first one before some devices
  saw it, and there is no list of what was said tonight;
- a failed send only goes to the log;
- the windows still use the old Material look, not the redesigned admin kit.

## What the owner decided

- The bell ("la sonnerie") replaces every "Faire une annonce" button: admin dashboard,
  billetterie (homes and scanner), bar (POS) and vestiaire. Sending goes bell > "Annonces"
  panel or page > "Faire une annonce". No doubled buttons.
- Quick messages: Besoin de renfort, Salle pleine, On rouvre, On ferme, Dernière commande,
  Besoin de monnaie, Merci. ("Besoin de la sécurité" removed, "Renfort à l'entrée" renamed.)
- Everything else as in the mockup boards (Main, PhoneSend, TabletReceive, PhoneReceive,
  ListDesktop, PhoneList, Settings).

## Goals

1. Received card at the top of the screen, stays until "Compris"; several unread ones stack with
   a peek and "1 sur 2"; "Compris, suivante" on the phone when more wait. Shows the sender space
   (Admin, Billetterie, Bar, Vestiaire), "Pour <venues>", the time, the title (big), the message.
2. Bell with an unread badge in every space header. It opens "Annonces": a right panel (480 dp)
   on computers and tablets, a full page on phones. The panel lists tonight's announcements
   (newest first) with sender, target, time, unread dot and the "Envoyée d'ici" chip; tapping a
   row marks it read. "Faire une annonce" sits at the top when this device may send.
3. Send window on the admin dialog kit: "Pour" pills (Tous les lieux exclusive, multi-select),
   quick message chips (fill the title), Titre (required), Message (optional), Annuler / Envoyer
   with a spinner, then a green check "Annonce envoyée" with the destinations, then a toast
   "Annonce envoyée à ...". A failure shows an inline error and keeps the text.
4. Settings > Annonces in the settings kit: "Réception" (Recevoir les annonces, Son et vibration,
   Lieux suivis, Garder les annonces 15 min / 30 min / 1 h / 2 h / 4 h) and "Envoi" with an
   "Admin" chip ("Billetterie, bar et vestiaire peuvent envoyer", quick messages as removable
   chips with an add field). Envoi is shown to admins only, as today.

## Non-goals

- No push notifications when the app is closed.
- No replies, no read receipts across devices, no editing or deleting a sent announcement.
- Google Sheets installs keep one announcement per venue (no sender, no history beyond what the
  device saw); they get the new look and the bell.

## Anti-goals

- Older app versions must keep receiving announcements sent by the new version, and the new
  version must keep receiving theirs: no mandatory update for this.
- No Firestore rules deploy needed.
- Nothing announced is lost because two people sent at the same time.

## Approaches considered

1. **Keep the venue slot, fix the text only.** Cheap, but keeps the overwrite and gives no list
   and no sender. Rejected: the list and the sender are the point of the mockup.
2. **New Firestore collection `orgs/{org}/announcements`, one document per announcement, plus the
   old venue fields written as before (chosen).** The general member rule of the current rules
   (v28) already allows members to read and write a collection with a new name, so no rules
   change. Old versions read the venue fields and keep working. New versions merge both sources.
3. **New Room table synced like the other entities.** Needs a database migration, a new remote
   entity on both backends and the Sheets layout. Too heavy for a few messages a night.

## Design

### Data

`Announcement(id, orgId, title, message, sentAt, senderDeviceId, senderSpace?, venueNames,
allVenues)`. `id = "<senderDeviceId>-<sentAt>"`. `senderSpace` is one of ADMIN, TICKETING, POS,
CLOAKROOM, or null when it came from an old version or from Sheets.

Firestore document `orgs/{org}/announcements/{id}`, plain fields: `title`, `message`, `sentAt`
(number), `senderDeviceId`, `senderSpace`, `venueNames` (venue names joined by a line break, so
the GitLive desktop encoding cannot trip on a list), `allVenues`, `lastModified`. The sender
writes one document per organisation of the targeted venues, then writes the venue fields exactly
as today with the same `sentAt`. After a send it deletes documents older than 24 h it saw in the
last snapshot, so the collection stays small.

Each device listens to the collection of every organisation it syncs (same list as the sync
listeners: all configured orgs in "all" view mode, the active one otherwise). The venue fields
are read as today, on both backends.

Merge: the venue-field copy of a new-version send has the same id, so it folds into the document.
Venue-field announcements of an old version with the same device and time fold together and
their venue names add up.

### What shows where

- Tonight's list: announcements sent since the start of the current service day (the date-change
  offset the dashboard uses), newest first. Sent from here ones show "Envoyée d'ici".
- Unread: not sent from here, reception on, sent to a followed venue (or all venues), not read.
  The bell badge counts them.
- The received card shows unread ones younger than "Garder les annonces", oldest first. Older
  unread ones stay in the list with their dot, they just do not pop up.
- Read state is local: ids with their time, pruned after 48 h. Announcements from venue fields
  older than the per-venue "last seen" time of the old version count as read, so nothing old pops
  up again after the update.
- "Son et vibration" (local, on by default) plays the existing feedback when a new card appears:
  vibration and notification sound on Android, the system beep on computers.

### Sending rights

As today: the admin area always may send; billetterie, bar and vestiaire may send when the
synced "Billetterie, bar et vestiaire peuvent envoyer" switch is on. Without the right, the bell
still opens the list, without "Faire une annonce".

### Quick messages

New synced institution setting `announcement_quick_messages`: line-separated list, empty means
the default list in the device language. Edited by admins in Settings > Annonces > Envoi
(remove chip, add field, at most 12, 40 characters each). Synced on both backends like the other
institution settings.

### Texts

New strings in the 7 locales. French wording from the mockup. No em dashes.

## Left to the builder

Exact component split, the toast host, the render tests, and the per-platform placement of the
bell in headers that differ between phone, tablet and computer, following the mockup.
