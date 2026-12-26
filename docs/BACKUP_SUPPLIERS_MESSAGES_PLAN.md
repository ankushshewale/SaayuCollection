# Backup & restore, Suppliers & storage, message templates, Trash footer, old-order photos

Plan agreed on 2026-12-26. **Built the same day; on the phone since 21:49; not committed** (see the
last section of `CORRECTIONS_PROGRESS.md`). Boards (local):
`docs/mockups/backup_restore_board.html`, `suppliers_storage_board.html`, `message_templates_board.html`.

## Decisions
- Backup & restore: layout **A** (actions side by side under visible settings, stacked on small screens or large text, no pinned bar).
- Suppliers & storage: **screen 2** (full supplier cards, then grouped rows).
- One optional backup folder. Reminder choice is a bottom sheet with Save and Cancel.
- Every new backup is read back. Safety copies do not count as the last backup.
- Files outside the folder can only be removed from the list.
- Videos whose only backup is being deleted, still on the phone: warning and tick. Media that exists nowhere else: blocked.
- Older shipped or delivered supplier debts stay payable even if the customer still owes.
- No message placeholder is compulsory.
- One entry, **Message Templates**, replaces Terms & Conditions, Customer message and Order messages.
- Shipping while the customer still owes (supplier already paid): **warn with the exact amount and confirm**, no block.
- `{terms}` typed into the Customer price message shows the saved terms once. Never added by itself.
- The label is **Payable now** everywhere.

## Build order
| Phase | What | Why this order |
|---|---|---|
| 1 | Message templates | Small, no data change, blocks Saayu today |
| 1b | Old-order photos (part 6); needs a small migration and approval | A wrong color's photo can reach the supplier |
| 2 | One supplier payment rule | Money can be recorded too early today |
| 3 | Suppliers & storage screen 2 | Shows the result of phase 2 |
| 4 | Backup folder, verification, layout A, delete | Largest; needs the most device testing |

The Unused photos footer fix (part 5) is a few lines and goes with phase 1. The shipping warning goes with phase 2.

No new permission. The only database change is part 6 (two added columns, version 17 to 18).

---

## 1. Message templates

### Audit
14 editable order messages, the customer price message, and Terms.

| Message | Compulsory today |
|---|---|
| Order details | `{sarees}` |
| Payment reminder | `{balance}` |
| Payment receipt | `{amount}` |
| Shipment and tracking | `{tracking}` |
| Refund confirmation | `{amount}` |
| Advance held | `{advance}`; also refuses the word "refund" |
| Cancellation (customer) | `{items}` |
| New order (supplier) | `{items_with_cost}`, `{delivery_details}` |
| Reminder to ship | `{items_with_cost}`, `{delivery_details}` |
| Problem or claim | `{issue}` |
| Cancellation or credit (supplier) | `{items}` |
| Order cards note, Delivered thank-you, Invoice caption | none |
| Customer price message, Terms | none |

### Root cause
`MessageKind` carries a `required` list (`domain/share/MessageTemplates.kt`). `Templates.problem` refuses a text
missing any of them. The phone editor turns that into a disabled Save and an error
(`ui/settings/OrderMessagesScreens.kt`); the laptop gets it from `/api/messages/preview` and the save call
(`web/SettingsApi.kt` to `SettingsService.saveMessage`). Rendering does not add missing fields to custom words.

### Changes
1. Remove `required` and its check. Remove the "refund" block for Advance held; show it as a non-blocking note.
2. Keep refusing: empty text, unknown placeholder, a placeholder with one bracket.
3. Optional suggestion only, never blocking and never inserted: for example "This message has no saree list."
4. Composer (phone and laptop): a tick whose detail is not in the saved words is disabled, "Not in your words".
5. Saved words and defaults are not rewritten. One legacy case: `CustomerMessage.normalize` swaps a saved text equal to the old default
   for the new default. Settle it once at upgrade (keeping what is shown today), then never substitute again.
6. `{terms}` in the price message is accepted today but renders empty. It now shows the saved terms at its first
   occurrence (later ones show nothing). Empty terms: the line is left out, like any missing detail. Other
   placeholders left out stay left out. In the composer, "with terms" is then ticked and disabled, "Already in your
   words", and terms are not appended again. The old default text (item 5) is settled first, so nobody gets terms
   they did not type.
7. Remove the unused fixed-wording fields in the laptop order and shipping responses
   (`customerMessage`, `wholesalerMessage`, `claimLink`, shipment `message`) after confirming nothing reads them,
   so no path can bypass saved words.

Unchanged: the line rule ("a line is left out when its detail is missing", including your other words on that line),
the empty-message guard when sharing, and the privacy check that blocks supplier or cost information.

Consequence accepted by the decision: a supplier order can be saved with no saree list and no delivery address.

### Acceptance tests
- The screenshot words save, preview and share exactly, with no `{items_with_cost}` anywhere:
  `New order |` / `Saayu's mobile:` / blank / `{delivery_details}` / blank / `*Saayu's Collection*` / `*Mobile:* {my_mobile}`.
- For all 14 messages and the price message: plain text with zero placeholders saves, reloads, previews and shares unchanged.
- For each message: every single placeholder alone, and a sample subset, saves.
- Omitted fields do not appear in preview, composer, copy or WhatsApp text, whatever is ticked.
- Empty or blank text is refused; `{nmae}` and `{name` are refused, on phone and laptop, editor and save call.
- Saved custom words and defaults are identical before and after upgrade, and after backup and restore.
- Sharing an empty message without pictures is still refused; privacy blocks still apply.
- `{terms}`: once in preview, composer, copy and WhatsApp text on phone and laptop; twice typed shows once; empty terms
  drops the line; a template without it never gains terms unless "with terms" is chosen; chosen with it, no duplicate.
- Default/Edited shows for all 16 entries, including price message and terms (terms: Default = nothing saved).
- Editor with a long message, keyboard open, 320 dp large text: caret, formatting toolbar and Save are reachable;
  preview scrolls; errors are next to Save; leaving with unsaved words asks "Keep editing / Discard", and on the
  laptop also when switching message or tab.

---

### Fields in every editor (audit, 26 Dec 2026)
Checked against `MessageTemplates.kt`, `ComposeText.values`, `CustomerMessage` and both pickers. **Valid fields are
missing today.** The app can fill them but no picker offers them: `{customer}` and `{greeting}` in customer messages
(Save refuses them as unknown), `{order_no}` in Invoice caption, and `{terms}` in the price message (accepted, not
offered, renders empty). "Added" below closes all of these.

| Template | Offered today | Added |
|---|---|---|
| Customer: Customer price message | `{name}` `{code}` `{price}` `{colors}` `{details}` | `{terms}` |
| Customer: Terms and conditions | - | - |
| Customer: Order details | `{sarees}` `{deliver_to}` `{price_summary}` `{terms}` `{first_name}` `{customer}` `{order_no}` `{total}` `{discount}` | `{greeting}` |
| Customer: Order cards note | `{first_name}` `{customer}` `{order_no}` `{items}` `{total}` `{balance}` | `{greeting}` |
| Customer: Payment reminder | `{first_name}` `{items}` `{balance}` `{total}` `{received}` `{discount}` `{next_step}` `{order_no}` | `{customer}` `{greeting}` |
| Customer: Payment receipt | `{first_name}` `{amount}` `{method}` `{date}` `{order_no}` `{total}` `{after_discount}` `{discount}` `{received}` `{balance}` | `{customer}` `{greeting}` |
| Customer: Shipment and tracking | `{greeting}` `{first_name}` `{shipped_sentence}` `{items}` `{courier}` `{tracking}` `{expected}` `{tracking_link}` `{balance}` `{order_no}` | `{customer}` |
| Customer: Delivered thank-you | `{first_name}` `{items}` `{order_no}` | `{customer}` `{greeting}` |
| Customer: Refund confirmation | `{first_name}` `{amount}` `{method}` `{date}` `{order_no}` | `{customer}` `{greeting}` |
| Customer: Advance held | `{first_name}` `{advance}` `{order_no}` | `{customer}` `{greeting}` |
| Customer: Cancellation | `{greeting}` `{first_name}` `{items}` `{what_happened}` `{held_sentence}` `{order_no}` | `{customer}` |
| Customer: Invoice caption | `{invoice_no}` `{shop}` `{amounts}` `{total}` `{paid_line}` `{first_name}` | `{customer}` `{greeting}` `{order_no}` |
| Supplier: New order | `{items_with_cost}` `{delivery_details}` `{my_mobile}` `{order_no}` | - |
| Supplier: Reminder to ship | `{items_with_cost}` `{delivery_details}` `{my_mobile}` `{sent_line}` `{sent_date}` `{order_no}` | - |
| Supplier: Problem or claim | `{order_no}` `{items}` `{customer}` `{issue}` `{video_line}` | - |
| Supplier: Cancellation or credit | `{order_no}` `{what_happened}` `{items}` `{credit_sentence}` | - |

| Token | Name in the picker | Example | Shown only when |
|---|---|---|---|
| `{first_name}` | Customer first name | Asha | - |
| `{customer}` | Customer full name | Asha Demo | - |
| `{greeting}` | Greeting with name | Hi Asha! | - |
| `{order_no}` | Order number | 52 | - |
| `{sarees}` | Saree descriptions | price message filled for each saree | Colour and quantity: tick at sending |
| `{deliver_to}` | Delivery address block | Deliver to, Asha Demo, 12 Demo Lane, 400000 | Follows delivery ticks |
| `{price_summary}` | Price summary with discount | Total ₹3,900 / Discount ₹150 / To pay ₹3,750 | Only with a discount |
| `{terms}` | Terms and conditions | your saved terms | Nothing if no terms saved |
| `{total}` | Order total | ₹3,750 | - |
| `{discount}` | Discount | ₹150 | Only with a discount |
| `{items}` | Sarees ordered | Demo Paithani x2, Demo Cotton Jari | - |
| `{balance}` | Balance due | ₹2,100 | - |
| `{received}` | Amount received so far | ₹1,650 | - |
| `{next_step}` | What happens next | I will place your order as soon as the payment is received. | - |
| `{amount}` | This payment or refund | ₹1,650 | - |
| `{method}` | Payment method | UPI | - |
| `{date}` | Payment or refund date | 26 Dec 2026 | - |
| `{after_discount}` | Discount note | (after ₹150 off) | Only with a discount |
| `{shipped_sentence}` | Shipped sentence | Your 3 sarees (Demo Paithani ×2, Demo Cotton Jari) have been shipped by India Post. | - |
| `{courier}` | Courier | India Post | - |
| `{tracking}` | Tracking number | XX000000000IN | Tracking tick |
| `{expected}` | Expected delivery | 3 Jan 2027 | Expected date tick |
| `{tracking_link}` | Tracking link block | Track here + link | Link tick; courier must have a page |
| `{advance}` | Money held for customer | ₹900 | - |
| `{what_happened}` | What happened | is out of stock and has been cancelled | - |
| `{held_sentence}` | Held money sentence | We are holding ₹900 for you, to use on another saree. | Only if money is held; tick |
| `{invoice_no}` | Invoice number | SC-0052 | - |
| `{shop}` | Shop name | Saayu’s Collection | - |
| `{amounts}` | Total and payment line | Total ₹3,900, balance due ₹2,250. | Follows invoice ticks |
| `{paid_line}` | Balance or paid line | Balance due ₹2,250 | Paid line tick |
| `{items_with_cost}` | Sarees with supplier cost | Demo Paithani, Color: Wine, Qty: 2 x ₹1,200 | Code and cost ticks |
| `{delivery_details}` | Delivery address block | Deliver to, Asha Demo, 12 Demo Lane, 400000 | Delivery ticks |
| `{my_mobile}` | Saayu’s mobile | 90000 00000 | Mobile saved and ticked |
| `{sent_line}` | Sent-on sentence | Sent to you on 26 Dec 2026. | - |
| `{sent_date}` | Date sent to supplier | 26 Dec 2026 | - |
| `{issue}` | Problem reported | A stain on one saree | - |
| `{video_line}` | Unboxing video line | I will share the unboxing video. | Video tick |
| `{credit_sentence}` | Credit sentence | Please adjust ₹750 against our next order. | Only with credit; tick |
| `{name}` | Saree name | Soft Georgette saree | - |
| `{code}` | Saree code | AB1234 | - |
| `{price}` | Selling price | ₹950 | - |
| `{colors}` | Colours | Navy Blue | - |
| `{details}` | Saree details, price lines removed | Pure georgette / With blouse piece | - |

**Conditions are per message, not per token.** Off by default at sending, so the line is left out unless ticked:
Payment reminder `{total}` and `{received}` ("Total and received"); Order cards note `{items}`, `{total}`,
`{balance}`; colour and quantity inside Order details `{sarees}`. The picker shows this on those entries. This
behaviour is unchanged.

**Left out on purpose.** Customer messages never get supplier cost, margin, supplier name or `{items_with_cost}`.
Supplier messages never get a selling price, payments or balance; New order, Reminder and Cancellation do not offer
the customer's name or greeting (the delivery block carries what the supplier needs). Claim keeps `{customer}`.

**Picker.** One list in shared code, sent to the laptop (which today hard-codes the price message's list). Each entry
shows name, token, example and its condition; tap inserts at the cursor. None is required. Preview shows every
detail, so it says "Some lines need a tick when sending". Preview uses the saved terms (empty today).

**A field that is not listed.**
1. Ordinary words (a UPI ID, shop address, a fixed promise): type them. No development. `{` `}` cannot be used as
   ordinary text in message templates.
2. A token the app already fills but the picker does not list: a bug. After this change there are none.
3. A new value from app data (for example customer mobile, order date, courier in a delivered message): needs
   development, because the app must know where it comes from, what to do when it is empty and who may see it.
   Unknown tokens stay refused; nothing is guessed.

**Asking for a field:** a line under the picker, "Need something else? Type it as plain words, or ask for a new field
with the message name, an example and where it comes from." No form, nothing sent. A "copy request" button or
user-defined fixed fields would be new scope: **not planned unless you ask**.

**Tests.** For all 16 and both platforms: the picker equals the list above; every offered token saves and renders from
sample data (none left as `{x}`); excluded tokens are refused; no customer render ever contains a supplier cost and no
supplier render a selling price; saving with zero fields works; phone and laptop lists are identical.

### One place: Message Templates
Today `StorageScreen` has three buttons, and two of them (Terms, Customer message) open the same routes as two rows
inside Order messages (`Routes.terms(0L, false)`, `Routes.template(0L)`).

**Phone.** Suppliers & storage > Messages > **Message Templates** (the renamed Order messages page). Tabs:
- **Customer (12):** Customer price message, Terms and conditions, Order details, Order cards note, Payment reminder,
  Payment receipt, Shipment and tracking, Delivered thank-you, Refund confirmation, Advance held, Cancellation,
  Invoice caption. Price message and terms move to the top.
- **Supplier (4):** New order, Reminder to ship, Problem or claim, Cancellation or credit.

Each opens its existing editor; Back returns to the same tab. Your mobile number is its own row under **Your details**.
Shortcuts from a saree, the share composer, onboarding and supplier pages stay and open the same editors.

**Laptop.** `#/messages` becomes Message Templates with the same two tabs and order. The price message and terms
editors move there from Settings, using the same save and preview calls, so the phone's stored values are unchanged.
Settings keeps one Message Templates button and the mobile number. The unsaved-changes warning covers both moved
editors. Hints that say "add them in Settings" name Message Templates.

Stored keys, saved texts, defaults, previews and every send action are unchanged apart from the placeholder fix.

**Tests.**
- Suppliers & storage has exactly one message entry; the three old buttons are gone (phone and laptop).
- Customer lists those 12 once each and Supplier those 4; no title appears twice or in both tabs.
- Each row opens the right editor; Back keeps the tab; 320 dp and large text.
- Every template and the terms saved before the change open unchanged; a save on the laptop shows on the phone and back.
- Contextual shortcuts still open the same editors.
- Laptop: one editor per message; leaving with unsaved words asks first.
- Mobile number: visible under Your details, saved value unchanged.

---

## 2. Supplier payment rule

### Today
The order page asks for supplier confirmation and, for part payment, the customer balance. The Pay screen (phone
and laptop) lists every sent order with money owed and checks neither (`WholesalerService.ledger` / `markPaid`).
Neither path waits for the difference after a full-payment order's price is raised. Found in code, not reproduced on a device.

### One rule, one function
`supplierDue` = supplier price minus paid (cash and credit), never below 0. Cancelled or unsent orders are not owed.

An order is **eligible** when `supplierDue > 0` and either:
- **Normal:** status Confirmed, and customer money applied to the order is at least its current selling total
  (after discount, including any price increase). Full and part payment alike. Held advance does not count until applied.
- **Legacy exception:** the order is on the legacy list below. Customer balance is not considered.
  Payable is the smaller of today's due and the listed amount.

**Legacy list.** Written once, on the first start of the new version, in one transaction: the id and supplier due of
every order that is Shipped or Delivered with money still due at that moment. Stored as one entry in `app_text`
(it travels in backups), as the supplier lock already does. Orders and payments are not edited. The list is never
added to, so a later order cannot use it. Restoring a backup made before the update builds it from that data; a
later backup brings its own.

A shipped or delivered order with money due that is **not** on the list shows as "Needs review", not payable.
The app's own flows cannot create one (shipping requires the supplier paid).

### Where it applies
Order page (phone, laptop), Pay screen (phone, laptop), supplier account "Pay" button, Suppliers & storage cards,
credit selection, and inside the save transaction of both `payWholesaler` and `markPaid`. If any selected order is
no longer eligible the whole save is refused with the reason; nothing is partly recorded.

### Shown separately
Owed · waiting for supplier confirmation · waiting for customer payment · needs review · **Payable now** ·
credit held · credit selected · **cash to pay**. Credit is never netted against owed. An order waiting for two things
is counted once, under confirmation. Amounts are never negative.
On every card and in the totals: **Owed = waiting for confirmation + waiting for customer payment + needs review +
Payable now**. Zero lines are hidden.

### Shipping while the customer still owes
A supplier-paid order whose price was raised can still ship. Every ship action (order page and Shipping Inbox, phone
and laptop) first shows: "₹200 still due from the customer" with the order total and amount received, buttons
**Ship anyway** and **Don't ship** (the safe one is the default). No balance, no warning. The amount is checked again
inside the save; if it changed, the warning is shown again. A batch names each order and amount. Supplier payment
eligibility is unchanged.

### Acceptance tests
- Sent, unconfirmed: refused on all paths, including a direct laptop request.
- Part payment with balance; full payment with a raised price: refused until the difference is applied; then allowed.
- Price lowered, discount added, advance held or applied: eligibility follows applied money against the current total.
- Legacy listed order with customer balance: payable. The same order state created after the list was written: not payable.
- Legacy list: written once; not rewritten on restart; kept through backup and restore.
- Credit: selection above eligible refused; all-credit payment works; credit unchanged when a save is refused.
- Mixed selection with one order that became ineligible: nothing saved.
- Existing payment rows identical before and after upgrade.
- Totals reconcile with the lines above for every mix, including a needs-review order.
- Ship with a balance: warning with the exact amount on each path; Don't ship changes nothing; Ship anyway ships and
  records no payment; balance changed between warning and save asks again.

---

## 3. Suppliers & storage (screen 2)
Order: totals (owed, Payable now, credit held) · supplier cards · Add supplier · Archived with money ·
Phone (storage, Unused photos and Trash, Backup & restore) · Your details (mobile number) · Messages (one row,
Message Templates) · Laptop. Manage all stays at the top.

- "Pay supplier" is always visible on a supplier card; disabled with "No amount due", "Waiting for supplier
  confirmation", "Waiting for customer payment" or "Needs review". Waiting and review lines carry their amounts.
- Long supplier names wrap (never cut); large amounts stay on one line and move below their label if needed.
- Laptop Suppliers and Pay pages use the same lines, reasons and rule.
- Manage all, Archive, Reactivate, guarded Delete, history and credit are unchanged. Appearance stays hidden.
- The mobile number moves into a sheet with Save and Cancel; same stored value and rules.
- Storage adds the videos, label photos and Trash shares of the total.
- Tests: 320 dp and large text, keyboard open on the mobile number sheet, every current entry point still reachable,
  totals equal the sum of the cards.

---

## 4. Backup & restore (layout A)

### Folder
Android's folder picker, one folder, read and write kept across restarts and updates. Phone storage or an attached
drive only. A subfolder of Downloads, not Downloads itself. Optional; without it, today's picker. A moved or
inaccessible folder is reported; no other place is chosen silently. After uninstall or Clear data, choose again.
Nothing is moved, replaced or deleted automatically. Laptop backups go to the laptop.

### Verified
A backup is verified only when the whole file has been read (password if protected) and: every entry reads; each
file matches the size and SHA-256 in the backup's file list; the database passes integrity and link checks; every
photo, video and label the database names is present, or was already listed as missing, or videos were left out by
choice. Files from before the file list existed are checked by archive, database and named media.

Recorded on the phone: SHA-256 of the whole backup file, size, modified time, document id, the media hashes inside,
and when it was verified.

- Cheap check on opening the page: found, same id, size and modified time. Any difference, or no modified time:
  recompute the fingerprint. Equal size alone is never enough.
- The newest file's fingerprint is also recomputed once a day when the page is opened.
- Changed, missing or unreachable files do not count, and show why.
- Last backup (page, Suppliers row, reminder) = newest verified, still confirmed, non-safety backup.
- Existing records show "Not checked" until checked or a new backup is made.
- Each entry says "Videos included (n)" or "No videos", and "Only backup with these videos" when true. Safety copies
  are labelled "Safety copy · not counted as Last backup".

### Progress and failure
Writing, then Reading back, each with a progress bar and "Keep the app open". Success names the file. Failure says
which step failed, that app data is unchanged and that the earlier Last backup still stands, with **Retry** (a new
file) and Close. A file that was written but failed its check stays where it is, listed "Failed check", never
counted; the app can remove it from the list, and it can be deleted in the phone's Files app.

### Laptop
Download saves to the browser's download location on the laptop. The phone cannot see, check or delete that copy.
**Confirmed:** it does not count as Last verified backup and does not silence the reminder (today it sets Last
backup before the download even finishes). Both the phone page and the laptop card show, separately, "Last laptop
download: <date> · Not verified by the phone". The date is set only after the laptop has received every part, the
size matches and it tells the phone; a failed, stopped or partial download leaves the earlier date. It means the file
was handed to the browser, not that it is still on the laptop. Nothing on the laptop is ever removed by the app.
Download failure offers Retry. The laptop list of phone backups is
read-only: no delete, no folder choice. Restore is as today: upload, preview, safety backup saved on the phone,
tick, Replace everything; every failure says nothing on the phone changed.

### Delete
Only a single listed file inside the folder, after confirmation. Outside it: "Remove from list"; the file stays.

In this order, with backup and restore locked out:
1. Refuse if a restore or backup is running, or the file is an active safety copy (restore pending, or previous data kept).
2. Read an **independent** verified backup in full, now (a different file; safety copies do not count). Ask its
   password if protected. If none passes, refuse: last recovery copy.
3. Confirm the file to delete still has its recorded fingerprint. If it was never verified, read it first.
   If its contents cannot be read, refuse (it may hold media found nowhere else).
4. Compare its media, by content, with the phone (not counting Trash) and the backup just read.
   - Held only by this file: **blocked**.
   - Not in the other backup but on the phone: **warning with the counts and a required tick**.
5. Delete that one file; confirm it is gone; then remove its record. If deletion fails, keep the record.

### Reminder
Bottom sheet: 7, 14, 30 days or Off; current choice selected; applies on Save; Cancel, swipe or Back keeps the old one.

### Acceptance tests
- A new backup, plain and protected, is verified; a failed read-back never becomes Last backup.
- Same size with changed bytes, changed modified time, truncated, renamed, moved, deleted, unreachable: not counted.
- Delete refused: restore running, active safety copy, no other verified copy, wrong password, media found nowhere else.
- Warning and tick: videos on the phone only. Cancel at every step leaves all files.
- Alternative changed between listing and deleting: caught by the fresh read.
- Outside-folder file: no delete action exists.
- Folder lost, then chosen again; "Not now" behaves as today.
- Reminder: Cancel changes nothing; Save persists; reminder timing unchanged.
- Restore and its safety rules: existing tests unchanged and passing.
- Progress and each failure (no space, folder gone, read-back mismatch, interrupted app) shows Retry and leaves the
  previous Last backup.
- Laptop: a complete download changes only "Last laptop download"; a failed or partial one changes nothing; the
  reminder still fires on the verified date; no delete or folder control exists or is
  accepted by the server.

---

## 5. Unused photos: buttons under the navigation bar
**Reproduced** on the demo emulator with copied test files (nothing was moved or deleted by the app):
3-button navigation, both tabs, normal and 320 dp with large text: the Move to Trash button, and Empty Trash /
Restore, run under the navigation bar. With gesture navigation the Move button reaches into the handle area.

**Cause.** `UnusedPhotosScreen`'s `bottomBar` is a plain Column with no `navigationBarsPadding()` (the app draws edge
to edge). The Scaffold already gives the grid the bar's height.

**Fix.** Wrap the footer in the shared `BottomActions` (or add `navigationBarsPadding()`), keep 20 dp sides and at
least 10 dp above the inset. In the Trash tab, stack Empty Trash and Restore when the labels do not fit on one line
each. The grid keeps its own scroll and ends above the footer. No change to selecting, moving, restoring or emptying.

**Other states on this screen.** Empty lists show no footer. Confirm sheets and the photo viewer are unchanged; the
sheets are part of the acceptance run.

**Acceptance** (demo data, screenshot of each): Unused and Trash tabs; 0, 1, 5, all and 100+ selected; 360 dp and
320 dp with font 1.3 and 2.0; 3-button and gesture navigation. Every button fully above the inset, labels not cut,
48 dp targets, last grid row scrolls fully into view, both confirm sheets fully visible. A layout test with a set
bottom inset asserts the footer's lower edge is above it. Confirm sheets are opened and cancelled only.

---

## 6. Old orders lose their color photo after a color is renamed

**Reproduced** on the demo emulator with made-up order #3 (then the demo database was put back): Edit saree, remove
"Maroon", add "Wine Purple", Save. The Orders list and order page then show "Main photo: none for this color".

**Root cause.** An order line (and a cart line) keeps only `sareeId` and the color's name. Every saree save deletes
and re-creates the `saree_color` rows (`SareeService`), so their ids are not stable, and each screen finds the photo
by comparing the saved name with today's names. Rename, remove or re-detect a color and the match is lost. Two photos
with the same name: the first is taken, which may be the wrong one.

**Paths that do this** (all to use one shared function):

| Where | Code |
|---|---|
| Orders list, customer history (phone, laptop) | `ItemPic.forOrder` |
| Order page (phone, laptop) | `OrderViewModels`, `OrderService.full` |
| Money pending, money sheets, Record payment, supplier account, Shipping Inbox | `orderPics` (and `ReadyOrder.photo`) |
| Cart and checkout | `CartViewModels`, `OrderService.cart` |
| Label and group cards, order share | `orderCardFiles`, `orderLinePhotos`, `OrderComposer` |
| Laptop "download photos" zip | `OrdersApi` |
| Invoice | text only, no photo: nothing to change |

**Worse than the label (from the code):** cards, order sharing and the zip fall back to the saree's **main photo with
no note**, while printing the ordered color name. That can send the supplier a different color's picture.

**Fix.** The photo file path is the stable identity (a rename does not change it).
- Add `order_item.photoPath` and `cart_item.photoPath` (text, default empty). Migration 17 to 18, `DB_VERSION` 18.
  Store it when a color is chosen (cart, New order, checkout). Splitting a line copies it; rejoining lines also
  compares it.
- Show the stored photo. The ordered color **name is never changed**, nor quantity, prices, payments, supplier or
  history. The color dot comes from the color now on that photo, else none.
- **At upgrade**, fill a line only when exactly one photo of that saree carries exactly the saved color name (what
  is shown today). None or several: left empty. No similar-name guessing, and no name matching after the upgrade.
  Limit: if two names were swapped earlier, today's wrong picture is the one stored; "Change photo" corrects it.
- **Replace Photo** moves the stored path to the new file (the dialog already says orders will show it).
- **Remove photo** used by an order or cart: it leaves the saree but the file is kept for those orders (Unused photos
  treats it as used; backups and their checks include it). A saree used by orders cannot be deleted, as today.
- **Unavailable:** screens show the main photo labelled "Ordered color photo not available. Main photo shown."
  Cards, shares and zip include the line with a "Photo not available" box and never another color's picture
  (today a line with no photo at all is left off the label cards). The composer names the affected lines.
- **Correction:** on the order line, "Choose photo" / "Change photo" (phone and laptop) shows that saree's photos;
  you pick one and Save. Only that line's photo link changes. Also for cancelled and archived orders.

**Already affected orders.** Current data holds no trustworthy link for them: no rename history, and color rows are
replaced. A backup made **before** the rename does hold it (old name and photo path). Nothing reads old backups in
this plan: use "Choose photo". If there are many, a separate, approved read of one such backup could list suggestions
for you to confirm one by one.

**Acceptance.**
- Rename, then every path above still shows the same photo; old label unchanged. Same after swapping two names,
  changing cover or photo order, and re-running color detection.
- Duplicate names at upgrade: empty, shows unavailable; choosing fixes only that line. Two orders of one saree with
  different colors stay different.
- Removed photo (before the upgrade: unavailable; after: still shown). Replaced photo: new one everywhere.
- Unavailable line: cards, share and zip never contain another color; the line is still present.
- Cart renamed before checkout: order gets the chosen photo. Partial cancel and undo keep photos apart.
- Archived supplier; cancelled and archived orders; current orders unchanged.
- Migration: every existing value identical, only new columns filled; backup and restore before and after; a
  version 17 backup restores and is filled by the same rule.
- Phone and laptop, 320 dp large text for the picker.

**Approval needed.** The migration: a version 17 build cannot open upgraded data. Make a backup with videos first.

---

## Before any phone install
A verified backup **with videos included** (the phone's 26 Dec backup has none). Demo checks first, then install only
with approval.

## For you to confirm
- Part 6 adds two database columns (version 18). Approve it, or the old-order fix waits.

Defaults in part 6 that you can change: screens show the main photo, clearly labelled, when the ordered color's
photo is unavailable; cards and shares put a "Photo not available" box there and can still be sent.

No other decision is open. Implementation starts only when you approve it.
