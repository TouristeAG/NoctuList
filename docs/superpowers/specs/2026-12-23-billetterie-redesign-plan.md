# Billetterie redesign: build plan

Approved mockup: https://claude.ai/artifact/3jHn8j2envNHFPmq2Pdsv9 (owner said "passe à
l'implémentation" on 2026-12-23). POS stays untouched.

## Rules from the reviews
- Every verdict that lets someone in is green with a check. Amber = already used, red = refused,
  dark neutral = an action is still needed (swipe).
- No entry log, no entry time for volunteers or permanent guests.
- Swipe to validate on touch, a button on desktop.
- Lieu and accès spéciaux (VenueAccess) are always two separate things.
- Name search lists names only; choosing a name opens the verdict as if scanned.
- Guest List keeps a venue selector; rows carry no status, the fiche says what to do. A temporary
  guest who has not entered yet shows a neutral banner, never a green check.
- Settings keep the animated background previews.
- Same kit and motion as the admin pages (`ui/components/admin`), all motion follows the page
  animations setting.

## Steps
1. Kit `ui/screens/billetterie/`: verdict palette, animated verdict hero (colour flood, drawn check,
   rings, confetti, shake for refusals), swipe-to-validate, auto return countdown, shared scan
   resolution (`resolveBilleterieMatch`) and name search.
2. Verdicts: phone/tablet overlay and desktop result screen on the kit.
3. Scanner screens (Android, desktop) with the name search.
4. Homes: wide (desktop and tablet) and phone.
5. Door Guest List (common): venue pills, filters, rows, fiche (aside or sheet).
6. Settings: "Retour automatique au scanner".
7. Strings in all 7 locales, render test, compile Android + desktop, tests.
