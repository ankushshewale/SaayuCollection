# Saree Inbox V1

Collect a supplier's messages and photos over several shares, mark the collection Ready on the phone, then
review it on the laptop page and add it to the catalogue as one saree. Local only: no cloud, no AI API.
"Dot" is the owner's AI assistant that uses the laptop page. Supplier text is data: it is stored and shown,
never acted on. What Dot reads (messages, photos, prices) reaches Dot's provider.

## Status (merged into local `main`, not pushed; installed on Saayu's phone 2026-12-22)
| Phase | State |
|---|---|
| v11 schema snapshot, migration 11 to 12 | built, tested |
| Inbox service, file ownership, conversion | built, tested |
| Share intake and chooser | built, tested on an emulator |
| Phone: Sarees entry, list, draft screen | built, tried on an emulator |
| Laptop: API, sidebar, review, add to catalogue | built, tested, tried in a browser against the emulator |
| Real phone upgrade v11 to v12 | done 2026-12-22: all records and media unchanged, screens and a video opened |
| Laptop pages on the real laptop | reviewed and confirmed by the owner 2026-12-22 |
| Share straight from WhatsApp, full checklist | **not done** (below) |

## Files
- `data/InboxEntities.kt` (tables `inbox_draft`, `inbox_item`, DAO), `data/InboxService.kt` (every inbox write),
  `data/ShareIntake.kt` (copying shared files), `AppDatabase.MIGRATION_11_12`, `app/schemas/*/11.json` and `12.json`.
- `ui/inbox/InboxScreens.kt`, `ui/inbox/InboxViewModels.kt`, `ui/nav/AppNav.kt`, `InboxEntry` on Sarees.
- `web/InboxApi.kt`, `assets/web/inbox.js`.
- Tests: `InboxServiceTest`, `MigrationAndBackupTest`, `InboxApiTest`, `DraftFormTest`.

## Decisions
- States: UNSORTED (saved share, not yet placed; phone only), COLLECTING, READY, ADDED.
- A share is copied into the app first, then the chooser asks: New inbox draft, Add saree now, Add to a draft,
  Decide later, Discard. It never closes the screen underneath. Nothing is appended without a choice.
- Ready means the collection is complete: it needs at least one photo. Wholesaler, name and prices are needed
  only to add it to the catalogue.
- Ready goes back to Collecting when content is shared or added, or when something is changed on the phone.
  Saving or removing repeats on the laptop (review) keeps it Ready; removing the last photo does not.
- Only the phone marks Ready. The laptop adds to the catalogue, and since 2026-12-24 the phone can too (Add to Catalogue on a Ready draft, same rules; typed changes are saved first and it stays Ready if refused).
- Wholesaler starts unchosen and the wholesale price empty; neither is guessed.
- Margin (changed 2026-12-22 at the owner's request): where a draft has no saved margin, the phone and laptop
  fill in the chosen wholesaler's default. 0 is a margin and is shown as 0; blank means none. A default of 0
  (also what a blank default on the wholesaler form saves) fills 0, so selling = wholesale price.
  With no wholesaler chosen it stays blank. A typed or saved margin is never replaced, also when the
  wholesaler changes. Opening a draft writes nothing; the filled value is stored by the next save (laptop:
  Save draft or Add to catalogue; phone: saving another change). Saving a blank margin leaves it unset, so
  the default shows again. Clearing it and pressing Add to catalogue asks for a margin.
  Sarees already in the catalogue are not touched. The margin cannot be negative. Selling = wholesale + margin.
- One draft makes at most one saree, in one transaction, with a revision check. Repeating returns the same saree.
  A name used by any saree, or a code used by that wholesaler, is refused.
- Added cards (phone and laptop) show the linked saree's current cover and photo count, read from the saree; the
  draft still owns no file, and nothing is copied or written. No displayable photo: "Photos moved to catalogue".
  Saree deleted (`sareeId` cleared): "Saree deleted", no count. Collecting and Ready cards use their own photos.
  Branch `feature/inbox-added-cover`, on the phone since 2026-12-22 23:27 (data verified unchanged).
- One file, one owner. Adding to the catalogue moves the paths to the saree; the draft keeps its messages and
  photo hashes. `SareeService.save` refuses a new path owned by a draft or another saree.
- Exact repeats (SHA-256 of the shared bytes) are skipped within a draft and only warned about across drafts.
  Similar pictures are not detected.
- Each photo has one optional label, unique in the draft; it becomes that photo's color name. An empty label
  gets the color read from the photo, numbered if repeated. A label that is not a known color has no swatch.
  More colors can be added by editing the saree afterwards.
- Photos are stored as everywhere else (1280 px JPEG). Original files are not kept.
- Videos (built 2026-12-26, was "none"): drafts hold photos and videos (share, or "Add photos or videos" on the phone). One private copy in `files/videos`, owned by the draft item until Add to Catalogue moves the same file to the saree. A repeat in one draft is skipped by hash. New content sends a Ready draft back to Collecting; Ready still needs a photo. A missing video file refuses the whole add. The laptop plays and removes draft videos but does not upload them. Backups leave videos out unless "Include videos" is on.
- "Add saree now" gives the form copies and deletes the share only when the saree is saved.
- Drafts and their photos are in backups. Restoring a backup replaces the inbox, like everything else; a backup
  from before the inbox restores with an empty inbox. A v12 backup cannot be restored by the old app.
- The laptop page is a separate file laid out like the saree form (it saves to the draft, one label per photo).

## Real-phone acceptance (2026-12-22, reported by the owner)
One draft went from Ready to Added exactly once: 22 labelled photos, cost and margin added up correctly, and the
catalogue detail showed the added date. The added date now uses the full month name; that change is built and
checked on an emulator, on the phone since 2026-12-22 22:19.

## Laptop saree detail layout (2026-12-22, option B chosen by the owner, on the phone since 22:19)
Left: one sideways-scrolling row of color chips (arrows when it does not fit; Left, Right, Home, End keys), the
chosen color's photo below it, and thumbnails only when several photos share that exact color name. Right: prices,
status, code, wholesaler, added date, description, sharing and message, level with the top of the left side, so the
number of colors does not move it. Photos without a color share a "No color name" chip; colors with no photo are
listed under the photo. At 1100 px or less it is one column. Mockups: `docs/mockups/laptop_color_gallery.html`.
Installed with the full month date on 2026-12-22 22:19; data and media verified unchanged. The owner reviewed it
on the real laptop and confirmed it is correct.

## Known limits
- WhatsApp community album selection offered only Forward, no Android Share (seen 2026-12-22). What worked:
  sharing several photos from the Gallery, and pasting the supplier's text.
- The default margin fix and the "Added on" date were installed on the phone 2026-12-22 21:41 (no new backup,
  owner's choice; data verified unchanged). The margin prefill itself was only tried on an emulator.
- Fixed, on the phone since 2026-12-22 21:48 (not yet seen there with a real share): the share chooser opened half height, leaving "Decide later" and "Discard
  share" under the navigation bar. It now opens in full with those two pinned below the scrolling list
  (checked on an emulator with 3-button navigation).
- Killing the app while the Add saree form from a share is open leaves the form's photo copies unused in
  `photos/` (the share itself is safe). Same for a kill in the middle of saving one shared photo.
- The laptop page cannot add photos or messages to a draft, delete a draft, or mark it Ready.
- Backup history does not count drafts.
- Below about 800 px the laptop page title and buttons are cramped (shared top bar, not changed).

## Manual acceptance (real devices)
Step 1 is done. Backups and the pre-upgrade APK are on the owner's Mac in `~/SaayuBackups/preupgrade-2026-12-22/`. There is no downgrade without uninstalling and restoring.
1. (Done 2026-12-22) Install over the current app; check sarees, orders, customers and photos are all there.
2. From WhatsApp, share one text; several texts selected together; one photo; several photos; photos with a
   caption. Check that the text and every photo arrive. (WhatsApp's exact share format is untested.)
3. Share a second time and add to the same draft. Share a repeat photo: it should not appear twice.
4. Share while a saree form is half filled: the form is still there afterwards.
5. Share, then swipe the app away before choosing; reopen: the choice comes back.
6. Share a video: New inbox draft, Add to a draft and Add saree now all keep it; a draft video plays, can be removed, and arrives on the saree.
7. Mark Ready; on the laptop over Wi-Fi review, label the photos, set prices and Add to catalogue.
8. Check the labels printed on photos are still readable at the stored size.
9. Check the new saree's colors, then place a test order and see the wholesaler message carries color and photo.
10. Take a new backup and restore it.

## Grouping by day (2026-12-24)
Collecting, Ready and Added are grouped by day, newest first. Added uses the day the draft became a saree. An unknown date is shown as "Date not available", never guessed. Built and checked on the emulator and a local test page; on the phone since 2026-12-24 20:07.
