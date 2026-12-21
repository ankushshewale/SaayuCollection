# Laptop view: build plan

Design boards: https://claude.ai/artifact/NtntB9EHhawvLM3gmvUttT (13 boards: B Add saree, D Home, E Sarees, F Orders, G Order detail, H Customers, I Wholesalers and pay, J Saree detail, K Cart, L Customer and payment, M Order actions, N Settings, O Backup). Fixed sidebar and top bar, only the content scrolls.

Goal: the same things you can do on the phone, in a laptop browser, through a small web server inside the phone app (same Wi-Fi), with a simple on/off switch and no login.

## What I found in the code (these shape the plan)

1. **Business logic lives inside the ViewModels**, for example `SareeEditViewModel.save` (checks, photo and color rows), `CartViewModel.place` (order, items, payment rows), the order, shipping and payment ViewModels. The web server cannot call a ViewModel. If I copy that logic into the server, the phone and the laptop will slowly disagree. So each slice below first **moves the logic into plain service classes** that both the ViewModel and the web API call. The pure rules (`OrderRules`, `Ledger`, `Pricing`, `WhatsAppParser`, `HomeStats`) are already shared and tested.
2. Database is **version 10** (migrations up to 9 to 10). `CLAUDE.md` still says 4; fix that line.
3. `PhotoStore.import` takes an Android `Uri`. The web upload sends bytes, so it needs a bytes version with the same 1280 px, JPEG 80%, EXIF rotation, and the same color detection (`colorShares`).
4. Only the `domain` package has tests (JUnit, no Room, no Robolectric). Services need DB tests, so add Robolectric with an in-memory Room database.
5. Reference to copy from (our own code): Money SpendOptic has a 223-line socket server (`data/pc/LocalHttpServer.kt`), a foreground service of type `specialUse` (`system/PcManagerService.kt`) and plain JS pages in `assets/pc/`. No library needed. I would copy the approach, not depend on that project.

## Design decisions

- **Server:** the small socket server above, plus multipart/stream handling. One photo per upload request (max about 15 MB), written to a temp file, then scaled.
- **Service:** foreground service (`specialUse`) with a notification "Laptop view is on" and a Stop button; holds a Wi-Fi lock so Wi-Fi does not sleep; switch is in Settings (phone) and stays off after a reboot until switched on. Shows the address and a QR code on the phone.
- **Front end:** plain HTML, CSS and JS in `app/src/main/assets/web/` (no build step, nothing to install). Open Sans bundled in the app so it works with no internet. Same plum and cream design as the boards.
- **API:** JSON under `/api/...`. Money stays whole rupees. Photos at `/photo/<id>?w=400` with cached thumbnails (the Sarees grid shows many photos; full 1280 px images would be slow).
- **Live updates:** `/api/version` counter bumped by Room's invalidation tracker; the page checks every 2 seconds and refreshes the open list. Changes on the phone appear on the laptop and the other way round.
- **Two people editing the same record:** every record sent to the page carries a `rev` (hash of its fields). A save with an old `rev` is refused with "Changed on the phone, reload", never silently overwritten. Orders and payments are append-only operations, so they cannot clash.
- **Wholesaler switcher:** the laptop keeps its own selection in the browser. It does not change the phone's `currentWholesalerId` (otherwise the two would fight).
- **Safety even without a login** (this is about other websites, not people): the server accepts only JSON requests with a custom header and a matching `Host`/`Origin`, answers no cross-site requests, binds to the Wi-Fi interface only, and turns itself off after a chosen idle time. Without these, any web page open in the laptop browser could send requests to the phone's address and delete data. Nothing here adds a login.
- **Phone-only on purpose:** contact import, the delayed-order notification, Drive backup. Laptop replacements: Share to Status becomes "Download photos + Copy caption"; WhatsApp share becomes Copy message and wa.me / WhatsApp Web links; backup also downloads a copy to the laptop.

## Slices (each ends in something that works, with tests, and its own commit)

Each slice = extract service from ViewModels (phone behaves exactly as before) + API + web page + tests.

0. **Prep** (small): fix `CLAUDE.md`; add Robolectric and in-memory Room test setup; add a `docs` note. Exit: `./gradlew test` passes, nothing changes in the app.
1. **Server and shell:** `LocalHttpServer`, `WebService`, on/off switch and address screen in Settings, auto-off, notification, Wi-Fi lock, static assets, `/api/version`, the fixed sidebar and top bar page frame, request guards. Exit: laptop opens the page, shows "Phone connected"; switch off stops it; guard tests pass (wrong Host, no header, oversize body).
2. **Sarees (the reason for all this):** `SareeService` (save, delete, mark sold, copy to another wholesaler), photo upload and reorder, color detection, paste WhatsApp message (`WhatsAppParser`), list, detail, add/edit, Share to Status download. Exit: add a saree with 5 photos from the laptop and see it on the phone with the right colors.
3. **Customers and addresses:** `CustomerService` (refuse duplicate mobile, delete only if all orders cancelled), list, detail, edit, addresses.
4. **Cart and orders:** `CartService`, `OrderService` (place, record payment, send to wholesaler with each saree's color and that color's photo, ship, deliver, issue, resolve, cancel, edit prices) moved out of the ViewModels; `OrderRules` stays the single source of state. Pages: Cart, Checkout, Orders, Order detail, Order actions. Exit: an order made on the laptop goes through every state; the totals equal what the phone shows.
5. **Wholesalers and money:** pay wholesaler, payment history, wholesaler edit and terms.
6. **Settings, templates, backup, storage:** terms, customer message template, clean-up, backup now and restore (zip upload, with a confirm and a safety backup first).
7. **Home:** `HomeStats` numbers, needs-attention counts, quick actions.
8. **Hardening:** see test plan below, performance with a big catalogue, IP change, sleep, and a full manual pass.

Order is chosen so you can start using the laptop for adding sarees after slice 2.

## How we make sure it works

- **Same rules for both:** services are the only place that writes data. Tests prove the phone path and the API path give the same rows.
- **Automated (JVM):** service tests on in-memory Room (duplicate code, margin and price, delete removes photos, order total and profit, payment makes "paid in full", send is blocked until paid, delete customer rule); API tests that start the server on a free port and call it (status codes, bad input, 409 on stale `rev`, guards, upload limits); the existing domain tests keep passing. Full `./gradlew test` and `assembleDebug` before each commit.
- **Real device checks (I run them with `adb forward` plus the in-app browser, so no Wi-Fi needed for my part; you do one pass on real Wi-Fi):** phone and laptop open together; add saree on laptop, edit price on phone, see the laptop update; upload 10 photos at once; switch Wi-Fi off and on; lock the phone for 10 minutes with the switch on; kill and reopen the app; restore a backup with the server on.
- **Performance targets:** Sarees page with 500 sarees under 1 second after the first load; thumbnails 400 px, cached by the browser.
- **Known risks I will test, not assume:** Android may stop the service on some phones (battery saver), the router may isolate Wi-Fi clients (then the address does not open; the page says how to check), the phone's address changes after reconnecting (the Settings screen shows the current one and the page shows "Phone not reachable" with a retry), very large photos (HEIC, 48 MP) when decoding in memory.

## Not in the first version

Edit-format for the wholesaler message, Track parcel, Refund (already left out on the phone). Several people at once on different laptops (works, but only one is tested).

## Decisions (confirmed by Tejas, 2026-12-21)

1. Auto-off after **4 hours** idle.
2. **Add the cross-site guards** (no login).
3. The laptop **keeps its own wholesaler selection**, separate from the phone.
