# Out of stock: advance, credit and partial cancellation

Status: **built, tested and installed on the phone on 24 Dec 2026 at 17:22; every existing value and media file verified unchanged.** Screens: `docs/mockups/out_of_stock_board.html` (made-up data). What differs from this plan is in "As built" at the end.

## Decided
- Cancellation keeps the money traceable: **customer advance** and **wholesaler credit** are separate, never netted.
- Use advance / Use credit are **off by default**. Money moves only after the person picks the source and amount and confirms.
- Home has a compact **Money to settle** card, hidden when both amounts are zero.
- One unavailable saree (or some units of it) must not cancel the rest of the order.
- Cancellation reason, separate balances, archive and delete safety, and a full history are kept.
- A customer with **any payment history** cannot be deleted, even when everything is settled.
- Home **Received is net of refunds**, with a small note saying how much was refunded.
- A price lowered after payment is not listed in Money to settle; the order gets **Record refund**.
- A partial cancellation can be **undone only while its money is unused**, by adding reverse rows.
- No "mark saree Sold out" suggestion.
- No separate shipping charge is taken from customers or paid to wholesalers, so nothing is allocated for shipping.
- A wholesaler filter shows that wholesaler's balances only, with no all-wholesalers total.
- Returns after shipping are planned separately, later.
- Both sides of the real out-of-stock order agreed to adjust against a later order. It is still open in the app and **stays untouched** until this feature is ready; the replacement is entered only then.
- Existing cancelled orders with payments are **reviewed once** before they count as balances. No assumptions, no automatic refunds.
- Undo is refused once the original order is shipped or cancelled, or once any affected money is used or refunded.
- Write-off is deferred.
- **Paid out is net of wholesaler refunds**, with a small note.
- In the testing phase the migration may be tried on an isolated temporary copy of an existing backup (rules below).

## Model
Balances are not stored. They are added up from payment rows.

| Term | Meaning |
|---|---|
| Customer advance | Sum of money-in rows on a **cancelled** order |
| Wholesaler credit | Sum of money-out rows on a **cancelled** order; held by that order's wholesaler |
| `CASH` row | Money really received or paid (every row today) |
| `TRANSFER` row | A pair: minus on the source order, plus on the target, same amount and time |
| `REFUND` row | Money really returned: negative money-in (to the customer) or negative money-out (from the wholesaler) |

- Order status counts all rows. Cash figures (Received, Paid out, Paid this month) ignore transfers.
- Rows are only added, never edited or deleted.
- An advance is usable only by the same customer, with any wholesaler. A credit is usable only with the same wholesaler, on any customer's order.

## Partial out of stock: split the order
The unavailable units move to a **new cancelled order** linked to the original. The original keeps its number, status, address, dates and parcel links.

Why split and not a "cancelled" flag per line: totals, profit, ledger, Home, shipping and messages already read an order's lines and already skip cancelled orders. A flag would need every one of them changed.

Allowed only before shipping, with no open issue. A shipped saree is a return (not in this plan).

In one database transaction:
1. Check the order has not changed since the sheet was opened (phone and laptop can both act).
2. Create the cancelled order: chosen lines and quantities at their **stored unit prices**, same customer, address copy, `orderedAt` and `sentToWholesalerAt`, reason, time, `splitFromOrderId`.
3. Reduce or remove those lines on the original; recompute both totals; set the original's first-saree and color fields from its first remaining line.
4. Add the transfer pairs for customer money and wholesaler money.
5. All units chosen: no split, it is a normal cancellation.

### How much money moves
Nothing is estimated or pro-rated. `removed` is unit price × units (selling price for the customer side, wholesale price for the wholesaler side).

| Original order | Customer money moved | Wholesaler money moved |
|---|---|---|
| Paid in full | exactly `removed` | exactly `removed` cost |
| Nothing paid | none | none |
| Part paid | **the person types it**; from max(0, paid − overpaid − new total) to min(paid, removed) | same rule with cost figures |

Money already overpaid before the split stays on the original as "Refund due".

Example: order 1 × ₹1,200 (cost ₹1,000) + 3 × ₹900 (cost ₹750) = ₹3,900 (₹3,250), paid both sides. One ₹900 unit unavailable: original ₹3,000 (₹2,500), profit ₹500; cancelled part holds ₹900 advance and ₹750 credit. Cash received and paid are unchanged.

### Related rules
- **Shipping charges:** there are none (decided), so a unit's stored price is the whole amount that moves. The wholesaler form's "Customer pays shipping" label is left as it is and has no effect on money.
- **Different wholesalers:** one order always has one wholesaler (the cart enforces it), so a split creates credit with that wholesaler only. A replacement may be from another wholesaler: the advance moves, the credit stays.
- **Profit:** the original counts its remaining lines, the cancelled part counts nothing, the replacement counts once. Refunds do not change profit.
- **Messages:** after a split, offer an updated order message to the wholesaler and an "out of stock" message to the customer. Never send by itself. Cards already sent still list the old lines.
- **Replacement of the cancelled part** works exactly like a full cancellation.

## Undo a partial cancellation
Offered on the cancelled part only while the original order is **not shipped, delivered or cancelled** and **no affected money has been used or refunded**.

In one transaction: check it is still unused, add reverse transfer rows (the same amounts back to the original), put the units back on the original at the stored unit prices, recompute its totals, and mark the cancelled part **Undone** with the time.

- Nothing is deleted. The cancelled part stays as a record with zero balances, shows "Undone", and counts in no total.
- If the original's unit price was edited since, the returned units come back as their own line.
- Not offered for a whole-order cancellation.

## Record refund on a live order
Today an order whose price was lowered after payment shows "Refund due: ₹X". It gains a **Record refund** button: amount (up to the extra paid, part allowed), method, date, reference. It adds a `REFUND` row and the message goes away when nothing extra is left. It is not listed in Money to settle.

## Home: Received and Paid out
Received = cash received minus money refunded to customers, by each row's date. When there were refunds in the period, a note under the figure says "after ₹X refunded". A period with more refunded than received shows a negative amount.

Paid out = cash paid to wholesalers minus money they actually refunded, with the same note ("after ₹X refunded"). A credit that is merely reused is not a refund and changes neither figure.

## Cancellation reason
Out of stock, Customer cancelled, Other (with a note). Stored with the time on the cancelled order. Older cancelled orders show no reason and no date.

## Using advance or credit
- Shown as "available" with a switch that is **off**.
- Turning it on opens a sheet: the source orders (none ticked), an amount for each ticked source (empty, with a "Use all" button), then "Apply". The screen then shows the applied amount and source, cash still due and what is left over, with Change and Remove.
- Nothing is written until Place order / Save payment, where the balance is checked again inside the transaction. If it changed, refuse and show the new figure.
- Checkout that creates two orders (two addresses): the amount is entered per order; no automatic split.
- Bulk "Pay wholesaler": the amount is entered per selected order.

## Money to settle (Home)
- Two rows, **Customer advances** and **Wholesaler credits**, each with amount and count, each opening a list with its source orders and actions.
- All dates; the This month / Today switch does not apply.
- Wholesaler filter: both rows follow the **source order's** wholesaler, like the rest of Home. A filtered view says so.
- Hidden when both are zero for the current filter. One zero: that row shows ₹0 and does not open.

## One-time review of existing cancelled orders
Every cancelled order that already has payments (archived ones too) starts as **Not reviewed**. Its money is not in Money to settle and cannot be used or refunded from the balance screens. Archive and customer delete stay blocked.

Home shows "Old cancelled orders to review" until none are left. For each order, the customer side and the wholesaler side are answered separately, with nothing preselected:

| Answer | Effect |
|---|---|
| Still held | Becomes an advance or credit |
| Already refunded | You enter amount, date and method; a `REFUND` row is added. A part refund leaves the rest held |
| Review later | Nothing changes; the order stays in the list |

Saving sets `moneyReviewedAt` once both sides have a final answer. Orders cancelled with the new flow are marked reviewed when cancelled.

Money already **adjusted** (not refunded) against something else has no answer yet: choose Review later. How to record it is decided when a real case turns up.

## Deferred: write-off
No way to close a balance that will never be recovered. Such a balance stays listed, and keeps blocking Archive and customer delete.

## Testing on a copy of real data (testing phase only)
- Use the backup of 24 Dec (below), not the 23 Dec folder. Copy it from the phone to a new private temporary folder on this Mac; never change the original or the live database. No new backup is made for testing.
- Use a throwaway emulator made for this test, with its network off (the app already has Android auto backup off).
- Customer data stays local: no uploads, **no screenshots or text of real records in the chat**. Checks report only pass or fail, row counts and totals.
- Afterwards delete only the temporary copy and that throwaway emulator. The original stays on the phone.

## Backup verified, 24 Dec 2026
`/sdcard/Download/saayu-backup-2026-12-24.zip`, 189,665,138 bytes, written 16:31:56 IST, SHA-256 starting `4f62417878aa`. Checked at 16:34 on a temporary copy, which was then deleted.

| Check | Result |
|---|---|
| Copy matches the phone's file | yes |
| Zip CRC, all 490 entries | pass |
| Database version | 14 |
| SQLite integrity check / foreign keys | ok / 0 problems |
| Saree photos, color photos, videos, thumbnails, label photos named by the database | all in the zip |
| Rows | 2 wholesalers, 43 sarees, 457 saree photos, 8 customers, 12 orders, 18 order lines, 23 payments, 6 inbox drafts |
| Orders | 3 confirmed, 4 shipped, 4 delivered, 1 cancelled |

What this means for the feature: the one-time review will have **one** order; **all 8 customers** have payment history, so none can be deleted; no order is paid above its total or cost; no order lacks item lines.

A full restore into an app has **not** been tried. That is part of the rehearsal.

## Before the real install (needs explicit approval)
1. Compare the live database file times with this baseline (read-only): `saayu.db` 24 Dec 16:31:44, `saayu.db-wal` 16:29:59. Both were still older than the backup at 16:34.
2. If they have moved, or anything was entered since, **ask before another backup is taken**.
3. Install only with a verified current backup. No install, live migration or change to the real order before approval.

## Safety rules
- Archive is blocked while the order holds advance or credit.
- A customer with any payment row cannot be deleted, even when settled (today cancelled orders and their payments are erased).
- Wholesaler removal (archive) warns when credit remains.
- A transfer or refund can never exceed the balance.
- A double tap or a stale laptop page cannot apply money twice.

## Database: migration 14 to 15
| Table | Column | Existing rows |
|---|---|---|
| payment | `kind` text | `CASH` |
| payment | `linkedOrderId` integer | 0 |
| orders | `cancelReason` text | empty |
| orders | `cancelledAt` integer, nullable | empty |
| orders | `splitFromOrderId` integer | 0 |
| orders | `undoneAt` integer, nullable | empty |
| orders | `moneyReviewedAt` integer, nullable | empty (so they are reviewed) |

Data safety:
- Columns are only added; no row is rewritten or removed. Bump `BackupManager.DB_VERSION`, export the schema, test the migration on a copy.
- A version 14 app cannot open version 15 data. Rolling back means restoring an older backup and losing everything entered after it. **Whether a fresh backup is taken just before the phone install is still open** (question H).
- Version 14 backups still restore (they are migrated).
- Existing cancelled orders with payments are not treated as balances until reviewed (above). Nothing is cleared or refunded automatically.
- Phone and laptop ship in the same APK, so both must understand transfer rows from the first install.

## Places that assume today's payment rows
Order timeline "Payment received" (must use the last cash row), invoice, order money card (phone and laptop), laptop orders API, both wholesaler ledgers (`LedgerViewModel` and `WholesalerService`), Home figures, customer pages.

## Build order (install only when all are done)
1. Migration (with the review state), balance and split rules in `domain/`, fix the places above, tests.
2. Full and partial cancellation, undo, reason, archive and delete guards.
3. Refunds, including Record refund on a price-reduced order.
4. Use advance / use credit.
5. Home card, review list, other lists and indicators.
6. Laptop screens.

Tests: split with each payment state; cash totals unchanged by any transfer; original + part equals the old totals; first line removed; stale page refused; over-use refused; cancel a replacement; undo a split, and undo refused once money is used; refund on a reduced price; net Received; migration from 14 and from 13; restore a 14 backup; unreviewed money cannot be used; undo refused after ship, cancel, use or refund; net Paid out.

## Not in this plan
Write-off (deferred), returns after shipping (planned separately later), shipping charges, suggesting Sold out, an all-wholesalers total on a filtered Home, undo of a whole-order cancellation, automatic WhatsApp sending.

## Remaining risks
| Risk | How it is handled |
|---|---|
| The real order is still open: it could be marked shipped or cancelled by habit before the feature is ready | Leave it alone. If it is cancelled in today's app, it goes to the review list and the payments are kept. Do not delete the customer or archive it |
| The replacement entered early would count the customer's money twice | Agreed to wait |
| An old order's money was already reused in an order entered in the app, so cash may be counted twice | Not known until review; stays "Review later" |
| A balance that is never recovered cannot be closed | Accepted while write-off is deferred |
| Data entered after 16:31 on 24 Dec is not in the backup | Checked before install; ask before a new backup |
| The backup is only on the phone | A lost or damaged phone loses both; the owner may copy it elsewhere |

## Separate item: Add to Catalogue on the phone (Saree Inbox)
Not part of the money feature. Status: built first, as its own stage (J and K approved on 24 Dec); typed changes are saved, and a failed check keeps the draft Ready.

### Today (read from the code, not run)
- The phone draft screen has **Save** and **Mark Ready** only; a Ready draft shows "Ready ✓" and nothing more.
- The laptop draft page has **Add to catalogue**, enabled for Ready drafts (`assets/web/inbox.js`, `web/InboxApi.kt`).
- Both can use one rule: `InboxService.convert`. Only the laptop calls it. This was the original design ("only the laptop adds"), which this item changes.

### Change
On a Ready draft, the phone's bottom bar becomes **Save** and **Add to Catalogue**. It calls the same `convert`, so there is no second copy of the rules.

| Need | How |
|---|---|
| Same validation | Active wholesaler, name, wholesale price above 0, margin, at least one photo, still Ready, same revision |
| Unique name and code | Name unique in the catalogue; code unique for that wholesaler. The message is shown on the draft |
| Photos and colors | The same files move to the saree in the same order; typed labels become colors, empty ones are read from the photo |
| No double insert | An already added draft returns the same saree. The laptop adding it first turns the phone screen to Added |
| All or nothing | One transaction, as now |

Phone-only details to handle:
- **Default margin:** it is shown but not stored until saved. Add must store it first, keeping the draft Ready (the laptop does this). A margin cleared on purpose is still asked for.
- **Unsaved typing:** see question J. Adding or removing photos still sends the draft back to Collecting.
- **Stale screen:** if the draft changed elsewhere, show the newer version and ask to press again.
- **While adding:** button disabled with "Adding…" (color reading takes a moment). Then "Added to the catalogue" and **Open the saree**.
- The collecting-draft banner on the laptop and `docs/SAREE_INBOX_PLAN.md` ("Only the laptop adds") are updated with it.

### Tests
Each validation message; duplicate name and code; default, typed and cleared margin; photo order and colors; add twice; add on phone after laptop and the reverse; change between opening and adding.

No schema change and no migration. It does not wait for the money feature. In the 24 Dec backup all 6 drafts are already Added, so none is waiting.

## As built (24 Dec 2026)

- Database 15 (migration 14 to 15 only adds columns). Rules in `domain/Money.kt`, writes in `data/MoneyService.kt`, shared by phone and laptop.
- No "Use in new order" button: an advance is offered at checkout and on Record payment for the same customer.
- Item out of stock is offered until the order is shipped.
- Rehearsal on a temporary copy of the 24 Dec backup, on an emulator with its network off (Android API 37; the phone is Android 14): all 20 tables identical in every old column, integrity ok, no foreign key problems, all 489 media files identical. One old cancelled order with payments waits for review. The copy and the emulator were deleted; the backup on the phone and the live database were unchanged.
- Laptop pages were checked against a temporary local server with made-up data, not over the phone's HTTPS server or in Safari.

## Before installing

A verified current backup is needed. A build from before this change (database 14) cannot open the data afterwards.

## Layout audit (2026-12-24)
Reason choices are stacked rows; every place that stands for an order shows its saree thumbnail; buttons grow with large text; the keyboard no longer hides "What happened". No money or status rule changed. Checked at 320, 360 and 412 dp with large text and on a local laptop page; on the phone since 2026-12-24 20:07.

## Wholesaler account (2026-12-24, on the phone since 2026-12-24 20:07)
Approved from `docs/mockups/wholesaler_account_board.html`: tap a wholesaler to open it, keep removed ones while they hold money, view only, separate Settled tab. Code: `domain/CreditAccount.kt`, `WholesalerService.account` and `manageList`, `ui/wholesalers/AccountScreen.kt`, `GET /api/wholesalers/{id}/account`, `assets/web/wholesalers.js`. Tests: `WholesalerAccountTest`, `WholesalersApiTest`. Checked with made-up data on an emulator (normal; narrow with large text and dark) and on a temporary local laptop page. Not tried on real data or over the HTTPS laptop view. A removed wholesaler's account has no Pay or Edit button; anything still owed to it is paid from the order page.

## Board audit (2026-12-24, on the phone since 2026-12-24 21:51)
Every Proposed screen of the board was compared with the app. Added, phone and laptop: "Replacement for order #N" / "Replaced by order #N" cards; "Advance / Credit pending" on cancelled rows in Orders; advance on the customer list and order history; credit used on the wholesaler-paid line; the board's wording for blocked Archive ("Settle ... first") and for deleting a customer who holds an advance; the main-photo label on laptop money lists. Laptop order rows and item lines no longer squeeze the name in a narrow window. Money list cards are compact horizontal rows (approved from `docs/mockups/money_cards_copy_message_board.html`), and every order-page message opens an editable preview with Copy message and Open WhatsApp.

The last three board items were approved (Option A) and built the same day, phone and laptop, with no schema change:
- Orders "Money pending" tab: every order still holding advance or credit, the same orders as Home's Money to settle. An archived one is listed too, marked Archived (archiving never hides unsettled money); it leaves only when both balances are zero. Unreviewed amounts are not counted. The tab shows only when there are any.
- "Place this order?" before placing with a customer advance: sarees, amount from each source order, cash now, advance left. Without an advance the order is placed as before.
- Customer page: one card per source order with "Use in new order" (advance stays off until chosen at checkout) and "Refund customer" (that order only; records money already sent).

"Record payment" using an advance shows the same kind of confirmation ("Save this payment?": due, amount from each source order, cash now, total applied, still to receive, advance left); Back changes nothing, and a payment without advance saves as before. Order list rows and the customer's order history show the first line in its ordered color (`ItemPic.forOrder`, shared), saying so when only the main photo exists.

## Customer advance card (2026-12-24, on the phone since 2026-12-24 22:02)
Each source order's card shows every saree of that order with its ordered colour (main photo labelled when that colour has none) and the order number, linking to the order. Use in new order and Refund customer sit side by side in equal halves; they stack only when a half is too narrow for the words. Amounts, actions and rules are unchanged. Phone and laptop.
