# Lamplight redesign: decisions log

Decisions taken during implementation where SPEC.md was silent or left a choice. Grouped by phase.

## Phase 1: foundation

- **Fonts: bundled static TTFs** (not downloadable fonts). google/fonts only ships variable fonts for both families, so the static instances come from the upstream projects:
  - Cormorant Garamond Medium / Medium Italic / SemiBold: `CatharsisFonts/Cormorant` (`fonts/ttf/`).
  - Manrope Regular / Medium / SemiBold / Bold: `davelab6/manrope` (`ttf format (legacy)/`), the Google Fonts maintainer's copy of the original repo (`sharanda/manrope` no longer exists).
  - OFL licence texts in `app/src/main/assets/licenses/`.
  - `font/cormorant.xml` and `font/manrope.xml` families exist as the spec asks, but text appearances reference the individual font files (e.g. `@font/manrope_semibold`). On API < 28 a family only distinguishes normal/bold, so referencing files is the only way to get Medium/SemiBold on minSdk 24.
- **BlurView `com.github.Dimezis:BlurView:version-4.0.0`** (newest, Oct 2026). It resolves and builds with compileSdk 33, so compileSdk/targetSdk are unchanged. Since 3.0 BlurView needs a `BlurTarget`: every photo screen wraps its background photo + scrim in `eightbitlab.com.blurview.BlurTarget` with id `@id/blur_target`, and the content (with its glass) sits *outside* that target. `GlassPanel` finds the target by id when attached; without one (dialogs, sheets) or with `app:glassBlur="false"` it falls back to fill + border only.
- **`GlassPanel` extends `BlurView`** rather than wrapping one: BlurView draws the blur before `super.draw()`, so the panel's own background (the `lp_glass` rounded fill + `lp_glass_stroke` border) lands on top of the blur. Corners are clipped with the background outline.
- **No drop shadow on glass panels** (the light mockups have a faint one). Android elevation shadows on translucent views show through the glass as a dark smudge; the panels read fine without it.
- **Kotlin**: adding `androidx.core:core:1.10.1` pulled in a newer kotlin-stdlib that clashes with ZXing's; removed it. The `androidx.core` 1.9.0 that appcompat brings has everything used (WindowCompat, insets).
- **Extra colour tokens** beyond the spec table (all in both `values/` and `values-night/`): `lp_danger_stroke` (danger at 35%), `lp_scrim_clear`/`lp_scrim_mid`, `lp_bg_overlay` (45% dark / 62% light overlay over blurred photos), `lp_backdrop_wash`, `lp_cover_shadow`, `lp_sheet_handle`, `lp_transparent`, `lp_cover_text`, `lp_cover_spine`.
- **Insets**: `AbstractActivity` applies system-bar insets to views tagged `inset_top`, `inset_bottom`, `inset_both` or `inset_margin_bottom` (`android:tag`), so layouts declare what they need and no screen repeats insets code. Bottom padding also follows the keyboard (IME insets), because `adjustResize` does nothing in edge-to-edge on API 30+.
- **Scrims**: `views/ScrimView` draws a multi-stop `LinearGradient` from `lp_scrim_top` → nearly clear → `lp_scrim_bottom`, with stops taken from the mockups (Home and Stats presets). A `GradientDrawable` only allows three colours.
- **Photo placement**: all photo backgrounds use `centerCrop` and stay fixed while content scrolls over them (the glass blur then stays stable).
- **Blur helper**: `BlurHelper` decodes photos downscaled (360px wide for RenderEffect on API 31+, 90px wide for the Java stack blur on older APIs) and caches results in an 8 MB `LruCache`.

## Phase 2: navigation shell

- **Bottom nav logic lives in `AbstractActivity`**: a screen returns its tab from `getNavTab()`; if the layout includes `view_bottom_nav`, the bar is wired in `onContentChanged()`. Library / Stats / More open with `FLAG_ACTIVITY_REORDER_TO_FRONT`, Home with `CLEAR_TOP | SINGLE_TOP`, all with `overridePendingTransition(0, 0)`. Back on Library / Stats / More goes to Home (which clears the screens above it); back on Home exits.
- **`ScanFlow`** (`helperclasses/ScanFlow.java`) is created by `AbstractActivity.onCreate` for every top-level screen (the Activity Result launcher must be registered there). Lookup, progress messages, cancel, "not found" dialog and the hand-off to `AddBookActivity` (`BOOK_TO_EDIT`) are unchanged; it also passes `ScanFlow.EXTRA_FROM_SCAN` so the form can show its banner.
- **Add-book sheet** is a `BottomSheetDialogFragment` (`views/AddBookSheet`), so it survives rotation.
- **Lookup progress dialog** restyled already here (it moved into `ScanFlow`): Material dialog with the serif title "Looking up your book…", the current step in muted text, the ISBN, an indeterminate amber `LinearProgressIndicator` and a full-width glass Cancel button inside the dialog (instead of the old dialog negative button; it does the same thing).
- **`ImportExportActivity` renamed to `SettingsActivity`** in this phase (the nav's More tab needs it); the screen itself is redesigned in phase 8.
- **Sheets inside dialogs can't blur** (no BlurTarget in a dialog window), so option rows in sheets use `bg_sheet_option` (`lp_glass_track` fill + glass stroke): plain `lp_glass` is nearly invisible on the `lp_background` sheet surface in light mode.

## Phase 3: Home

- **`BookCoverView` was built in this phase** (the spec lists it under phase 5) because Home's "Recently added" row already needs covers. It extends `AppCompatImageView`: Picasso `fit().centerCrop()` for real covers, the generated placeholder otherwise (also when a stored path no longer exists or fails to load). Book shape via a clip path (4dp spine / 8dp fore-edge corners, scaled up a little for big covers), 3dp spine line, elevation shadow 12dp dark / 8dp light (22 / 16 for the detail cover), shadow colour `lp_cover_shadow` on API 28+.
- **Default font**: a theme-level `fontFamily` overrides every TextView's `textAppearance` (so the serif headings came out in Manrope). Manrope is instead set through the theme's default text appearances (`android:textAppearanceSmall/Medium/Large`, `textAppearanceBody1`, `Subtitle1`, …); serif text uses explicit `TextAppearance.Lamplight.*`.
- **Big numbers use lining figures** (`fontFeatureSettings="lnum"`): Cormorant's default old-style figures make "84" look uneven in the summary and stats cards.
- **New read-only queries**: `Database.getRecentBooks(limit)` (`db.query(..., "id DESC", limit)`), `Database.getBook(id)` and `Database.getCategoryCounts()` (one `LEFT JOIN … GROUP BY` aggregate, no user input in SQL; includes empty shelves with 0).
- **Shelves on Home**: top 4 by count + "+N more" (N = number of remaining shelves) → Shelves screen. Shelf pills are TextViews in a `ChipGroup` (it wraps), using the lighter glass (`bg_chip_glass`) because a Chip can't colour part of its text (the count is in the accent colour). Pills are 44dp tall for the touch target, a bit taller than the mockup.
- **Greeting** hours: morning before 12:00, afternoon before 18:00, evening after. The name comes from Settings → "Your name" (stored as `user_name` in the same `settings` prefs).
- **Empty library**: the summary, Recently added and Shelves are replaced by one glass card: "Your shelves are empty", a one-line hint and the primary "Scan your first book" button (starts the scan flow directly).
- Home data reloads in `onResume`, so it is current after adding/editing/deleting.

## Phase 4: Library

- **Filtering runs in memory** over `db.allBooks()` with the same rules as `getFilteredBooks` (exact author, exact category, read flag, lent flag; title order). The old method is untouched but no longer called by the UI: the new shelf chips and Home's shelf links would otherwise send arbitrary category names through its string-concatenated SQL (a shelf name with an apostrophe would break it).
- **Search** matches every typed word against title + author + ISBN (the hint says "Title, author or ISBN"), still accent- and case-insensitive. Before, only the title was searched. ISBNs are rarely stored (see CLAUDE.md), so in practice it is title + author.
- **Quick chips ↔ filter state**: the chips set the same state the sheet uses. "All" clears every filter (author included) and is shown selected when no filter is active. Unread/Read are mutually exclusive (tap again to turn off), Lent toggles "lent = yes", a shelf chip sets the category filter (tap again to clear). Several chips can be on together (e.g. Read + Teologie). Shelf chips are ordered by book count, like Home.
- **Filter sheet**: author and shelf are exposed dropdowns with an "All authors" / "All shelves" first item (= that filter off); read and lent status are single-select chips with "Any". A Clear button resets the sheet; Apply calls the same `FilterListener` and keeps the old "Filters were applied successfully!" toast. The sheet now takes its state through `newInstance(...)` arguments, so it survives rotation (the old constructor crashed on fragment recreation).
- **Extras**: `EXTRA_CATEGORY` resets filters and selects that shelf, `EXTRA_FOCUS_SEARCH` focuses the field and opens the keyboard, `EXTRA_CLEAR_FILTERS` ("See all") resets filters and search. They are consumed once, so coming back to the tab later keeps the user's current filters. Filters survive rotation (saved state).
- **Grid item**: the read marker is a small filled check circle and the lent marker a small "Lent" pill, both in the primary-button colours, at the cover's bottom-right. Extra: a clear (×) button appears in the search field when it has text.
- `BookView` and `books_rv_item.xml` deleted (replaced by `BookGridAdapter` + `item_book_grid.xml`, a `ListAdapter` with `DiffUtil`).

## Phase 5: Book detail

- **The detail screen reloads the book by id** (`Database.getBook`) in `onResume`, so it is current after toggles and after editing; the intent extras are still sent and used as the first values. If the book no longer exists it closes.
- **Toggles save immediately** through the existing `Database.updateBook(...)` with every other field unchanged. (As before for any update, `updateBook` writes an empty ISBN; it never stored one.)
- **Lend**: chip opens a bottom sheet ("Lend this book", a "Lent to" field, primary "Mark as lent"); an empty name is refused with a toast, like the form's validation. When lent, the chip reads "Lent to <name>" and tapping it asks "Has the book come back?" with "Mark as returned" (clears `lent` and `lentTo`).
- **More menu** (PopupMenu on the glass circle): Edit, Share, Delete. Share sends "<title> by <author>" as plain text.
- **Delete** keeps the confirmation; it now deletes the cover through `CoverStore.delete` (CLAUDE.md: covers go through CoverStore; the old code used `new File(imagePath)`, which crashed when the path was null) and then simply closes the screen instead of starting a new Library on top of the stack; Library/Home reload in `onResume`.
- **Info card** fields are laid out in code in a 3-column grid (Publisher and ISBN span 2), skipping empty ones: no shelf, 0 pages, 0 copies, blank publisher, no date, no ISBN are left out. **Year** is the first 4-digit year found in the stored date ("JAN 1 2020" → 2020); a short non-matching value is shown as is.
- **About** is hidden when there is no description; it is clamped to 4 lines with a "More" / "Less" toggle that only appears when the text is actually cut.
- **Backdrop**: cover decoded small (200px on API 31+, 60px + stack blur below), blurred like the Library, then a ColorMatrix (dark: brightness .5, saturation .6; light: brightness 1.1, saturation .5) as in the mockups. The radial tint uses the cover's Palette dominant colour (darkened in dark mode, mixed 72% with white in light mode) fading into `lp_backdrop_wash`; without a cover the placeholder colour is used.
- **Pinned Edit / Delete** sit on a short gradient fade (`bg_bottom_fade`) so scrolled text doesn't run into them.

## Phase 6: Add / Edit book

- **Save logic is untouched**: same `isInputInvalid` checks and messages, the same `getDuplicate(title, author, publisher, pages)` check on add, the same `addNewBook` / `updateBook` calls and the same `applyPickedCover` → `CoverStore` flow (the picked bitmap is now kept in a field instead of being read back from the ImageView). A scanned book (id 0) still goes through `addBook()`, as CLAUDE.md describes. Pages/copies left empty still become 1, as before.
- **After saving**: adding still returns to Home (now with CLEAR_TOP instead of stacking a new Home); editing now just closes the form, back to the detail screen, which reloads the book. Before, an edit also jumped to Home.
- **Header**: back circle, "New book" / "Edit book" (a scanned book counts as new) and a small Save pill; a full-width Save sits at the end of the form too. Both run the same save.
- **Shelf** is an exposed dropdown listing the shelves plus a last "New shelf…" item in the accent colour. That item opens `AddCategorySheet` (same validation and messages as the old `AddCategoryActivity`); on success the list is refreshed and the new shelf selected. No shelf chosen = the old "Please enter category!" (internally still `SELECT_CATEGORY`).
- **Published date** keeps the old stored format ("DEC 2 2026", today by default for new books); the picker is now the themed Material date dialog instead of `THEME_HOLO_LIGHT`.
- **Cover**: 120×180 `BookCoverView` with the strong shadow; without a cover it shows the placeholder, which follows the typed title/author. Tapping the cover or "Change cover" opens the same image chooser.
- **Read / eBook / Lent** are toggle chips; Lent reveals the "Lent to" field (clearing it when switched off, as the checkbox did).
- **Scan banner**: when opened from a scan (`ScanFlow.EXTRA_FROM_SCAN`), a glass banner says "Details filled from the ISBN. Check them and save."
- Bottom-sheet buttons got an explicit `Widget.Lamplight.Button` style: inside a `BottomSheetDialogFragment` the theme's default button style was not applied.

## Phase 7: Stats

- **Numbers come from the same queries** (`getBooksNUmber`, `getBooksReadNumber`, `getBooksLentNumber`, `getBooksDigitalNumber`); the percentage keeps the old whole-number rounding down. "By shelf" uses the read-only `getCategoryCounts()` added in phase 3, so it lists empty shelves too (count 0, no bar). A non-empty shelf always gets at least a short bar.
- **`RingProgressView`** (custom View): 124dp (fits the hero card next to the 48sp total on a 360dp phone), 10dp stroke, round cap from 12 o'clock, percent in Cormorant SemiBold 38sp with lining figures. It animates from 0 (600ms, decelerate) only the first time the screen opens, not on every return to the tab or after rotation.
- **Background**: the photo is cropped around its upper part (the mockup's `background-position: 70% 30%`, done with an image matrix) under `ScrimView.PRESET_STATS`, which darkens or lightens towards the bottom so the cards stay readable.
- Stats now reloads in `onResume`, so the numbers are current after adding or deleting books in another tab.
- **EazeGraph and nineoldandroids removed** from `app/build.gradle` (the old PieChart was the only user).

## Phase 8: Shelves + Settings

- **Shelves** (`ViewCategoriesActivity`): back button, "Shelves" title, a glass row per shelf (Cormorant 22sp name, accent count, "more" button, chevron), ordered by book count like everywhere else. Tap → Library filtered by that shelf. Long-press or "more" → **Delete** only; **Rename is skipped**: the data layer has no rename, and adding one would be a write method (the spec allows only read-only additions). Delete keeps the old flow and messages: confirm, then delete if `hasBooksInCategory` is false, otherwise "Cannot delete category. There are books which belongs to it." After deleting, the list simply reloads (the old code jumped to Home).
- Rows are plain glass (`glassBlur=false`) over the already-blurred background: same look, no live blur per row.
- "+ New shelf" pill bottom-right opens `AddCategorySheet` (phase 6); the list refreshes when a shelf is added.
- **Removed**: `AddCategoryActivity` (+ manifest entry, `activity_add_category.xml`), `CategoryView` and `category_rv_item.xml`.
- **Settings** (`SettingsActivity`, "More" tab):
  - **Appearance**: System · Light · Dark as a single-select chip group (same chips as the rest of the app rather than a separate segmented-button style). It saves the choice in `ThemePrefs` and applies it immediately through `AppCompatDelegate`; `MyBooksApp` re-applies it at start. "Your name" is saved as you type and used by the Home greeting.
  - **Library** → Shelves. **Backup**: Export / Import rows calling exactly the old `ZipExporter.exportToZip(this, "books", db.allBooks())` and `ZipImporter.openFilePicker()` / `onActivityResult`, with their own messages.
  - **Storage permission** is now requested when Export or Import is tapped instead of every time the screen opens; Settings is a main tab now, and the old behaviour would prompt on every visit.
  - **About**: "MyBooks · Version <BuildConfig.VERSION_NAME>" and the fonts line.

## Phase 9: Dialogs, polish, cleanup

- All dialogs go through `MaterialAlertDialogBuilder` with `ThemeOverlay.Lamplight.Dialog` (rounded, Cormorant title, accent buttons); no `android.app.AlertDialog` is left. The date picker uses the same overlay through `android:datePickerDialogTheme`.
- **Consistency fixes found while testing**: Home's "% read" now rounds down like Stats (it showed 30% while Stats showed 29%); Cormorant titles, headings and shelf names use lining figures (`lnum`), because the font's default old-style figures made "101" look like "ioi".
- **Removed (unused)**: the old PNG icons (add, delete, edit, filter, filterapplied, plus, scanner, search), the old JPEG backgrounds (book, book_adm, dashboard, just_back, logo, new_main, new_open, no_image, settings, settings1, stats, stats1; `new_open` and `book` live on as `bg_lamplight.jpg`), the downloadable Akaya Kanadaka / Aoboshi One fonts with `preloaded_fonts.xml`, `font_certs.xml` and the manifest meta-data, the unused `cormorant.xml` / `manrope.xml` family files, and the empty `OnRefreshListener` interface. The old `MainActivity` screen (no longer the launcher) now uses `bg_lamplight` as its background; otherwise it is untouched.
- **Lint**: went from 84 issues to 1 error and 56 warnings. I fixed the warnings in redesign code: decorative icons marked `importantForAccessibility="no"` (their buttons carry the description), plurals for the two count descriptions, unused new resources, 11sp minimum text, inflate parent, baseline alignment, an obsolete SDK check.
  - **Remaining error: `ExpiredTargetSdkVersion`** (targetSdk 31 < 33). It was already there before the redesign. I did not raise targetSdk: that changes storage-permission behaviour for import/export, which is outside a UI redesign.
  - Remaining warnings are older code (default-locale `toLowerCase` in import/lookup, unclosed cursors in the managers, launcher icon, `MainActivity`, outdated dependency versions) or deliberate (FrameLayout roots, nav items as icon+label pairs).
- `installDebug` ran on the connected emulator; every tab, the detail screen, the add/edit form, the sheets and the theme switch were checked in light and dark, with no crashes in the log.

## Library versions

| Library | Version | Why |
|---|---|---|
| `com.github.Dimezis:BlurView` (JitPack) | `version-4.0.0` | real-time blur behind the glass panels (nav bar, cards, buttons) on every API level |
| `androidx.palette:palette` | 1.0.0 | dominant colour of a cover for the detail screen's backdrop |
| `androidx.recyclerview:recyclerview` | 1.3.2 | Library grid and Home's recent covers (`ListAdapter` / `DiffUtil`) |
| `com.google.android.material:material` | 1.9.0 (unchanged) | chips, text fields, sheets, dialogs |
| Cormorant Garamond (static TTFs, CatharsisFonts/Cormorant) | Medium, Medium Italic, SemiBold | display and headings; SIL OFL, licence in `assets/licenses/` |
| Manrope (static TTFs, davelab6/manrope) | Regular, Medium, SemiBold, Bold | body and labels; SIL OFL, licence in `assets/licenses/` |

Removed: `com.github.blackfizz:eazegraph`, `com.nineoldandroids:library`. `androidx.core` was not bumped (a newer version pulled in duplicate Kotlin stdlib classes).

## What could not be done (or was left out on purpose)

- **Renaming shelves**: there is no rename in the data layer, and the spec only allows read-only additions; the shelf menu offers Delete only.
- **targetSdk 33** (the lint error above): left as is.
- **The "scanning a book you already own" problem** in CLAUDE.md is unchanged: it belongs to the data/lookup layer.
- `startActivityForResult` is still used for the cover picker and the import picker (deprecated but working), to keep the existing import logic unchanged.
- `MainActivity` (no longer reachable from the UI) was only given the new background.

## How to swap the background photos

Replace these two files with your own photos (JPEG, portrait, at least 1080×1920):

- `app/src/main/res/drawable/bg_lamplight.jpg`: the **light** theme photo
- `app/src/main/res/drawable-night/bg_lamplight.jpg`: the **dark** theme photo

Keep the file name. Home shows the photo sharp under a scrim; Stats crops it around its upper part; Library, Shelves, Settings and the add/edit form show it blurred. Text always sits on a scrim or a glass panel, but a calm area near the top of the photo works best behind the big titles. Rebuild and run; nothing else needs to change.
