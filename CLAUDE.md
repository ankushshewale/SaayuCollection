# Saayu's Collection: notes for Claude Code

Personal Android app for one user (Saayu) on one phone (Android 14, minSdk 33). Not for Google Play. English-only UI. Resells sarees from wholesalers (first: Mauli Textiles). Owner: Tejas.

## Stack and decisions
- Kotlin, Jetpack Compose (Material 3), Room (local only, no cloud), Navigation Compose, manual DI (`AppContainer` in `SaayuApp.kt`), no login or app lock.
- Package `com.saayu.collection`. Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, run Gradle with JDK 21.
- Selling price = wholesale price + per-saree margin (rupees). Money is whole rupees (Int).
- Multiple wholesalers; `SettingsStore.currentWholesalerId` 0 means "All wholesalers".
- Backup is manual (one file to Drive or phone storage), planned for milestone 3.

## Designs (source of truth for the UI)
`design/screens_latest/*.png` (32 screens) and `design/source/*.dc.html`. Plum `#7A1F4B` primary, cream background. Match these when building screens.

## Done (milestone 1, part 1)
Entities for all 8 tables, DAOs for wholesaler and saree, WhatsApp message parser with unit tests (Mauli Textiles format: "Product code : VK4498", "New price 799 /-", "free shipping", "Ready stocks"), onboarding, wholesaler switcher, list and edit, terms, Home, Sarees list, paste message, add, edit, delete saree.

## Next (in this order)
1. Photos: Android photo picker (multi select), copy into app folder, compress to about 1280 px JPEG 80%, show on saree cards and detail, multiple photos per saree.
2. Colors: AndroidX Palette dominant colors mapped to about 30 saree color names, shown as chips to confirm; manual add.
3. Saree detail actions: Share to WhatsApp Status without price, copy customer message (editable template with placeholders {name} {code} {price} {terms}).
4. Milestone 2: customers, New order, "send to wholesaler" WhatsApp message (blocked until the customer has paid in full), Orders list and Order detail with states (unpaid, part paid, in transit, delayed, issue, cancelled), record payment, ship update (courier and tracking number required).
5. Milestone 3: customers screens, pay wholesaler ledger, storage clean-up, backup and restore.

WhatsApp cannot send automatically: open it with a share intent or wa.me link with the message filled in.

## Working notes
- Commit in small steps. Do not push unless asked (the owner pushes).
- Run `./gradlew test` and build before committing; the first part was written without compiling, so fix any build errors first.
