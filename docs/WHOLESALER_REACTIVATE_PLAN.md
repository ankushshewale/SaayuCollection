Status: approved (both parts) and built 2026-12-25; checked with tests, the demo app on an emulator and the laptop pages on a temporary local server. Not on Saayu's phone, not committed. Built differently or in addition: the welcome screen shows only when no wholesaler exists at all (so orders stay reachable with every supplier archived); archiving from the laptop also clears the phone's chosen wholesaler; an archived saree cannot be marked as posted; a saree already theirs can still be edited.

Preview: `docs/mockups/wholesaler_reactivate_board.html`.

## Today
- Archive (phone) / Remove (laptop) only sets `wholesaler.isArchived`. Nothing is deleted or rewritten.
- Its sarees are **still listed** in the Catalogue ("All wholesalers") and can still be shared and ordered.
- An archived wholesaler is listed only while it holds, or may hold, your money. One you only owe is not listed.
- Money lists show a blank wholesaler name for its orders.
- Its bulk Pay page is closed; each order's own page still works (to be confirmed by a test).

## Database
`isArchived` is enough for both parts. **No migration**: database 15 and backup version unchanged. There is no
"archived on" date, so none is shown.

## Part A: reactivate
- Wholesalers list, phone and laptop: two sections, **Active** and **Archived (n)**. Every archived one is listed,
  also with zero balance. Credit, To pay and To review stay on the card.
- **Reactivate** on the archived card and on its account page. Confirm, then only `isArchived = false` is written:
  same id, sarees, orders, payments, credit and settings. Sold-out sarees and archived orders stay as they are.
  The wholesaler chosen on Home does not change.
- Laptop wording changes from Remove/Removed to Archive/Archived.
- Money lists name archived wholesalers.
- Laptop: `POST /api/wholesalers/{id}/reactivate`, behind the sign-in.

Navigation
- Phone: Home > Settings > Wholesalers & storage > Manage all > Archived > Reactivate.
- Laptop: Wholesalers > Archived > Reactivate.

## Duplicate names
Names are not checked today. Compare ignoring case and extra spaces; nothing is ever merged.
- Adding or renaming to an **active** name: refused.
- Adding a name that is **archived**: offer "Reactivate it" or "Use another name".
- Reactivating when an active wholesaler has that name (the add-again workaround): ask for a different name for the
  one coming back, then reactivate. Both keep their own sarees and history.
- Duplicates that already exist are left alone.

## Part B (your choice): hide an archived wholesaler's sarees
- Hidden from Catalogue, search, filters, counts, new order, add to cart, sharing, Copy targets and inbox choices,
  and refused again on save, on phone and laptop. One shared "listed sarees" query.
- Cart lines stay, marked, and block checkout.
- Existing orders, money, Home figures, tracking and backups are unchanged; sending an unsent order warns first.
- A saree opened from an order can be viewed, not shared or added to the cart.
- Reactivating shows them again. Note: sarees of wholesalers **already** archived disappear after the update.

## Tests
Part A
1. Archive then reactivate: the wholesaler row, sarees, orders, order items and payments are equal to before.
2. Sold-out saree and archived order keep their state.
3. Zero-balance archived wholesaler is listed; owed, credit and to-review amounts match before and after.
4. Money lists name it while archived.
5. Paying it from an order page works while archived.
6. Duplicate name: add, rename, add an archived name, reactivate with a clash; case and spaces ignored.
7. Last wholesaler archived: adding its name again offers Reactivate (the app shows Welcome then).
8. Inbox draft of an archived wholesaler can be added again after reactivating.
9. Laptop: reactivate needs sign-in; unknown or active id is refused.
10. Screens: 320 dp with large text, keyboard open on the rename field; phone and laptop.

Part B adds: every listed surface hides and refuses; orders and money totals identical before and after; reactivation
brings back exactly the same sarees.

Demo data only. No install, commit or push without your approval.
