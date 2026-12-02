# Add several shifts at once (manual add dialog)

Approved by the owner on 2026-12-02.

## Intent

When adding shifts by hand, the owner wants to add several volunteers in one go instead of reopening
the dialog for each one, with the same look as the Google Drive import review.

## Design

- The manual "Add shift" dialog keeps the Drive import entry at the top. Below it, a shared settings
  block (venue, date/time applied to all with a switch) taken from the Drive import review.
- Each volunteer is a card: volunteer, shift type, shift time (profité / pas profité when the type needs
  it), date/time when not shared, Orion mandate toggle when it applies, notes, delete.
- An "Add a volunteer" button under the cards adds an empty card that copies the previous card's shift type.
- The delete button is hidden while only one card remains.
- The confirm button reads "Add N shifts" and is enabled when every card has a volunteer and a shift type.
  Duplicate volunteers get the same warning as in the import (not blocking).
- One card saves through the existing single `onConfirm(job)` path; several cards go through the existing
  batch `importJobs`.
- New strings in all 7 locales.

## Approaches

1. Reuse the Drive import card (chosen): extract the card into a shared composable, hide the
   "Google mention -> profile" part for manual rows. One look, one place to maintain.
2. Copy the card into the add dialog: faster, but two copies drift apart.
3. Separate "multi" mode behind a toggle: extra step the owner did not ask for.

## Left to the builder

Exact layout of the shared settings block in the manual dialog and the card wording for manual rows.
