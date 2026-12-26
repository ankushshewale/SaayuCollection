# Corrections plan: progress record

Design: `docs/mockups/payments_discount_messages_board.html`. Order: 1, 1A, 1B, 2, 3, 4, 5.
Rules: demo app on an emulator and made-up data only; no phone install, no real data, no commit or push.
Testing: focused safety checks per phase; full regression and end-to-end once, at the end.

## Phase 1B: supplier lock and Delete supplier (built 2026-12-26)
- [x] `SupplierLock` marker in app_text (no schema change); delete only when nothing refers to the supplier, checked again in
  the transaction and in the SQL; supplier of a saree with order history is locked; Copy takes a name
- [x] Phone and laptop; laptop has its own delete routes (DELETE still archives); versionCode 3, 0.3.0
- [x] Tests (`SupplierDeleteTest`, API and sign-in tests); emulator: blocked and allowed delete
- Left for the final round: laptop dialogs in a browser, locked supplier on Edit saree, Copy screen, large text

## Phase 1A: Supplier wording (built 2026-12-26)
- [x] Screens, messages, errors, notification, backup counts, phone and laptop; database names, routes, keys, saved text unchanged
- [x] Q1 A reminder sentence; privacy check also blocks "supplier cost"
- Expected test texts changed: "This supplier is archived" (OrdersApiTest), "Enter the supplier cost" (SareesApiTest,
  InboxServiceTest, SareeServiceTest), "Choose the supplier to copy to" (SareeServiceTest), "Choose a supplier" (InboxServiceTest, SareeServiceTest), "1 supplier" (BackupRecordTest)
- Left for the final round: look at every screen, 320 dp with large text, 760 px laptop

## Phase 1: safe restore and reminders (built 2026-12-26)
- [x] Backup file format with manifest, `settings.json`, journaled swap with rollback, startup recovery
- [x] Compile; safety tests (`RestoreSafetyTest`, old restore tests moved to the new flow, assertions kept)
- [x] Phone screens, laptop flow and page, reminders (card, notification, "Remind me")
- [x] Emulator smoke: backup, preview, safety backup, replace, restart, "Backup restored."
- Approved behaviour changes in old tests: restore now goes check, safety backup, confirm, next start. Unused media files
  stay on the phone after a restore (before: removed). `BackupZipTest` now runs under Robolectric (JSON classes).
- Left for the final round: laptop restore page in a browser, keyboard and large text, missing-files list on screen,
  startup time with large videos (files are hashed before the app opens).

## Phase 2: order messages (done, 2026-12-26)
- Settings > Order messages on phone and laptop (`#/messages`): one editor per message, placeholder chips, preview with a made-up order, Reset (asks first), Save. Only changed words are stored (app_text `msg_<kind>`; empty means default). Rules in `domain/share/MessageTemplates.kt`, filled by `ComposeText`; the laptop asks the phone, no rule is in JavaScript.
- New optional messages: payment receipt, refund confirmation (only for a recorded refund), delivered thank-you (offered after Mark delivered; close to skip). "Optional messages to the customer" on the order page. "Advance held" has its words; phase 3 offers it.
- Gaps closed: misspelt placeholder refused (price message too), phone price message has Reset to default, laptop order page has Remind supplier.
- Tests: MessageTemplatesTest, OrderMessageSaveTest; full unit suite 529 passed.
- Left for the final round: these screens on the emulator and in a browser (keyboard, 320dp large text), the thank-you offer, a receipt and a refund confirmation by hand.

## Phase 3: discount and excess advance (done, 2026-12-26)
- Database 16 (15 → 16 adds `order_item.discount`, `orders.discountPercent`, table `advance_hold`; old rows arrive with 0 and no held money; `DB_VERSION` 16). A 15 build cannot open the data.
- Discount on the whole order (rupees or %), at checkout (per delivery address) and in Edit prices, phone and laptop; catalogue price and supplier cost unchanged; below cost needs a tick. Shared over the lines by value; a cancelled part takes its share, undo puts it back.
- Excess: refund it, or "Keep as customer advance" with the customer's agreement (no money moves). Held money can be refunded, used on another order, or put back on the same order after a price rise, only when agreed. All held changes are add-only rows.
- Shown: order page, invoice (Subtotal, Discount; kept money is not counted as paid), order details and receipt messages, advance confirmation, Money pending (cancelled + active split).
- Tests: DiscountServiceTest, a 15 → 16 migration test; full unit suite 538 passed. The migration test helper now uses the app's full migration list.
- Left for the final round: every new screen on the emulator and in a browser (keyboard, 320 dp large text), both invoice styles by eye.

## Phase 4: part payment (done, 2026-12-26)
- Database 17 (16 → 17 adds `orders.paymentMode` FULL/PART and `orders.advanceRequired`; existing orders read FULL; `DB_VERSION` 17). A 16 build cannot open the data.
- Checkout (phone and laptop): Full advance (unchanged, preselected) or Part payment with the advance per delivery address; above ₹0 and below the total; warning below cost.
- Goes to the supplier once the agreed advance is in; the supplier is paid only after the balance (D1). Shipping and delivery as before.
- Order page shows parcel and money pills, record payment and reminder at any stage (a second tap records nothing). Reminder sentence follows the stage (U1). Money pending lists balances; Home has "To receive from customers".
- Home: delivered gross profit counts only orders delivered and paid; unpaid delivered profit is on its own line, for all orders, existing ones included (D3, R1, R3).
- Tests: PartPaymentTest. Changed fixtures: `OrderRulesTest` passes the received amount to `canPayWholesaler`; two `HomeStatsTest` delivered orders now have their payment recorded (same expected figures).
- Left for the final round: checkout, order page, Money pending and Home by eye (phone and browser, 320 dp large text).

## Phase 5: password-protected backups (done, 2026-12-26)
- Optional "Protect with a password" on Backup & restore: a `.saayu` file, today's zip encrypted with Google Tink (`tink-android` 1.15.0, 1 MB AES-256-GCM blocks), key from PBKDF2-HMAC-SHA256, 600,000 rounds. Read back in full before "Backup saved". The password is never stored.
- Restore asks for the password each time; wrong password or a changed or cut file changes nothing; plain zips restore as before; the laptop says to open protected files on the phone.
- The safety copy made before a restore stays a plain zip (checking it at the next start needs no password).
- Tests: ProtectedBackupTest; full unit suite 546 passed.
- Left: time the key step on the real phone.

## Final round (2026-12-26)
- 546 unit tests pass in debug, demo, phone and release; debug, demo and phone builds succeed; `node --check` passes on the laptop scripts. Demo build installed on emulator-5554 only.
- By hand on the emulator (320 dp with large text, then normal): discount and part payment at checkout, Home and Money pending, order page, Edit prices below cost, keep as advance, Simple bill, protected backup, wrong password, full restore with safety backup. Data came back and no crash.
- Laptop pages against a temporary plain-HTTP test server on demo data (removed afterwards): order page, Home, checkout with part payment, Money pending, Settings, a 700 px window.
- Found and fixed: the balance buttons made the order page's bottom bar too tall with large text (now in the page); clearing an existing discount in Edit prices closed the box.
- Not tried: real phone, real WhatsApp, HTTPS, Safari, laptop restore upload, Classic invoice with a discount by eye, message editor and supplier delete in the browser.
- Differs from the board: the safety copy made before a restore has no password; Money pending is the Orders filter, not one combined page.

## Remaining demo-only checks (2026-12-26)
Replaces the laptop, invoice and HTTPS items under "Not tried" above.

Setup: a second emulator (`Pixel_Tablet`, started `-read-only`, so nothing is saved) with a copy of the demo data. The laptop page ran against the demo app's real HTTPS server through a test relay on localhost that checks the app's own certificate authority; sign-in was the real scan (QR placed in the emulator's camera scene) and Approve. No trust or security setting was changed. An SDK scene file (`Toren1BD.posters`) was edited for that run and restored (same SHA-256). Relay, tablet emulator and port forwards are stopped.

- HTTPS: TLS 1.3, certificate verifies against the app's authority for 127.0.0.1; refused without it; plain HTTP gets no answer; data routes give 401 without a session. The browser itself spoke plain HTTP to the relay.
- Laptop restore, refused with data unchanged: not a backup, cut file, corrupted file, protected file ("Open it on the phone"), confirm before upload, confirm before the safety backup, confirm without "replace".
- Laptop restore, aborts: Cancel on the laptop at the preview and after the safety backup; Cancel on the phone (laptop says so); leaving the phone's save picker (stays on the preview). Writes from the laptop are refused while a restore is waiting.
- Missing file: the saree photo is listed by name; the safety backup stays off until it is acknowledged.
- Full restore from the laptop: safety backup saved, read back and checked on the phone (134 files), confirmed on the laptop, app restarted, "Backup restored". Database 17, integrity ok; changes made after the backup are gone; settings restored; the missing photo is back.
- Message editor: unknown and wrong-side placeholders block saving, empty and missing required placeholders block, chips and preview work, save shows "Edited", Reset asks and restores the default, leaving with unsaved words asks. Nothing was sent.
- Delete Supplier: a used one is blocked with its counts (the direct call deletes nothing) and offers Archive; an unused one asks, Cancel keeps it, Delete removes it, a second delete says gone.
- Held advances and unpaid profit, phone and laptop: ₹500 active + ₹300 cancelled = ₹800; "+ ₹250 on 1 delivered order not yet paid for". The app's own flows do not produce a delivered unpaid order, so one payment was lowered in the throwaway database to stand in for an older record.
- Classic invoice with discount (order #11, preview on screen): Subtotal ₹3,000, Discount −₹2,500, Total ₹500, Paid ₹500, both payment rows. The PDF was not exported in this round.

Found and fixed:
- A placeholder with one bracket (`{first_name, …`) could be saved and would be sent as typed. Now refused ("is missing a bracket") for every editable message, phone and laptop; test added to `MessageTemplatesTest`.
- The approved board shows the cancelled + active split on Home and marks each advance; the app did neither. Added on phone and laptop.

After the fixes: 547 tests pass in debug, demo, phone and release; debug, demo and phone builds succeed; `node --check` passes. Final demo build installed on emulator-5554, starts without a crash.

Remaining limitations:
- Desktop Safari not tried: it would need the certificate trusted or a Safari automation setting changed. Xcode is not installed, so no simulator Safari either.
- Real phone, real WhatsApp and real Wi-Fi from a laptop not tried.
- Restore abort cases checked by unit tests only (`RestoreSafetyTest`), not by hand: killed mid-swap, full storage, data changed after the safety backup.
- The restore preview's loss warning names orders, payments and sarees; a customer added after the backup shows only in the counts table.
- Unchanged by decision: the pre-restore safety copy has no password.

## Phone install (2026-12-26 18:57)
Installed on Saayu's phone in place as 0.3.0 (database 15 to 17). Starts without a crash. Not yet tried there by hand.

## Backup, suppliers, templates and order photos (2026-12-26, on the phone since 21:49, not committed)
`BACKUP_SUPPLIERS_MESSAGES_PLAN.md`, all phases. Database 18: `photoPath` on order and cart lines, and a one-time list of orders already shipped with supplier money owed (`supplier_legacy` in `app_text`). A 17 build cannot open upgraded data.

Checked on the `SaayuDemo` emulator (demo data only):
- In-place upgrade from the previous demo build (database 17): integrity ok, no foreign key errors, orders, payments, lines (old columns), sarees, photos, colors, customers and suppliers byte-identical; the ambiguous line stayed without a photo; the old shipped debt was listed.
- Choose photo, Suppliers totals, shipping with money due, backup written and read back, card warning for a missing color photo.
- 320 dp with large text and three-button navigation: Suppliers, mobile number sheet with keyboard, Backup and reminder sheet, templates, editor with keyboard, field picker, unsaved-changes prompt, Unused photos and Trash footer (three made-up files moved to Trash).
- Laptop pages against a temporary plain-HTTP server on 127.0.0.1 with demo data (removed afterwards): Home, Suppliers, pay page, order photo choice, ship warning, Message Templates, settings backup card text.

Found and fixed during the checks: a backup changed by another app still showed Verified (the phone listing was stale; files on the phone are now asked directly); the Trash footer buttons touched.

Not done or not tried:
- A cloud (Drive) backup file not tried.
- "Not now" for the backup folder is forgotten when the app restarts.
- With large text the message editor's title is cut to "Message te…".
- Backups made before this show "Not checked" until checked, so Last verified backup is empty at first.
- Real phone, real WhatsApp, HTTPS laptop view and Safari not tried. A real install needs a fresh verified backup with videos and separate approval.

### Acceptance checks closed afterwards (2026-12-26, demo data)
- `UnusedFooterTest` (3 cases, 48dp navigation bar, narrow with large text and normal): buttons above the bar, not touching, big enough. All three fail with the inset padding removed. The footer is now its own composable (`UnusedFooter`), unchanged in behaviour; `ui-test-junit4` added for tests only.
- Emulator: chose a disposable folder (`Download/saayu-demo-disposable`), backup saved into it; deleting the only verified copy refused; a file outside the folder offers only Remove from list; Keep the file keeps it; Delete file removed exactly that one file.
- Laptop page (temporary 127.0.0.1 server): Download a backup clicked, all parts fetched, completion accepted; "Last laptop download ... Not verified by the phone" set while "Last verified backup on the phone" (made-up 20 Dec 2026) stayed. The browser's save dialog was completed by the user, who reports the saved ZIP intact (145,729 bytes).
- Final run after these checks: 576 tests in each of debug, demo, phone and release, none failed or skipped; debug, demo and phone builds succeed.

### Phone install (2026-12-26 21:49)
OnePlus CPH2401, in place with the same signing key. Backup taken just before (708,287,871 bytes, SHA-256 9e3892d5db683d0b2000281b89265d0d48f9bb9dd7bc7811f4760198edcb538b): manifest and every file hash match, database 17 integrity ok, 75 of 75 videos. Installed APK SHA-256 starts 406b9807. Starts without a crash. Not tried by hand; earlier backups show "Not checked" until checked.
