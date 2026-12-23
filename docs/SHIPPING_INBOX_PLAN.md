# Shipping Inbox

Courier label photos come in (shared from WhatsApp, or added in the app or on the laptop), are read on the
phone, and after a person confirms, mark a ready-to-ship order as Shipped with the photo attached.
Separate from the Saree Inbox. Design: `docs/mockups/shipping_inbox_review.html` (local only), phone A and laptop C.

## Rules that must stay
- All writes go through `ShippingService`. A parcel photo file has one owner; originals are never re-encoded.
- Only orders where `OrderRules.canShip` is true are offered. A person confirms every parcel; an order is preselected only when it is the single possible one and name/PIN plus phone match.
- Combined parcel: same customer, delivery name, mobile, address, PIN and wholesaler, checked again inside the confirm transaction; all orders save or none.
- Confirm refuses when the order, its address or the parcel changed since it was shown.
- Docket numbers are text (leading zeros kept). A docket already on a shipped order cannot be confirmed.
- Correct and undo only while Shipped, with a reason, kept in `shipment_event`. Nothing is sent to the customer. Undo clears shipped and expected dates; shipping again sets new ones.
- No photo can be added to an order that is already shipped.
- The read label text is deleted when the parcel is attached.
- The customer photo is off by default; opening WhatsApp is never recorded as sent.
- Laptop routes are under `/api/`, so behind the signed-in HTTPS session.

## Phases
1. Data: tables `parcel`, `parcel_photo`, `parcel_order`, `shipment_event` (migration 12 to 13), `ShippingService`, label and match rules, backup and restore of `files/parcels/`, tests.
2. Reading: ML Kit barcode and Latin text, bundled in the app (no download at run time), behind `LabelReader`.
3. Phone: share chooser asks "Parcel labels or Sarees" first; Shipping Inbox list and four-step review; entry from Orders and Home; optional photo on manual shipping; Shipment card (track, reshare, correct, undo).
4. Laptop: `ShippingApi` and `shipping.js` (split view), Home and Orders entries, Shipment card.
5. Verify on the emulator demo build and in a browser.
