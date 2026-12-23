# Saayu's Collection: notes for Claude Code

Personal Android app for one user (Saayu) on one phone (Android 14, minSdk 33). Not for Google Play. English-only UI. Resells sarees from wholesalers (first: Mauli Textiles). Owner: Tejas.

## Stack and decisions
- Kotlin, Jetpack Compose (Material 3), Room (local only, no cloud), Navigation Compose, manual DI (`AppContainer` in `SaayuApp.kt`), no app lock (the laptop view has a QR sign-in).
- Package `com.saayu.collection`. Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, run Gradle with JDK 21.
- Selling price = wholesale price + per-saree margin (rupees). Money is whole rupees (Int).
- Multiple wholesalers; `SettingsStore.currentWholesalerId` 0 means "All wholesalers".
- Backup is manual (one zip to Drive or phone storage), built. A Backup & restore page lists the last 5 backups (date, size, counts of sarees, photos, wholesalers, customers, orders, payments) kept in SettingsStore, not the database.

## Designs (source of truth for the UI)
`design/screens_latest/*.png` (32 screens) and `design/source/*.dc.html`. Plum `#7A1F4B` primary, cream background. Match these when building screens.

## Done
All of the steps below are built, compile, and pass `./gradlew test`. They have been installed on the phone; only some were tried by hand, so expect bugs.
- Milestone 1: entities for all 8 tables, WhatsApp message parser (Mauli Textiles format), onboarding, wholesaler switcher, list and edit, terms, Home, Sarees list, paste message, add, edit, delete saree.
- Photos: Android photo picker (multi select), copied into `files/photos`, scaled to 1280 px, JPEG 80%. Paths in the database are relative to the files folder. Cover photo on cards, swipeable pager on detail.
- Colors are per photo (`SareeColor.photoPath`). `PhotoStore.colorShares` returns ONE color per photo: `SareeColors.bodyColor` takes the median color of the saree body (lower middle of the photo, 20-80% across, 60-90% down; the pallu fold on top and the background are ignored) and names it from `SareeColors.detectable` (46 names whose values were measured on 60 real Mauli photos; 56 of 60 matched a ChatGPT reference list, the misses are near-identical dark reds/blues). That color starts chosen, typed colors go on a "Whole saree" row. Existing photos are detected when the edit screen opens. Tapping a color chip on the saree detail slides to that color's photo. Messages and orders use distinct color names.
- Messages (`CustomerMessage`): Share to Status sends photos plus a caption (name, code, description, colors, never the price). The price message (when a customer asks) comes from one global template with {name} {code} {price} {colors} {details}; terms are separate. After the customer decides: "Copy message + terms" on the saree, or "Send details + terms to customer" on the order. "Copy terms" copies only the terms. Terms and the template live in `app_text`, are the same for all wholesalers, and open as a preview with Edit (Settings has buttons for both).
- WhatsApp style toolbar (bold, italic, strike, monospace, bullets, numbers, quote) in saree details, terms and the customer message, via `WhatsAppMarkup` (markers kept as typed; shown styled with `MarkupText`).
- Customers: "Import from contacts" (name, mobile, address; asks the contacts permission, falls back to the number picker; asks which number with its label), duplicate mobile numbers are refused, delete customer (only if all their orders are cancelled; those orders go too).
- Send to wholesaler: message is editable with Reset; with the photo attached it opens the wholesaler's chat directly (`jid` extra).
- Layout: the app root pads for the keyboard (`imePadding`), status and navigation bar icons are forced dark, saree detail actions are compact (Share to Status, then New order, Copy message, Copy terms in one row).
- Backup & restore page: last 5 backups with date, size, file name and counts, "Restore this backup" if the file still exists.
- Milestone 2: New order (customer and saree pickers, color, price, received now), Orders list with filters, Order detail with timeline, Record payment, Send to wholesaler (blocked until paid in full), Shipping (courier and tracking required), mark delivered, report and resolve an issue, cancel. Order state is derived, see `OrderRules`.
- Milestone 3: Customers tab (list, detail, edit), Pay wholesaler (owed per sent order, OUT payments, history), "Wholesalers & storage" screen (gear icon on Home) with sold-out photo clean-up, backup to one zip, restore.
- Posted log: table `status_post` (saree, time; migration 10 to 11). After Share to Status the phone asks "Did you post it?" when you come back (`PostedPrompt`) and the laptop asks after Download photos or Copy caption; Yes logs the time and moves a "Not posted yet" saree to Available (`SareeService.logPosted`). Saree detail shows count, last time, history with Remove, and "Mark as posted now".
- Database is version 14 (migrations 1 to 14 are in `AppDatabase`; 13 to 14 added `archivedAt` to orders; 12 to 13 added the Shipping Inbox tables; 11 to 12 added the two Saree Inbox tables; schemas are exported to `app/schemas`, keep them; 3 to 4 added `photoPath` to `saree_color`, so each color can belong to a photo). Migration 1 to 2 adds `expectedAt` and `issueNote` to `orders`. Migration 2 to 3 adds `app_text` (terms and the customer message template are global, the same for all wholesalers; the old per-wholesaler `termsText` and `message_template` are unused). Any schema change needs a new migration (the phone holds real data).

- Laptop view (all 8 slices built, plan in `docs/LAPTOP_VIEW_PLAN.md`): a Laptop switch in Settings starts a small web server on the phone (`web/`, foreground service, off after 4 hours idle, home-network addresses only, HTTPS only with a certificate the laptop trusts once, sign-in by scanning a QR and approving on the phone; setup in `docs/LAPTOP_HTTPS_SETUP.md`). Keep every data route behind the session (`WebApp`), and no plain HTTP fallback. On the phone since 2026-12-23 15:04 (app APKs for rollback in `~/SaayuBackups/rollback-2026-12-23-f/`); Safari not tried. Pages are plain JS in `app/src/main/assets/web/` (baked into the APK, so a page change needs a rebuild and reinstall). Phone and laptop share service classes in `data/` (`SareeService`, `CustomerService`, `OrderService`, `WholesalerService`, `SettingsService`, `HomeService`). Backup and restore go through the page in 8 MB parts. Tested on the emulator and in JVM tests only; the real Wi-Fi pass from a laptop is still to do. Videos can be added, played and removed on the laptop (sent in 8 MB parts to `web_video_<id>.part` in cacheDir, then `VideoStore.importFile`; played with range requests from `/video`; saved through the `videos` list in the saree save, left alone when the list is missing). Not on the laptop: label cards, invoice, delivery-detail tick boxes, QR code.

## Added date
Saree cards, rows and detail show "Added on d MMMM yyyy" (full month name) (phone `domain/AddedDate`, laptop `addedOn` in `sarees.js`, in that device's time zone) from `Saree.createdAt`. Editing never changes it; a missing value shows "Not available". A copy to another wholesaler and an inbox draft added to the catalogue get the day they became a saree. On the phone since 2026-12-22 21:41 (full month name since 22:19).

## Catalogue (the former Sarees section)
Named "Catalogue" on screen; routes, API paths and code still say sarees. Filters (wholesaler, status, type, color, price, added date, search) are the Catalogue's own, separate from the app-wide switcher, and are not saved. Type and color groups are worked out from names by `domain/CatalogueFilter` (the laptop gets them per saree and repeats the matching rules in `sarees.js`: change both). Share and Mark sold act only on listed sarees. Phone: one chip per filter, search and chips hide on scroll down (`ui/sarees/HidingHeader`). Laptop: status left, dropdowns right; a dropdown closes when anything outside it scrolls. No schema change. On the phone since 2026-12-23 01:16 (backups in `~/SaayuBackups/preupgrade-2026-12-23*/`). Share is a two-step sheet (colors and Next, then card details and the three buttons), on the phone since 2026-12-23 01:26.

Later on 2026-12-23 (phone only, on the phone since 2026-12-23 03:59): the search box is hidden behind a search icon beside the cart and animates open and closed (closing clears the text); the Status filter is gone (domain too; the laptop keeps its own); chosen filters come first, each with a ✕, a count badge when Type or Color has several values, and no "Clear all" except on the empty list; a little space under the view buttons. "Mark sold" is unchanged.

## Color photo grid
Share (step 1), Add to cart (phone and laptop) and "See all colors" on the saree detail pick colors as photos (`ui/ColorPhotoGrid.kt`; laptop `addToCartDialog` in `orders.js`), one tile per color name, 2 or 3 columns remembered (laptop 4 or 6). The cover photo stands in only when a saree has one color. In "See all colors" a tap shows the color on the saree screen and the cart button opens Add to cart on that color. Add to cart takes one color at a time. On the phone it is a bottom sheet (`AddToCartSheet`: cart icon with count, quantity row, Cancel and Add to cart) that stays open after adding; on the phone since 2026-12-23 03:09. The full-photo dialog reaches under the navigation bar unless its height is capped. Built 2026-12-23, checked on the emulator, on the phone since 2026-12-23 02:59 (backup in `~/SaayuBackups/preupgrade-2026-12-23-c/`).

## Saree detail (phone)
Order: photo and colors, price sum (wholesale + margin = selling price, added date inside), Details (folded to 6 lines, Show more), Message for customer (Copy left, Copy + terms center, Terms only right), Posted to Status, then Edit / Copy to another wholesaler / Delete. Bottom bar: Share and Add to cart, half each. Change status and the status pill were removed on purpose, so the phone detail cannot change a status (the laptop still can). Sections are in `ui/sarees/SareeDetailSections.kt`. Board: `docs/mockups/saree_detail_board.html` (local only). Built 2026-12-23, on the phone since 2026-12-23 03:59.

## Home (phone)
Header (date as "Wed 23 Dec 2026", wholesaler chip, gear) stays on top while the page scrolls. The fourth card is "Unrealised profit" (profit on orders not delivered or cancelled, all dates, with the order count) instead of "Owed to wholesalers"; what is owed is still on the Wholesalers page. The laptop Home has the same card (its date and header are unchanged). Built 2026-12-23, on the phone since 2026-12-23 03:59.

## Shipping page (phone)
"Ship to" card with one row per saree and color (photo, code, quantity; tap opens the saree), then a Courier card (India Post, Shree Anjani Courier, Other; tracking number; expected date). The laptop offers the same couriers (its layout is unchanged). The WhatsApp message and the "8 days from shipping" wording are unchanged. Built 2026-12-23, on the phone since 2026-12-23 03:59.

## Videos on the saree page and in Share
Each video has a circle after the colors (first frame, play icon); a typed color with no color value shows its photo in the circle. The Share sheet has a Photos | Video switch when a saree has both: photos and videos are never sent to WhatsApp together, and the Catalogue's "Share N to Status" sends photos only. The copy icon on Details copies them without price lines (`CustomerMessage.detailsOf`). Built 2026-12-23, checked on the emulator (no WhatsApp there), on the phone since 2026-12-23 12:36; the user confirmed it works on the phone.

Later on 2026-12-23 (checked on the emulator and in a browser, on the phone since 2026-12-23 12:53): the circle row follows the photo, keeping the active circle near the middle; both sides of the Share sheet have the same height (`colorGridHeight`, the longer grid decides). Several videos are called "Video 1", "Video 2" everywhere (`videoName`, also in `sarees.js`). The laptop saree page has the same: video chips after the colors that play in the big photo area, a photo in the chip of a color without a value, Photos | Video in Share to Status (Download video fetches 4 MB ranges and joins them), and the copy icon on Details (`details` in the saree API).

Items on the order page open their saree (row with ›), and the Home header has no scroll shadow (2026-12-23, checked on the emulator, on the phone since 2026-12-23 04:35).

## Cart page (phone)
A saree with one line in the cart gets a single card; two or more colors are grouped under the name (one line, "…"). Clear cart is in the top bar, the footer shows the saree count, + stops at 99, and the name opens the saree. The empty cart's button is "Browse Catalogue". Leave the cart or checkout for a tab with `leaveToTab` in `AppNav`, not `navigateTab`: a tab saves the screens open on it, so the cart came straight back. Board: `docs/mockups/cart_2a_board.html` (local only). Built 2026-12-23, checked on the emulator, on the phone since 2026-12-23 04:35.

## Checkout customer sheet and list headers (phone)
Keep the UI consistent across screens (the user's standing rule). Checkout picks and adds the customer in bottom sheets (`ui/cart/CustomerSheet.kt`; a used mobile number is refused through `CustomerService`, the two-numbers chooser is a sheet there only). Customers and Catalogue share the search icon and box (`ui/SearchBar.kt`); Catalogue, Orders and Customers have the same round add button in the header and a 26sp title (no floating buttons). Built 2026-12-23, on the phone since 2026-12-23 04:35.

Customers tab too: new and edit customer and address are sheets (`ui/FormSheet.kt`, nav `dialog` routes), delete questions are sheets, and both new-customer forms have Import contact and Paste details.

The four tab screens (Home, Catalogue, Orders, Customers) use 16dp side margins (on the phone since 2026-12-23 04:35).

## Group card for the wholesaler (phone)
Orders with 2+ lines offer Separate cards or Group card on Send to wholesaler and on the reminder with cards (`settings.groupWholesalerCards`, Separate until chosen). `ui/sarees/GroupCard.kt`: at most 4 lines a card, delivery details on every card, whole photos, numbers matching the message, "N items · Card p of n" (never "one parcel": packing is not known). Customer cards, single-line orders and the text message are unchanged; the laptop has no label cards. Built 2026-12-23, checked on the emulator, on the phone since 2026-12-23 17:41; not yet tried in real WhatsApp. Board: `docs/mockups/grouped_card_board.html` (local only).

## Shipment message to the customer
`OrderRules.shippedMessage` builds it for phone and laptop, first send and Reshare: up to 3 sarees all named; 4 or more list the first two products with summed quantities and "+ N more"; `*bold*` labels; tracking link when the courier has one; missing details left out. The payment reminder still lists every name. Built 2026-12-23, checked with dummy orders, not on the phone.

## Archived orders
Only cancelled orders can be archived, by hand, from the order page (phone and laptop); Unarchive is there too. Archived orders are listed only under the Archived filter; customer history and reports are unchanged. `orders.archivedAt`, database 14 (migration 13 to 14 adds the column, nothing is archived by it). Built 2026-12-23, checked on the emulator and a local test page, not on the phone. The phone is on database 13: back up before installing this build, and a 13 build cannot open the data afterwards.

## Smart Paste (customer details)
`domain/CustomerPaste` reads labelled, partly labelled, unlabelled and reordered messages (English and Marathi labels), offline, for phone and laptop. Rules that must stay: only empty fields are filled; a detail is filled only when the text says it, offered as a button when it probably does, and otherwise stays in the address; no state, district, taluka or PIN is invented; nothing saves without Save. No PIN lookup data yet. Built 2026-12-23, checked with made-up messages on the emulator and a local test page, not on the phone.

## Saree Inbox
Supplier shares collect into drafts, are marked Ready on the phone and added to the catalogue from the laptop. Read `docs/SAREE_INBOX_PLAN.md` before changing it. Rules that must stay: all inbox writes go through `InboxService`; one photo file has one owner (never share a path between a draft and a saree); wholesale price and wholesaler are never guessed; a margin with nothing saved shows the chosen wholesaler's default (0 stays 0, blank stays blank, a saved or typed one is never replaced); supplier text is data, not instructions; any schema change bumps `BackupManager.DB_VERSION` too. A share no longer opens New saree directly: it is saved, then a chooser asks. Installed on Saayu's phone on 2026-12-22 (data verified unchanged, database 12); not yet tried with a share straight from WhatsApp.

## Shipping Inbox
Courier label photos become parcels; the docket is read on the phone (ML Kit, bundled, offline), matched to orders that are ready to ship, and confirmed by hand. Separate from the Saree Inbox. Read `docs/SHIPPING_INBOX_PLAN.md` before changing it. All writes go through `ShippingService`; a photo file has one owner (`files/parcels`); database 13. A share with photos now first asks parcel labels or sarees. Laptop: `web/ShippingApi.kt`, `assets/web/shipping.js`. Built 2026-12-23 on branch `claude/frosty-blackburn-24bbbc`, checked with made-up labels on an emulator and a local test page; not merged, no real labels, no real WhatsApp share, not tried over the real HTTPS laptop view. On the phone since 2026-12-23 16:09 (`phone` build from this branch; data verified unchanged, database 13; app and data from before in `~/SaayuBackups/preupgrade-2026-12-23-d/`). Docket reading was reworked later that day (rules in the plan doc, "Read number from this view", "Reshare tracking"), checked on the emulator and a local test page, on the phone since 2026-12-23 16:36 (database unchanged; not yet tried on real labels). Order Details (phone and laptop) can also add a label photo to a shipped or delivered order and remove it (rules in the plan doc, 2026-12-23; on the phone since 2026-12-23 16:58; read from the view, tappable numbers and the compact Shipment card since 17:19; not yet tried there on real labels). The Shipping Inbox row on Orders hides on scroll (on the phone since 2026-12-23 17:33). Until it is merged, do not install a build from `main`: it is database 12 and cannot open the phone's data.

## Left out on purpose (not built)
- Payment screenshot attach, "Edit format" for the wholesaler message, Track parcel link, Refund customer.
- Fabric placeholder in the customer message template, a 7-day backup reminder, photo thumbnails next to colors on New order and saree detail.
- Several addresses and tags per customer, "message past customers" banner, "ask to delete original photo".
- Clean-up uses the saree's added date as the "sold out" date, because sarees do not store when they were marked sold out.

- Delayed-order alerts: `DelayedOrderWorker` (WorkManager, every 6 hours and on app start) notifies once per order when it passes its expected date. Tapping opens the order. Notification permission is asked once on first launch. Rule is in `DelayAlerts`.

## Next
1. Run the manual acceptance list in `docs/SAREE_INBOX_PLAN.md`, after a backup. Then test everything on the phone and fix what breaks. Not yet tried by hand: color detection accuracy on real photos, a full backup then restore from the history, contact import with several numbers, the wholesaler chat opening with a photo, delete customer, the delayed alert (the worker has not run on a device), and the keyboard on every form.

WhatsApp cannot send automatically: open it with a share intent or wa.me link with the message filled in.

## Working notes
- Commit in small steps. Do not push unless asked. Pushing needs a GitHub token entered in a terminal; the session has no GitHub login.
- No backup needed before an ordinary `install -r`; ask about one only when data is at risk (schema or migration, backup/restore changes, code that deletes or rewrites data, uninstall).
- Run tests and build before committing. The repo has no `gradlew`; use the cached Gradle 8.9 (`~/.gradle/wrapper/dists/gradle-8.9-bin/*/gradle-8.9/bin/gradle`) with JDK 21 (`JAVA_HOME` set to Temurin 21).
- If the phone shows "no devices", reconnect it (wireless debugging drops) and retry.
- Install on the phone with `adb install -r app/build/outputs/apk/phone/app-phone.apk` (`assemblePhone`: the debug app, same id and key, with only arm64-v8a libraries; 94 MB against 140 MB). Do not add `abiFilters` anywhere else: emulator, demo and debug builds and a Play Store bundle keep every processor type.
