# Share and message composer: implementation plan

Status 2026-12-24: **design and plan for review. Nothing is implemented.** No app code, build, install, commit or push until the owner approves this plan.

Design board (demo data, sends nothing): `docs/mockups/share_composer_board.html`. Where the board and this file differ, this file wins for rules and the board for layout.

> **Scope change (owner, 2026-12-24):** this release is light only on phone and laptop. Dark-mode work and testing are out of scope; the theme code, resources and saved choices are kept (`Appearance.LIGHT_ONLY`, `LIGHT_ONLY` in `theme.js`, resources parked in `app/src/main/res-dark/`).

## 1. Approved decisions

| # | Decision |
|---|---|
| D1 | One sheet for recipient, photos, image labels, message fields, live previews and editing. No "Next" step, no second confirmation. |
| D2 | Copy / Copy + terms / Terms only open the composer, preset to that choice. |
| D3 | Saree Details copy, tracking/docket copy, Track and the customer page's empty WhatsApp chat stay one tap. |
| D4 | Customer saree share: selling price, terms and color list start **off**, selectable. |
| D5 | The default template follows the price tick. A custom template decides its own price output; the preview shows the real text. Typed text is never changed silently. |
| D6 | Full-screen photo → To customer: selling price starts **off** (product sharing; not invoices or payment messages). |
| D7 | Customer/Status never get wholesale cost, margin or supplier data; wholesaler never gets selling price. Excluded from structured fields; clear cases are blocked before Copy/Share; doubtful ones warn; a matching amount alone does nothing; the fix is shown. |
| D8 | Phone-only places G1–G5 stay phone only. |
| D9 | Image-label and message ticks are remembered separately for Status, customer and wholesaler, with safe first-use defaults. |
| D10 | Closing with an unsent typed edit asks **Keep editing** / **Discard**. No persistent draft. |
| D11 | **Price default, final (Option A).** **On:** Message for customer, the price inquiry reply (P5/L3), and order Details + terms (P7/L5). **Off:** ordinary catalogue/customer product sharing (P1, P2) and full-screen product photo → To customer (P3). Status (P1, P2, P4, L1, L4) never carries a price and has no price tick. All price ticks stay selectable where they exist; a custom template still decides its own price (D5). |

Two consequences to know:
- **D4 changes today's text.** Share to customer lists "Available colors" today; it will start off. Each card still prints its color.

## 2. Unchanged data and feature rules
- Selling price = wholesale + margin; whole rupees. No schema change, no migration, `DB_VERSION` untouched. Local only; no network calls added.
- Nothing is sent by itself. WhatsApp is opened by intent or wa.me; the person presses Send.
- Videos go apart from photos. "Did you post it?" after Status shares (phone) and after laptop download/copy caption. "I sent it", "Save and mark shipped", Attach order cards, color 2/3 column grid and full-screen color viewer all stay.
- Group card: wholesaler only, 2+ lines, **at most 4 lines a card**, delivery on every card, whole photos, numbers matching the message, "N items · Card p of n".
- Show the saree: ordered color's photo, else main photo labelled "Main photo: none for this color", else placeholder.
- Card drawing, templates and terms editors, payments, refunds and Customer advance are not part of this work.

## 3. Entry-point mapping

Paths are under `app/src/main/java/com/saayu/collection/` (phone) and `app/src/main/assets/web/` (laptop). "Kind" names a composer definition (section 4).

### Phone

| ID | Screen → button | Today (code) | To | Kind | Images | Stage |
|---|---|---|---|---|---|---|
| P1 | Catalogue row/card → Share | `ui/sarees/ShareSheet.kt` | Status, customer, wholesaler | product | label cards / videos | 5 |
| P2 | Saree page → Share | same | same | product | same | 5 |
| P3 | Full-screen photo → Share menu | `ui/sarees/SareeScreens.kt` (`photoDetails`) | customer, wholesaler | photo | one photo, labels off by default | 5 |
| P4 | Catalogue selection → Share N to Status | `SareeScreens.kt` (`shareToStatus`) | Status | statusMany | original photos | 6 |
| P5 | Saree page → Copy / Copy + terms / Terms only | `SareeScreens.kt` "Message for customer" | customer | priceReply | none | 5 |
| P6 | Order → Send order cards to customer | `ui/orders/OrderScreens.kt`, `OrderCardsSheet.kt` | customer | orderCards | label cards | 6 |
| P7 | Order → Send details + terms | same + `OrderViewModels.messageWithTerms` | customer | orderDetails | none | 4 |
| P8 | Order → wholesaler Order cards | same | wholesaler | wholesalerReminder | cards, separate/group | 6 |
| P9 | Order → wholesaler Details | same | wholesaler | wholesalerReminder | none | 4 |
| P10 | Send to wholesaler page | `ui/orders/OrderFlowScreens.kt` | wholesaler | wholesalerOrder | cards, attach, separate/group | 6 |
| P11 | Send payment reminder | `OrderScreens.kt` | customer | paymentReminder | none | 4 |
| P12 | Send claim | `OrderScreens.kt` | wholesaler | claim | none | 4 |
| P13 | Cancelled → Tell customer | `OrderScreens.kt`, `ui/money/OrderMoney.kt` | customer | cancelCustomer | none | 4 |
| P14 | Cancelled → Tell wholesaler | same | wholesaler | cancelWholesaler | none | 4 |
| P15 | Shipping details → Tell the customer | `OrderFlowScreens.kt` (`ShippingScreen`) | customer | shipped | none | 6 |
| P16 | Shipment card → Reshare tracking | `ui/shipping/ShipmentCard.kt` | customer | shipped | optional parcel photo | 4 |
| P17 | Invoice → Send invoice | `ui/orders/InvoiceScreen.kt` | customer | invoiceCaption | invoice image/PDF | 6 |
| P18 | Saree page → Details copy icon | `ui/sarees/SareeDetailSections.kt` | — | one tap, privacy check | — | 5 |
| P19 | Copy tracking/docket, Track | `ShipmentCard.kt`, `ShippingInboxScreen.kt`, `OrderScreens.kt` | — | one tap, unchanged | — | — |
| P20 | Customer page → WhatsApp | `ui/customers/CustomerScreens.kt` | customer | unchanged (empty chat) | — | — |

### Laptop

| ID | Screen → button | Today | Kind | Files | Stage |
|---|---|---|---|---|---|
| L1 | Saree page → Share to Status panel | `sarees.js` | product (Status only) | original photos or videos, downloaded | 7 |
| L2 | Saree page → Details copy icon | `sarees.js` | one tap, privacy check | — | 7 |
| L3 | Saree page → Copy message / terms / message + terms | `sarees.js` | priceReply | — | 7 |
| L4 | Catalogue selection → Download N for Status | `sarees.js`, `/api/status-zip` | statusMany | zip | 7 |
| L5 | Order → Send details + terms | `orders.js` (`messageDialog`) | orderDetails (gains P7's ticks) | — | 7 |
| L6 | Order → Send to wholesaler | `orders.js` (`sendDialog`) | wholesalerOrder | photos zip | 7 |
| L7 | Payment reminder | `orders.js` | paymentReminder | — | 7 |
| L8 | Claim | `orders.js` | claim | — | 7 |
| L9 | Tell customer | `money.js` | cancelCustomer | — | 7 |
| L10 | Tell wholesaler | `money.js` | cancelWholesaler | — | 7 |
| L11 | After Add shipping details | `orders.js` + `/shipped-message` | shipped | — | 7 |
| L12 | Reshare tracking | `shipping.js` (`reshareDialog`) | shipped | parcel photo download | 7 |
| L13 | Copy tracking/docket, Track | `orders.js`, `shipping.js` | one tap, unchanged | — | — |

### Phone only (D8, not built)
G1 saree share to customer/wholesaler and full-screen share; G2 customer order cards; G3 wholesaler reminder (the API field `wholesalerReminder` stays unused); G4 invoice; G5 customer WhatsApp.

No share or message composer exists in Cart, Checkout, Money pending, Wholesaler account, Pay wholesaler, Shipping Inbox review, or laptop Customers/Wholesalers. Incoming shares are not part of this.

## 4. Shared architecture

One source of text for both devices; the laptop asks the phone, so rules are not rewritten in JavaScript.

```
domain/share/            pure Kotlin, unit tested
  ComposeKind            the kinds in section 3
  Audience               STATUS, CUSTOMER, WHOLESALER
  ComposeFields          tick definitions: key, label, default, disabled reason
  ComposeText            (data, ticks) -> message; wraps CustomerMessage, OrderRules, Money, Invoice
  ShareCheck             (text, label strings, audience, sensitive values) -> blocks, warnings
  DraftState             generated, edited, base, sent; stale and unsent rules
data/ComposeService      loads what a kind needs from the database (used by phone and web)
data/SettingsStore       remembered ticks
ui/share/                ComposerSheet (sheet host), ComposerBody (also embedded in P10, P15),
                         ComposerViewModel, ImagePreviewStrip, FindingsPanel, DiscardDialog
web/ComposeApi.kt        behind the session, like every data route
assets/web/composer.js   one dialog used by L1, L3–L12
```

- A **composer definition** per kind says which sections exist (recipient, photos, images, image ticks, message ticks, actions). Screens pass only ids and the kind. The section order never changes: recipient → photos and layout → image preview → image ticks → message (preview/edit) → message ticks → actions. Laptop: images left, message right; one column when there are no images. Delivery ticks fold into one "Delivery details: n of 7" row.
- `ComposeText` must reproduce today's strings **byte for byte** with default ticks, except the D4 and D6 changes.
- **Templates:** default template with price off writes "Hi! {name} ({code}) is available." A template is "custom" when it differs from `CustomerMessage.DEFAULT_TEMPLATE` after `normalize`; then the price tick is disabled with "your template decides". The color-list tick is disabled the same way if the template has `{colors}`. The details tick empties `{details}`. Terms stay a separate tick.
- **Previews:** draw with the same functions that make the shared files (`buildLabelCards`, `buildGroupCards`), so preview and file cannot differ. Today each build **empties `cacheDir/label_cards`**, so previews must not use that folder: add a render-to-bitmap path (or a separate preview folder), downscaled, off the main thread, cancelling stale renders. Share builds the final files once, after checks pass. Check memory with 9+ photos.
- **Edit state:** held in the ViewModel, one per audience/variant. After a manual edit a tick or color change keeps the words and shows "Your selections changed": Keep my edit / Use new message (with Undo) / See new message. This also fixes today's Send to wholesaler page, where a delivery tick replaces typed text (`remember(generated, myMobile)`).
- **Unsent (D10):** an edit is unsent until that exact text is copied or shared. ×, outside tap, swipe down, system Back, bottom-tab or other navigation away, and on the laptop Esc, close and route change all ask Keep editing / Discard. Tab close/reload uses the browser's own prompt. The sheet must veto dismissal before it hides; try `sheetState`'s `confirmValueChange` and back handling against the project's Material 3 version first (stage 4 spike). Process death loses the edit (accepted: no drafts). A laptop live refresh must not redraw an open composer's text.
- **Laptop API:** `POST /api/compose` (kind, ids, ticks) returns fields, text, findings and file links; `POST /api/compose/check` (edited text) returns findings. The buttons are disabled while a check is pending, and the copy itself stays inside the click so Safari allows it.
- **Laptop captions.txt:** `/api/status-zip` keeps the file, built by `ComposeText` with remembered Status ticks and checked; a blocked caption is replaced by a line naming the saree and why. Edited text is taken with Copy caption, not from the zip.

### Remembered ticks (D9)
Key = kind + audience; image ticks and message ticks stored apart (`share_img_<kind>_<audience>`, `share_msg_<kind>_<audience>`). The three wholesaler order kinds share one set, as today. Colors, photos and attach/parcel switches are not remembered; Separate/Group keeps `groupWholesalerCards`.

First use (seed image ticks once from today's `saree`, `order_customer`, `order_wholesaler` settings where they exist; new message ticks take the defaults below):

| Kind / audience | Image labels | Message ticks on | Off |
|---|---|---|---|
| product / Status | name, code, color | name, code, details | color list |
| product / customer | name, code, color | name, code, details | color list, price, terms |
| product / wholesaler | name, code, color | availability question | name, code, color list, price |
| photo / customer | none | name, code, color, details | price |
| photo / wholesaler | none | name, code, color, details, wholesale price | — |
| statusMany | (no labels) | name, code, details | color list |
| priceReply | — | price (D11), details | color list |
| orderDetails | — | price (D11), details, delivery except mobile, terms | ordered color and quantity |
| orderCards | as `ORDER_CUSTOMER` | confirmation note | item list, total, balance |
| wholesaler order kinds | as `ORDER_WHOLESALER` | your mobile, code, wholesale price, delivery | — |
| paymentReminder | — | saree names | total and received |
| claim / cancel / shipped / invoice | — | every part of today's message | — |

The laptop remembers in the browser (`localStorage`); phone and laptop do not sync ticks. Say if they should.

## 5. Privacy boundaries (D7)

**By design:** customer and Status definitions have no cost, margin or wholesaler field; wholesaler definitions have no selling price or margin field. Card labels come from the same definitions.

**Sensitive values** given to `ShareCheck`: every wholesaler's name and number (removed ones too), the items' wholesale prices, margins and selling prices, Saayu's and the customer's numbers. It checks the final text **and the strings printed on cards**, after every change and again at the moment of Copy/Share.

| Audience | Blocked (clear) | Warned (doubtful) | Ignored |
|---|---|---|---|
| Customer, Status | a saved wholesaler's full name (2+ words) as whole words; their number in any spacing/+91 form; labelled cost: "wholesale/cost price/purchase price/buying price/margin" followed by an amount | "wholesale", "supplier"; a distinctive part of a wholesaler's name; a one-word wholesaler name; another phone number; "rate/cost/paid" beside an amount equal to a cost or margin; a price in a Status caption | an amount that only equals a cost; "2 inch margin"; the app's own wording ("I will send it to the wholesaler") |
| Wholesaler | labelled "selling price / customer price / customer paid / margin" + amount | "profit"; a "price" line whose amount is a selling price and not a wholesale price | an amount that only equals a selling price |

- **Blocked:** Copy, Share/Send and caption copy are off. The panel quotes the line and says why, with **Remove this line**, **Edit**, and the source to fix (Edit saree → Details, terms, template). Removing a line is a manual edit. A blocked label offers to untick it or edit the saree. No override.
- **Warned:** buttons stay on.
- **P18/L2 Details copy** runs the same check: blocked copies nothing and says which line; warned copies and says so.
- **Never blocked:** saving a shipment, "I sent it", order or payment actions. On P15 with "Tell the customer" on and a blocked message, Save is off until the line is removed or the switch is turned off.
- **Limits, to state honestly:** text inside photos and videos is not read (parcel-photo warning stays); Marathi cost wording is not detected unless added to the lists; text selected and copied outside the composer is not checked.

## 6. Stages
Each stage ends with the unit tests and a build (cached Gradle 8.9, JDK 21), committed in small steps **only after build approval**. Nothing is installed on the phone without being asked.

0. **Baseline.** Confirm the Customer advance work has landed and start from it; the tree has uncommitted work, so agree the base first. Record today's messages as golden tests.
1. **Text:** `domain/share` definitions and `ComposeText`; goldens pass.
2. **Checks:** `ShareCheck` and `DraftState` with tests (section 7, A and B).
3. **Settings:** remembered ticks and one-time seeding, with tests.
4. **Phone composer, text kinds:** dismissal spike, then P7, P9, P11–P14, P16.
5. **Saree kinds:** P1–P3, P5, P18, videos, previews.
6. **Order and multi kinds:** P4, P6, P8, P10, P15, P17. Order image cards pass OC1–OC8.
7. **Laptop:** `ComposeApi`, `composer.js`, L1–L12; status-zip captions. L6 passes OC9.
8. **Acceptance** (section 7), then delete the replaced sheets and dialogs once nothing uses them, and update `CLAUDE.md`.

## 7. Acceptance checks

### A. Unit tests (JVM)
- Default ticks reproduce every golden message exactly; D4/D6 differences are the only ones.
- Price defaults (D11): priceReply and orderDetails start on; product/customer and photo/customer start off; no Status definition has a price field. Ticking price in one kind does not turn it on in another.
- Every built-in message of every kind, with demo data, produces **zero** blocks and warnings.
- Every blocked, warned and ignored example in section 5; spacing, +91, commas in amounts, mixed case.
- Every customer/Status definition contains no cost/margin/wholesaler field, and the reverse for wholesalers (test over all definitions).
- Price tick with default and custom templates; `{colors}` template.
- Draft rules: stale, keep, use new, undo, sent, unsent per audience.
- Ticks: separate per audience and kind; seeding once; unknown keys ignored.
- Group cards: 1, 2, 4, 5, 8, 9 lines give the right card count, never more than 4 on one.
- Web: compose routes refuse without a session; laptop text equals phone text for the same input.

### B. Interaction (emulator for phone, local test page for laptop)
- Each row P1–P18 and L1–L12 opens, previews, edits, copies; P19, P20, L13 behave as before; G1–G5 add nothing to the laptop.
- Previews match the shared files (compare the built JPEGs), in order, with the right count.
- Empty: no color, no video, no label, empty message: action off with a reason.
- Discard: ×, outside tap, swipe, Back, tab change, Esc; Keep editing returns to the typed text; no question after Copy/Share.
- Blocked panel: each fix works; buttons come back.
- **Keyboard:** field and cursor visible above keyboard and buttons on every kind, P10 and P15 included, at 360 dp and 320 dp with font scale 1.3 and 2.0, with long text; discard dialog and findings usable with the keyboard up.
- **Light only:** with the phone or browser in dark mode and "Dark" saved earlier, the app and laptop view stay light after a restart, and Settings shows no Appearance choice.
- **Narrow layouts:** 320 dp phone; laptop window at 760 px and below; no sideways scrolling; buttons stack when text is large.
- TalkBack/keyboard: ticks, numbered previews, blocked alert and dialogs are announced and reachable.

### C. Demo group testing and realistic copy/share (no customers)
- Use the **demo app** (`demo` build type, id ending `.demo`, sample data), which installs beside the real app; the real app's data is not touched. Laptop checks run against the demo app too.
- **Before any WhatsApp step:** every demo customer and wholesaler shares one number set in `DemoData.kt` (`DEMO_NUMBER`), and chats open directly on it. Confirm it is our own test phone, or change it. Never test with saved real customers.
- Make a WhatsApp group "Share test" (or use "Message yourself") with only our own numbers. Without a number-bound chat, pick only that chat.
- Check what WhatsApp really receives: 1 image with caption; 3 and 9 images in order with the copied text pasted; 6-line group card (2 cards); Status (posted to an audience of our own numbers only, or backed out before posting); video; parcel photo; invoice image and PDF; wa.me text from the laptop; line breaks and *bold* intact; clipboard equals the preview exactly.
- Run once with WhatsApp Business if installed, and once with no number saved.
- Sending in the test group is done by the person testing, never by the app or an agent.
- The emulator has no WhatsApp, so section C needs a real phone and is **not** covered by emulator results.

### D. Regression
- All existing tests pass. Posted log prompt, "I sent it", "Save and mark shipped", archive and money actions behave as before. No schema change; a backup made before opens after.

### E. Order Details image cards (P6, P8, P10, L6)

| Flow | Button | Images | Image labels | Message ticks (text only) | Stage |
|---|---|---|---|---|---|
| P6 | Share with customer → Send order cards to customer | one card per order line | name, code, color, selling price, quantity, delivery details | confirmation note, item list, total, balance | 6 |
| P8 | Share with wholesaler → Order cards (reminder) | separate, or group card (max 4) | name, code, color, wholesale price, quantity, delivery details | your mobile, code, wholesale price, delivery details | 6 |
| P10 | Send to wholesaler page (first send) | same as P8, with Attach order cards on/off | same as P8 | same as P8 | 6 |
| L6 | Laptop → Send to wholesaler | plain photo of each ordered color, downloaded | none (not on the laptop) | same as P8 | 7 |

All four: preview, ticks and the editable message are on the same sheet or page. The Details reminder (P9) is the text-only sibling of P8. Every order line is included; **there is no per-line photo picking** today and none is planned. What changes the images is labels, Separate/Group and Attach.

**A change from today on P8 and P10:** one set of delivery ticks now drives both the card and the message. They become two lists (image, message), seeded from the same saved choice, so they start alike.

| ID | Check | Flows | Type |
|---|---|---|---|
| OC1 | Every image label tick redraws the preview at once; the preview matches the built JPEG | P6, P8, P10 | emulator |
| OC2 | Message ticks change the text only; label ticks change the images only | P6, P8, P10 | unit + emulator |
| OC3 | Separate gives one card per line. Group at 2, 4, 5, 6, 9 lines gives 1, 1, 2, 2, 3 cards, never more than 4 on one, numbered as the message, delivery on each. One line offers no choice | P8, P10 | unit + emulator |
| OC4 | Customer cards have no group choice and never show a wholesale price; wholesaler cards never show the selling price | P6, P8, P10 | unit + emulator |
| OC5 | Attach off removes the preview and label ticks and keeps the message; on restores them | P10 | emulator |
| OC6 | Each line shows its ordered color; without a photo, the labelled main photo or placeholder | all four | unit + emulator |
| OC7 | Type in the message, then change a label: text kept, images update. Change a message tick: Keep my edit / Use new message. Close or leave: discard question | P6, P8, P10 | emulator |
| OC8 | Keyboard and 320 dp large text on each; then section C on a real phone: count, order, group cards and pasted text as received in the test chat | P6, P8, P10 | emulator + phone |
| OC9 | Laptop zip has one photo per line in line order; preview matches; no label or group controls; message edit and ticks work, narrow window included | L6 | local test page |

## 8. Risks
- Vetoing sheet dismissal may need a custom sheet or full-screen dialog (spike first).
- Live card rendering may be slow or memory-heavy with many photos (preview size limit, render visible cards first).
- Text rules cannot catch every phrasing; the structured exclusion is the real protection.
- Other work in the tree changes the order screens; rebase the mapping before stage 4.

## 9. Done already (design only)
The board shows the decisions and was clicked through in a browser at phone, 320 dp large text, laptop and narrow laptop widths. It imitates the keyboard, WhatsApp and the card drawing; it proves layout and rules, not Android or WhatsApp behaviour. Dark mode is not drawn on the board.

## 10. Built, and where it differs from the plan (2026-12-24)

Stages 0 to 8 are built and committed locally. Not installed on the phone, not pushed.

- The phone composer is a bottom sheet; the Send to wholesaler and Shipping pages embed it. On short screens or large text the title and the send note scroll with the content.
- A full-screen photo's share icon opens the composer directly; the recipient is chosen on the sheet.
- Video is offered under Status only. "Message for customer" is copy only.
- Saayu's and the customer's own numbers are never treated as supplier numbers.
- Laptop: the message is a plain text box (no styled preview, no toolbar), as the dialogs it replaces had.
- No commits during the work; the source before it is in `~/SaayuBackups/source-baseline-share-composer-2026-12-24/`.
- Privacy checks only know labelled amounts and saved names and numbers: "I sell it for 650" to a wholesaler is not caught.
- Unused message fields of the web API (`customerMessage`, `wholesalerMessage`, `paymentReminder`, `claimMessage` and their links, the shipped-message route) are still sent; the page no longer reads them.
- Not done: real WhatsApp behaviour (section 7C), the real HTTPS laptop view, and Safari.

**2026-12-25:** D1 changed on the owner's request: a saree share with several pictures is now two steps (pick, then message). The optional logo was added to the composer; see `SHARE_LOGO_SPEED_PLAN.md`.
