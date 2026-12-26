# Two-step share, logo overlay, speed, wholesaler disable: plan for review

**Status 2026-12-25:** phases 1 (two-step share) and 2 (logo) are built, reviewed and checked on an emulator and a local test page; not installed on a phone, not committed. Speed phase 1 (baseline) is measured on the phone, see section 4. No speed fix has been made. Wholesaler enable/disable: deferred.

2026-12-25. **Design and plan only. No app code, data, install, commit or push until approved.**
Board: `docs/mockups/share_two_step_board.html`. Light theme only. Demo data only; no real messages.

## 1. Share sheet: two steps again

**Cause.** Not a bug. The composer plan's decision D1 ("One sheet… No Next step", `SHARE_COMPOSER_PLAN.md`) put media and message on one sheet, with a 300dp photo grid inside a scrolling column. This request replaces D1.

**Plan** (board sections 1 to 4):
- Step 1: full-height media grid, count, All / None, **Next**. Step 2: preview, recipient, labels, logo, editable message, Copy / Share.
- Back keeps ticks, typed words and logo settings. The unsent-words question stays on both steps.
- One-step: order cards, single photo, all text-only messages. No empty media step.
- Laptop: the same two steps. Picking colors before Download is **new** on the laptop.
- Unchanged: `ComposeText`, `ShareCheck`, `Draft`, `ComposeService`, price defaults, privacy, remembered ticks.

**Touches:** `ComposerDialog`, `ComposerState` (step), `SareeComposer`, `ColorPhotoGrid`, `composer.js`, `sarees.js`, `app.css`.

## 2. Logo overlay (optional, off by default)

**Scope:** every shared or downloaded image: saree cards, single and multi photos, customer and wholesaler order cards (separate and group), order-photo zip, parcel photo, invoice. Text-only flows unchanged. Video is a separate question.

- **All photos / Selected photos**, "Logo on 3 of 5 photos". This never changes which photos are shared.
- Size slider with %, directly under the preview. Drag or nine places. A single photo can have its own place and size.
- Backgrounds: Transparent, White, Deep Burgundy. Full logo or peacock. Tight plate: empty margins trimmed on overlay copies only, even space of 5% of the logo width.
- Originals and `design/brand/` are never changed. Logo drawn on temporary copies by one phone renderer (the laptop asks the phone). No database change.

| Flag for review | Proposal |
|---|---|
| A. Group card tiles are small | Peacock by default on tiles |
| B. Parcel label could be covered | Strip below the photo by default |
| C. Invoice amounts could be covered | Header position only |
| D. Gold full logo is "reference only" today | Needed only if you want gold-on-burgundy wording |
| E. Wholesaler checks color from the photo | Included, off by default |

**Recommended look:** White plate with the full colour logo; under about 24% width, White plate with the colour peacock. Alternative: burgundy gold logo, with the burgundy peacock when small (board sections 9 and 10).

**Touches:** new `LogoStamp` renderer, `LabelCards`, `GroupCard`, `InvoiceRenderer`, composer UI, `SettingsStore`, `SareesApi`, `OrdersApi`, `ShippingApi`, laptop JS.

## 3. Wholesaler Enable / Disable

**The existing flag cannot be reused:** `isArchived` means *removed*. New column `wholesaler.isDisabled` (default 0): database 15 → 16 with a migration, `BackupManager.DB_VERSION` 16, exported schema, backup first. A 15 build cannot then open the data.

**Rules** (board sections 7 and 8, approved by you for orders):
- Hidden from Catalogue, search, filters, counts, new order, cart add and sharing, on phone and laptop. Refused again when saving.
- Every existing order stays in its usual list and fully workable, including sending an unsent one (with a warning). "Wholesaler disabled" badge. Money, balances, tracking, refunds and history unchanged.
- Cart items stay, marked, and block checkout. No new sarees or imports for them; inbox drafts wait.
- Enabling restores everything; nothing was rewritten.
- One shared "listed sarees" query, not a filter per screen. Order, money and backup code keep reading all sarees.

## 4. Speed

### What was measured
Emulator on this Mac, demo app, 419 made-up sarees. The Mac was busy, so scroll figures swing up to 2× for the same build.

| | Debuggable (what phones get) | Non-debuggable trial | With code shrinking |
|---|---|---|---|
| App start (typical) | 0.75 to 1.0 s (first 3.9 s) | 0.3 to 0.45 s | about 0.4 s |
| Memory after scrolling | 170 to 185 MB | 124 MB | 100 MB |
| APK (all processors) | 141 MB | 124 MB | 74 MB |
| Scroll, typical frame (smooth ≤ 16 ms) | 34 to 85 ms | 34 to 200 ms | 34 to 57 ms |

- **Lag reproduced**, but the emulator **cannot say which change fixes scrolling**. A smaller-thumbnail trial showed no reliable gain.
- **Not measured:** real phone, tab and screen loading, search, share-card creation, video thumbnails, anything on the laptop.
- The Catalogue list code barely changed recently, so a code regression is not shown.

### Likely causes, from reading the code (unproven until measured)
| Rank | Where | Finding |
|---|---|---|
| 1 | Phone build | The phone APK is a debug build: Compose runs much slower in it |
| 2 | Thumbnails | Decoded far larger than shown (88dp rows), 24 MB cache, a blank frame even on a cache hit, no saved thumbnails on the phone |
| 3 | Orders, Customers, Home | List building runs on the UI thread and rescans whole tables per row |
| 4 | Share preview | Cards are rebuilt from full photos on changes |
| 5 | Inbox, Shipping, money pages | Plain scrolling columns, not lazy lists |
| 6 | Laptop server | New HTTPS connection for every file and thumbnail; page scripts sent again on every load; no compression |
| 7 | Laptop Catalogue | The whole list is rebuilt on each keystroke |

### Phone IO and laptop network are separate measurements
- Phone: database read, file read, thumbnail decode, cache hit, UI frame.
- Laptop: TLS handshake, API time on the phone, transfer over Wi-Fi, browser drawing.
All data stays on the phone; HTTPS stays; no cloud; original photos keep their quality.

### Targets (real phone; 400 sarees × 3 photos, 500 orders, 200 customers)
| Action | Cold | Warm |
|---|---|---|
| App usable after launch | ≤ 1.2 s | ≤ 0.5 s |
| Screen or tab shows content | ≤ 500 ms | ≤ 250 ms |
| Visible thumbnails filled | ≤ 500 ms | ≤ 100 ms |
| Catalogue scroll | < 10% late frames | < 5% late frames |
| Search or filter update | | ≤ 150 ms |
| Share preview, 8 photos | ≤ 1.5 s | ≤ 0.5 s |
| Laptop Catalogue over LAN | ≤ 2 s | ≤ 0.8 s |

Targets are proposals, to be confirmed against the real-phone baseline.

### Speed phases
1. **Baseline** on a real phone and laptop, three runs each, median. No app change.
2. Non-debuggable phone build (trade-off: data can no longer be read over `adb run-as` for checks; same signing key, so it installs over the app).
3. Thumbnails: size to the view, saved thumbnail files, immediate cache hits.
4. Move list building off the UI thread.
5. Laptop: keep connections open, cache with version tags, compress.
6. Share preview reuse; lazy lists where measured slow.
One change at a time, re-measured, kept only if it helps.

### Real-phone baseline, 2026-12-25
CPH2401, Android 14, on battery, the usual debuggable build as the demo app. Made-up data: 419 sarees, 1326 photos (about 440 KB each), 207 customers, 510 orders. Medians of 5 to 7 runs. Screen times run from the first frame after a tap to the last one, so they include animations.

| Action | First time | Again |
|---|---|---|
| App start, to first frame (two rounds) | 778 and 730 ms (cold) | 85 and 87 ms (warm) |
| Catalogue tab | 1352 ms | 851 ms |
| Orders tab | 1739 ms | 851 ms |
| Customers tab | 1106 ms | 831 ms |
| Saree page | 891 ms | 851 ms |
| Share sheet, 3 photos | 700 ms | |
| Next to message | 627 ms | |
| Order cards, 2 sarees: build / rebuild with logo | 981 / 414 ms | |

Late frames while scrolling, three passes, two rounds: list 53, 34, 17% and 49, 40, 20%; grid 23, 17, 11% and 38, 20, 10%. Memory after scrolling 346 to 387 MB.

**Non-debuggable trial on the same phone and data** (one round): a small gain only.

| Action | Debuggable | Non-debuggable |
|---|---|---|
| Cold / warm start | 778 and 730 / 85 and 87 ms | 737 / 83 ms |
| First open: Catalogue, Orders, Customers | 1352, 1739, 1106 ms | 1147, 1219, 968 ms |
| Open again (all three) | 831 to 851 ms | 831 to 839 ms |
| Share sheet, Next, order cards, with logo | 700, 627, 981, 414 ms | 668, 595, 930, 387 ms |
| Late frames, list, three passes | 53, 34, 17 and 49, 40, 20% | 42, 28, 12% |
| Late frames, grid | 23, 17, 11 and 38, 20, 10% | 24, 15, 10% |
| Memory after scrolling | 346 to 387 MB | 397 to 405 MB |

**Laptop view** (debuggable build; a script on the Mac over Wi-Fi, signed in by QR; no browser drawing): new TLS connection 66 ms; page files 19 requests, 969 KB, 481 ms; `/api/home` 304 ms, `/api/sarees` 159 KB 509 ms, `/api/orders` 191 KB 500 ms, `/api/customers` 345 ms; 48 catalogue pictures 0.92 s (160 px) and 1.04 s (420 px), one picture about 90 to 100 ms. Every reply is `Connection: close`, nothing is compressed, page files have no ETag; pictures are cached.

Not measured: search, share with 8 photos, the time the logo adds to each shared photo, drawing in a laptop browser. The phone's screen recorder crashes, so screen times come from `gfxinfo framestats`.

Seen in the code: `AppNav` sets no screen transition, so the default 700 ms fade applies to every tab and page.

Order of fixes suggested by these numbers: screen transition; laptop keep-alive, caching and compression; first-open list work and thumbnails; non-debuggable build last.

### Fix 1: screen fade, 2026-12-25
`AppNav` now fades screens in 150 ms (was the default 700 ms). Same phone, data and debug demo build:

| Screen | First time, before and after | Again, before and after |
|---|---|---|
| Catalogue | 1352 to 1201 ms | 851 to 600 ms |
| Orders | 1739 to 1146 ms | 851 to 575 ms |
| Customers | 1106 to 907 ms | 831 to 508 ms |
| Saree page | 891 to 669 ms | 851 to 496 ms |

Still above the 250 ms target for opening again. The times run to the last frame drawn, so they may include the tapped button's own animation; not checked. Installed on the demo app only.

### Thumbnails: how much of the lag is pictures, 2026-12-25
Demo app on the phone, same made-up data: the current build against a throwaway build that draws flat colour instead of pictures. Four rounds each, alternated; medians.

| Measure | With pictures | No pictures |
|---|---|---|
| Catalogue first open / again | 1340 / 562 ms | 1110 / 578 ms |
| Late frames, list, passes 1, 2, 3 | 49, 34, 18% | 43, 28, 14% |
| Late frames, grid, passes 1, 2, 3 | 47, 33, 20% | 50, 23, 15% |
| Frames drawn, pass 2, list / grid | 434 / 382 | 554 / 584 |
| Memory after scrolling, list / grid | 311 / 365 MB | 174 / 173 MB |

On opening, the 4 visible pictures were decoded within about 0.11 s of each other (about 90 ms each).

**Decision:** removing pictures entirely gains 17% on first open and at most 6 points on first-pass late frames, under the keep rule (20% or 10 points). No thumbnail change was made. Pictures do cost memory and some smoothness on repeat scrolling. Most late frames remain with no pictures, so the next thing to examine is the work of drawing each card.

### Cause of the stutter and the fixes, 2026-12-25
Same phone and made-up data, medians of 3 to 4 alternated rounds, share of late frames while scrolling (first pass / second pass):

| Build | List | Grid |
|---|---|---|
| Debuggable, as installed until now | 50 / 29% | 30 / 17% |
| Not debuggable | 1 / 1% | 2 / 1% |
| Debuggable, no card text | 30 / 10% | 17 / 8% |
| Debuggable, no pictures | 47 / 25% | 33 / 16% |
| Debuggable, empty card boxes | 4 / 2% | 4 / 3% |

The debuggable flag is the main cause. Plain cards without borders or clipping, fixed date and price strings, and no hiding header stayed close to the normal debug build. Minified (R8) builds were not timed; the runs were stopped there.

Changed (not committed, not on the real app): the `phone` build is no longer debuggable; a picture already in memory shows in the first frame; Catalogue list rows decode only the pixels they show (264x352 instead of 480x640 on this phone); at most 4 decodes run at once; the Catalogue is not rebuilt when the header hides with no filter on. Card text was left as it is: with a non-debuggable build, removing it changed nothing measurable. The picture changes were not timed.

## 5. Order of work and tests

1. Two-step share, with the speed baseline alongside.
2. Logo overlay.
3. Speed fixes, ranked by the baseline.
4. Wholesaler disable (its own commit, backup and approval because of the migration).

Each ends with unit tests, a phone and demo build, and a commit only when asked. Installs only on approval.

| Area | Checks |
|---|---|
| Share | Back keeps ticks, typing and logo; each entry point; 320dp with large text and keyboard; videos apart from photos; privacy tests unchanged |
| Logo | Pixel tests for place, size, selected photos, no clipping, originals byte-identical; each image path; phone and laptop output match |
| Speed | Same data and script before and after; photos byte-identical; filters, selection and scroll position kept |
| Wholesaler | Migration test; hidden everywhere listed; orders and money totals identical before and after disable and enable |

**Can run together:** unit tests, laptop browser checks on made-up data, code reading.
**One at a time:** builds, emulator or phone UI tests, and especially timings (other load distorts them).

## 6. Needed from you
1. Approve the two-step share and logo board, with flags A to E and the recommended look.
2. May I take the speed baseline on the connected phone, in the **demo app only**, with made-up data? It installs trial demo builds there.
