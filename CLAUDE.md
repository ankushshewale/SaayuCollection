# Saayu's Collection: notes for Claude Code

Personal Android app for one user (Saayu) on one phone (Android 14, minSdk 33). Not for Google Play. English-only UI. Resells sarees from wholesalers (first: Mauli Textiles). Owner: Tejas.

## Stack and decisions
- Kotlin, Jetpack Compose (Material 3), Room (local only, no cloud), Navigation Compose, manual DI (`AppContainer` in `SaayuApp.kt`), no login or app lock.
- Package `com.saayu.collection`. Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, run Gradle with JDK 21.
- Selling price = wholesale price + per-saree margin (rupees). Money is whole rupees (Int).
- Multiple wholesalers; `SettingsStore.currentWholesalerId` 0 means "All wholesalers".
- Backup is manual (one zip to Drive or phone storage), built. A Backup & restore page lists the last 5 backups (date, size, counts of sarees, photos, wholesalers, customers, orders, payments) kept in SettingsStore, not the database.

## Designs (source of truth for the UI)
`design/screens_latest/*.png` (32 screens) and `design/source/*.dc.html`. Plum `#7A1F4B` primary, cream background. Match these when building screens.

## Done
All of the steps below are built, compile, and pass `./gradlew test`. They have been installed on the phone but not yet tested by hand, so expect bugs.
- Milestone 1: entities for all 8 tables, WhatsApp message parser (Mauli Textiles format), onboarding, wholesaler switcher, list and edit, terms, Home, Sarees list, paste message, add, edit, delete saree.
- Photos: Android photo picker (multi select), copied into `files/photos`, scaled to 1280 px, JPEG 80%. Paths in the database are relative to the files folder. Cover photo on cards, swipeable pager on detail.
- Colors: AndroidX Palette dominant colors mapped to 32 names (`SareeColors`, nearest in Lab). Top 2 of the first photo start chosen, the rest are suggestions, "Other" adds manually.
- Saree detail: Share to WhatsApp Status without price (FileProvider), copy customer message. Template is per wholesaler (`MessageTemplate`) with {name} {code} {price} {colors} {terms}.
- Milestone 2: New order (customer and saree pickers, color, price, received now), Orders list with filters, Order detail with timeline, Record payment, Send to wholesaler (blocked until paid in full), Shipping (courier and tracking required), mark delivered, report and resolve an issue, cancel. Order state is derived, see `OrderRules`.
- Milestone 3: Customers tab (list, detail, edit), Pay wholesaler (owed per sent order, OUT payments, history), "Wholesalers & storage" screen (gear icon on Home) with sold-out photo clean-up, backup to one zip, restore.
- Database is version 4 (migration 3 to 4 adds `photoPath` to `saree_color`, so each color can belong to a photo). Migration 1 to 2 adds `expectedAt` and `issueNote` to `orders`. Migration 2 to 3 adds `app_text` (terms and the customer message template are global, the same for all wholesalers; the old per-wholesaler `termsText` and `message_template` are unused). Any schema change needs a new migration (the phone holds real data).

## Left out on purpose (not built)
- Payment screenshot attach, "Edit format" for the wholesaler message, Track parcel link, Refund customer.
- Add Terms on/off switch and Fabric placeholder in the customer message template (delete {terms} from the template instead).
- Several addresses and tags per customer, "message past customers" banner, "ask to delete original photo".
- Clean-up uses the saree's added date as the "sold out" date, because sarees do not store when they were marked sold out.

- Delayed-order alerts: `DelayedOrderWorker` (WorkManager, every 6 hours and on app start) notifies once per order when it passes its expected date. Tapping opens the order. Notification permission is asked once on first launch. Rule is in `DelayAlerts`.

## Next
1. Test everything on the phone (photos, share to Status, a full order from unpaid to delivered, delayed alert, backup then restore) and fix what breaks. Restore has only been checked through unit tests of the zip code, and the alert worker has not run on a device yet.

WhatsApp cannot send automatically: open it with a share intent or wa.me link with the message filled in.

## Working notes
- Commit in small steps. Do not push unless asked (the owner pushes).
- Run tests and build before committing. The repo has no `gradlew`; use the cached Gradle 8.9 (`~/.gradle/wrapper/dists/gradle-8.9-bin/*/gradle-8.9/bin/gradle`) with JDK 21 (`JAVA_HOME` set to Temurin 21).
- Install on the phone with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
