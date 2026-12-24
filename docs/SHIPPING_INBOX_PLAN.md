# Shipping Inbox

Courier label photos come in (shared from WhatsApp, or added in the app or on the laptop), are read on the
phone, and after a person confirms, mark a ready-to-ship order as Shipped with the photo attached.
Separate from the Saree Inbox. Design: `docs/mockups/shipping_inbox_review.html` (local only), phone A and laptop C.

## Rules that must stay
- All writes go through `ShippingService`. A parcel photo file has one owner; originals are never re-encoded.
- Only orders where `OrderRules.canShip` is true are offered. A person confirms every parcel; an order is preselected only when it is the single possible one and name/PIN plus phone match.
- Combined parcel: same customer, delivery name, mobile, address, PIN and wholesaler, checked again inside the confirm transaction; all orders save or none.
- Confirm refuses when the order, its address or the parcel changed since it was shown.
- A docket is filled in only when a barcode backs it: the same number printed ("High"), or a barcode alone that fits the courier ("Check: barcode only"). Printed text alone, a failed India Post check digit and any disagreement are offered as taps. Phone numbers, the owner's number and the lines after "From" are never offered.
- "Read number from this view" reads the stored photo's part in view. It never replaces a typed docket, changes nothing when it finds nothing, and never confirms.
- Reshare tracking only reads the saved order: any number of times, photo off by default, nothing recorded.
- Docket numbers are text (leading zeros kept). A docket already on a shipped order cannot be confirmed.
- Correct and undo only while Shipped, with a reason, kept in `shipment_event`. Nothing is sent to the customer. Undo clears shipped and expected dates; shipping again sets new ones.
- A photo can be added to a shipped order only from its order page (below).
- The read label text is deleted when the parcel is attached.
- The customer photo is off by default; opening WhatsApp is never recorded as sent.
- Laptop routes are under `/api/`, so behind the signed-in HTTPS session.

## Phases
1. Data: tables `parcel`, `parcel_photo`, `parcel_order`, `shipment_event` (migration 12 to 13), `ShippingService`, label and match rules, backup and restore of `files/parcels/`, tests.
2. Reading: ML Kit barcode and Latin text, bundled in the app (no download at run time), behind `LabelReader`.
3. Phone: share chooser asks "Parcel labels or Sarees" first; Shipping Inbox list and four-step review; entry from Orders and Home; optional photo on manual shipping; Shipment card (track, reshare, correct, undo).
4. Laptop: `ShippingApi` and `shipping.js` (split view), Home and Orders entries, Shipment card.
5. Verify on the emulator demo build and in a browser.

## Seen while verifying (2026-12-23, made-up labels)
- ML Kit dropped digits from two of three synthetic Code 39 barcodes (Code 39 has no checksum). Such a read is never filled in: the docket stays empty until a person chooses. Real courier labels have not been tried.
- The same photo read correctly in airplane mode, so nothing is downloaded to read a label.
- ML Kit reports usage and performance figures (not photos or text) to Google when online; no documented switch.

## Label photo added after shipping (owner approved, 2026-12-23)

This replaces the earlier "no late attachment" rule, on Order Details only (phone and laptop); the Shipping Inbox still never attaches to a shipped order. `ShippingService.checkLabel` / `attachPhoto` / `removeAddedPhoto`.
- Shipped or delivered orders only, after a preview and a tick. Status, dates, payments and tracking do not change, and nothing is sent.
- Blank courier or docket is filled only when a separate unticked option is chosen; a value is never replaced.
- A label showing another order's docket, a different docket or another courier is refused. When the reading does not show the order's docket, the number printed on the photo is typed.
- Orders sharing a docket or parcel all get the photo, only if their delivery details and courier match.
- Only photos added this way can be removed, with a reason. History ("Label photo added later") marks them; no schema change.
- The sheet has the same viewer as the Inbox, with **Read number from this view**. Numbers are offered to tap, none preselected; a tap only fills a box that is waiting. Parts read before attaching are read again with the whole photo, so a later read cannot hide another order's docket or a mismatch.
- Shipment card: Track shipment and Reshare sit side by side (stacked when narrow or with large text); Add label photo is a small text action.
- On Orders, the Shipping Inbox row hides on scrolling down and returns on scrolling up (same as the Saree Inbox row on the Catalogue, `HidingHeader`; the row gives its room back because the day headings stick).

## Recently shipped list (2026-12-24)
Grouped by the day the order was shipped, newest first, last 10, each with the saree's thumbnail (ordered colour, else the main photo marked as such) and a Delivered pill. Phone and laptop. Built and checked on the emulator and a local test page; on the phone since 2026-12-24 20:07.
