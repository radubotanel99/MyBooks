# MyBooks redesign: "Lamplight" (light + dark)

You are implementing a full UI redesign of the MyBooks Android app, in one run, with no questions to the user. Read the repo's `CLAUDE.md` first for the architecture. Then read this spec end to end before writing code.

The owner (Radu) has approved the design direction and asked you to make every remaining decision yourself. Where this spec is silent, choose what best fits the design described here, note the choice in `.claude/redesign/DECISIONS.md`, and keep going. Do not stop to ask. Radu will review the finished app on his phone and request changes afterwards.

---

## 0. Hard rules

1. **Language stays Java.** No Kotlin files, no Kotlin plugin, no Compose. XML layouts + Java.
2. **Git workflow**
   - First action: from the current branch, `git checkout -b redesign/lamplight`. If the branch already exists, switch to it and continue from where it stopped (read `git log` and `DECISIONS.md`).
   - Commit after every phase (section 7) with a clear message, e.g. `redesign: phase 2 – navigation shell`. Small extra commits are fine.
   - **Never `git push`**, never force-anything, never rebase or touch `main`/`master`. Radu pushes himself after the whole app is approved. (`.claude/settings.json` also denies push.)
   - Do not commit `local.properties`, build output, or the API keys.
3. **Don't change behaviour you weren't asked to change.** The data layer (`Database`, `BookManager`, `CategoryManager`, schema v9), the ISBN lookup (`helperclasses/lookup/*`), `CoverStore`, `ZipExporter`/`ZipImporter`/`CSVReaderHelper` keep working exactly as now. This is a UI redesign. You may *add* read-only query methods to `Database` (parameterized SQL only — never extend the string-concatenation pattern in `getFilteredBooks`). Do not fix the "Known quirks" in CLAUDE.md unless your UI work requires it.
4. **The build must pass at the end of every phase**: `gradlew.bat assembleDebug` on Windows (or `./gradlew assembleDebug` in Git Bash). Fix every error before committing. Run `gradlew.bat lint` once at the end and fix anything new you introduced that is an error (warnings are fine).
5. If a device or emulator is connected (`adb devices` shows one), also run `gradlew.bat installDebug` at the end. Don't fail the task if none is connected.
6. Keep minSdk 24 working. Anything API 31+ (e.g. `RenderEffect`) needs a fallback.

---

## 1. The design in one paragraph

**Lamplight** is a photographic, literary look: every main screen sits on a full-bleed **photo background**, content floats on **frosted-glass panels** (blurred, translucent, thin bright border, large radii), headings are set in an elegant **serif italic** (Cormorant Garamond), UI text in a clean **sans** (Manrope), and a single warm **amber/bronze accent** marks what's active. Book covers are the heroes: big, with real drop shadows, like physical books. Navigation is a **floating glass pill bar** at the bottom with a round **Scan** button in the middle. There are two modes with the *same structure* — **Dark** (evening: lantern photo, dark glass, cream text, amber accent) and **Light** (daylight: bright photo, white glass, ink-brown text, bronze accent).

The mockups in `.claude/redesign/mockups/` are the visual reference. Open them as text: they contain exact colours, sizes, radii, font sizes and layout. Map:
- `Main.dc.html` → Home (dark), `A-Library`, `A-Book`, `A-Stats` → dark screens
- `AL-Home`, `AL-Library`, `AL-Book`, `AL-Stats` → the same four screens, light
- `/_blob/f87a2bcce346934309ca4a6522c70d3f` in the mockups = `app/src/main/res/drawable/book.jpeg` (lantern photo, dark mode)
- `/_blob/6a3ef38808549156e8a84b306370bb38` = `app/src/main/res/drawable/new_open.jpeg` (open books on wood, light mode)
- Only the approved Lamplight mockups are included.
- Mockup sizes are CSS px on a 390-wide phone; treat 1 px ≈ 1 dp.
- In the mockups, covers are flat coloured blocks only because real cover images weren't available. In the app, show the real cover image (Picasso, from `Book.getImagePath()`), and use the generated placeholder cover (section 4.6) only when there is no image.
- `[publisher]`, `[pages]` etc. in the mockups are placeholders for real book fields.

---

## 2. Design tokens

Create these as resources. Light values in `res/values/colors.xml`, dark values with the **same names** in `res/values-night/colors.xml`. Remove or stop using the old purple/teal template colours.

| Token (color name) | Light | Dark | Use |
|---|---|---|---|
| `lp_background` | `#FAF6EF` | `#120C08` | window background behind photos |
| `lp_on_background` | `#2A2118` | `#F5ECDD` | primary text |
| `lp_on_background_muted` | `#6E6052` | `#C9B9A1` | secondary text, inactive icons |
| `lp_accent` | `#9A6420` | `#E8B86D` | active nav item, links, counts, highlights (text-safe) |
| `lp_accent_fill` | `#C98A3A` | `#E8B86D` | progress bars, ring chart, fills |
| `lp_primary_button` | `#2A2118` | `#E8B86D` | filled buttons, Scan button, selected chip |
| `lp_on_primary_button` | `#F6D9A8` | `#2A1C10` | text/icon on the above |
| `lp_glass` | `#94FFFCF6` (white, ~58%) | `#6B1C140E` (dark brown, ~42%) | glass panel fill |
| `lp_glass_stroke` | `#BFFFFFFF` | `#24FFECD2` | 1dp glass border |
| `lp_glass_track` | `#1A2A2118` | `#29FFECD2` | progress/ring track |
| `lp_scrim_top` | `#8CFAF6EF` | `#590C0805` | top of photo scrim |
| `lp_scrim_bottom` | `#FAF6EF` | `#F20A0704` | bottom of photo scrim |
| `lp_danger` | `#9B2C1C` | `#FFC9C2` | delete text |
| `lp_danger_container` | `#FBE9E5` | `#59781E19` | delete button fill |

Contrast is already checked for text tokens on their backgrounds; keep text on glass in `lp_on_background` / `lp_on_background_muted`.

**Type** (bundle the fonts — see 3.2):
- Display: Cormorant Garamond **Medium Italic**: screen titles 40–46sp; section titles (upright Medium) 22–26sp; big numbers (SemiBold) 30–48sp; book title on detail 34sp.
- UI: Manrope Regular/Medium/SemiBold/Bold: body 13–15sp, labels 12–13sp, nav labels 10sp, overline/eyebrow 12–13sp uppercase with 0.14em letter spacing (`android:letterSpacing="0.14"`).
- Text appearances in `res/values/styles.xml`: `TextAppearance.Lamplight.Display`, `.Title`, `.Section`, `.Number`, `.Body`, `.Label`, `.Overline`, `.Nav`.

**Shape & spacing**
- Screen side padding 22dp; top padding = status bar inset + 12dp (app draws edge-to-edge).
- Glass panels: radius 22dp (cards), 18dp (chips, small tiles), 34dp (nav bar), 22–24dp (circle buttons: 44dp size). Inner padding 16–20dp.
- Gaps between sections 16–22dp.
- Covers: corner radius 4dp left / 8dp right (book shape), elevation-like shadow (use `cardElevation` 10–14dp on dark, 8dp on light, or a soft 9-patch shadow), plus a 3dp darker spine line on the left edge.
- Touch targets ≥ 44dp.

---

## 3. Foundation work

### 3.1 Theme & day/night
- New theme `Theme.MyBooks` with parent `Theme.MaterialComponents.DayNight.NoActionBar` in `values/themes.xml` + `values-night/themes.xml`. Set it on `<application>`. Remove the old `Theme.FirstApp` usage and the custom action bar (`title_bar_layout.xml`, the code in `AbstractActivity` that sets it). Screens draw their own headers.
- Edge-to-edge: transparent status bar and navigation bar, `WindowCompat.setDecorFitsSystemWindows(window, false)`; apply insets with `ViewCompat.setOnApplyWindowInsetsListener`. Status bar icons: dark in light mode, light in dark mode (`WindowInsetsControllerCompat.setAppearanceLightStatusBars`).
- Add an `Application` subclass `MyBooksApp` (register in the manifest) that reads the saved theme mode and calls `AppCompatDelegate.setDefaultNightMode(...)` in `onCreate`. Modes: **System (default)**, Light, Dark. Stored in SharedPreferences `settings`, key `theme_mode`.
- Delete the `AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_NO)` line in `MainActivity`.
- Material Components stays (1.9.0 is fine; upgrade to the latest 1.x that builds with compileSdk 33/AGP 8.7 only if needed). You may raise compileSdk to 34 if a library requires it; keep targetSdk unless a build error forces a change, and record it in DECISIONS.md.

### 3.2 Fonts
- Bundle real font files in `res/font/`: `cormorant_garamond_medium.ttf`, `cormorant_garamond_medium_italic.ttf`, `cormorant_garamond_semibold.ttf`, `manrope_regular.ttf`, `manrope_medium.ttf`, `manrope_semibold.ttf`, `manrope_bold.ttf`, plus family XMLs `cormorant.xml` and `manrope.xml`.
- Source: the Google Fonts GitHub repo (`https://github.com/google/fonts`, under `ofl/cormorantgaramond/` and `ofl/manrope/`). Manrope there is a variable font: if only the variable TTF is available, use it (`res/font/manrope.ttf`) with `android:fontWeight`/`fontVariationSettings` on API 26+ and a single weight on older APIs, or take static instances from the Manrope GitHub release. Include the OFL licence text in `app/src/main/assets/licenses/`.
- **Fallback** if downloading fails: use Google Fonts *downloadable fonts* via `res/font/*.xml` with the existing `font_certs.xml` / `preloaded_fonts.xml` mechanism (the project already does this for other fonts). Note which one you used in DECISIONS.md.
- Remove the old fonts that are no longer used (`akaya_kanadaka`, `aoboshi_one`, the stray `res/fonts/` folder) once nothing references them.

### 3.3 Glass
- Add **BlurView** by Dimezis (`com.github.Dimezis:BlurView`) — add `maven { url 'https://jitpack.io' }` to `dependencyResolutionManagement.repositories` in `settings.gradle`. Use the newest version that resolves and builds here; note it in DECISIONS.md.
- Build one reusable component: `views/GlassPanel` (a `FrameLayout` wrapping `BlurView` + rounded outline + `lp_glass` overlay + `lp_glass_stroke` border), configurable corner radius via a custom attribute. Every glass element in the app uses it (cards, chips, nav bar, circle buttons, search field) — or a lighter variant (`lp_glass` fill + stroke without blur) for small/repeated items like chips and list rows, where live blur would be wasteful.
- If BlurView cannot be made to work, fall back to the non-blurred translucent variant everywhere, and say so in DECISIONS.md. The app must still look right.

### 3.4 Background photos
- Create named drawables so photos can be swapped later without touching code:
  - `res/drawable/bg_lamplight.jpg`: copy of `new_open.jpeg` (light)
  - `res/drawable-night/bg_lamplight.jpg`: copy of `book.jpeg` (dark)
  - (Optionally a second pair `bg_lamplight_alt` for Stats; reuse the same photos for now.)
- Each main screen: an `ImageView` (`centerCrop`, positioned like the mockups) under a gradient **scrim** view (`lp_scrim_top` → transparent → `lp_scrim_bottom`, positions as in the mockup files) so text always stays readable.
- Library uses the same photo **blurred** (RenderEffect blur 28dp on API 31+; on older APIs a pre-downscaled bitmap blurred once with a small Java stack-blur helper you write in `helperclasses/BlurHelper.java`, cached in memory), with a flat overlay at ~45% (dark) / ~62% (light) of `lp_background`.
- Book detail backdrop: the **book's own cover**, blurred the same way and dimmed (dark) or washed out (light), with a radial tint taken from the cover's dominant colour (`androidx.palette:palette`). Fallback when no cover: the generated cover colour.
- Radu will replace the photos with higher-resolution ones later. Keep all photo use going through `bg_lamplight*` resources. Downscale the photo to screen size before blurring (never blur full-res bitmaps).
- Remove drawables that become unused (old backgrounds, old button PNGs) at the end, after verifying nothing references them (`grep` + lint `UnusedResources`).

### 3.5 Icons
- Replace the PNG icons (`add`, `delete`, `edit`, `filter`, `filterapplied`, `plus`, `scanner`, `search`) with vector drawables `ic_*.xml`: 24dp, 1.8dp stroke, round caps, tinted via `?attr`/colour state lists. Shapes as in the mockups' inline SVGs (home, library/books, scan-barcode, stats bars, settings gear, search, filter sliders, back chevron, more dots, check, plus, edit pencil, trash, share/export, import).

---

## 4. Shared components

### 4.1 Bottom navigation (floating glass pill)
- `layout/view_bottom_nav.xml` included in every top-level screen: GlassPanel, radius 34dp, height 68dp, margins 16dp sides / 22dp bottom (+ navigation bar inset).
- Items: **Home** · **Library** · **[Scan]** · **Stats** · **More**. Icon 22dp above a 10sp label. Active = `lp_accent`, inactive = `lp_on_background_muted`. Center Scan = 52dp circle, `lp_primary_button` fill, `lp_on_primary_button` icon, no label (content description "Add a book").
- Implement the logic once in a helper (e.g. `BottomNavController` or in `AbstractActivity`): each top-level activity declares which tab it is; tapping another tab starts that activity with `FLAG_ACTIVITY_REORDER_TO_FRONT` (or clear-top for Home) and no transition flash (`overridePendingTransition(0,0)` or a short fade). Back from a top-level screen goes to Home; back on Home exits.
- Content scrolling under the bar gets bottom padding so the last item is reachable.

### 4.2 Add-book sheet (the Scan button)
- Tapping Scan opens a glass **bottom sheet** with two large options: **Scan barcode** (primary) and **Add manually**.
- Scan barcode runs the existing ZXing flow (`CaptureAct`) and then the existing `BookLookupOrchestrator` with its progress dialog, then opens `AddBookActivity` pre-filled, exactly like today. Today this flow lives in `ViewBooksActivity`: **move it into a reusable class** (e.g. `helperclasses/ScanFlow.java`, using the Activity Result API) so it works from any screen. Keep cancel behaviour and all callbacks identical.
- Add manually opens `AddBookActivity` empty.

### 4.3 Glass chips
- Pill chips (radius 18dp, padding 8×16dp, 13sp semibold): unselected = glass + `lp_on_background`; selected = `lp_primary_button` + `lp_on_primary_button`. Counts inside chips in `lp_accent`. Use for filters and shelves.

### 4.4 Buttons
- Primary: pill (radius 26dp, height 52dp), `lp_primary_button` / `lp_on_primary_button`, Manrope Bold 14sp.
- Secondary: glass pill, `lp_on_background` text.
- Danger: `lp_danger_container` fill, `lp_danger` text, 1dp border in danger at 35%.
- Circle icon button: 44dp glass circle (back, search, more).
- All Material buttons/inputs restyled via theme attrs so old dialogs inherit the look.

### 4.5 Dialogs & sheets
- `MaterialAlertDialog` theme overlay: `lp_background`-based surface, 24dp radius, Cormorant title, Manrope body, accent text buttons. Applies to delete confirmations, the lookup progress dialog (`dialog_lookup_progress.xml` restyled: serif title "Looking up your book…", the current source name in muted text, an indeterminate amber progress bar, glass Cancel button), import/export results, etc.
- Bottom sheets: top corners 28dp, glass or `lp_background` surface, drag handle.

### 4.6 Generated placeholder cover
- `views/BookCoverView` (or a `Drawable`): when a book has no image, draw a cover with a background colour picked deterministically from the title hash (palette: `#2F3F52 #8C5A3C #B9433C #4E6B3A #5E6A4A #6B4E71 #3E5C5C #7A5A2F`), title in Cormorant SemiBold (white, up to 3 lines, auto-size), author in Manrope uppercase 8–9sp at the bottom, spine line on the left. Exactly like the mockup covers.
- One component shows any cover (real image via Picasso `fit().centerCrop()` with rounded corners, or the placeholder) with the book shape + shadow. Use it everywhere a cover appears.

---

## 5. Screens

Top-level screens (with bottom nav): Home, Library, Stats, More/Settings. Others open on top with a back circle button and no bottom nav.

### 5.1 Home (`AdministrationActivity`, stays the launcher)
Mockups: `Main.dc.html` (dark), `AL-Home.dc.html` (light).
- Photo background + scrim (photo visible in the top ~45%).
- Header: overline greeting by time of day ("Good morning / Good afternoon / Good evening" + `, <name>` if a name is set in Settings) in `lp_accent`; title "Your library" (Display italic 46sp); circle Search button on the right → opens Library with the search field focused.
- ~76dp of breathing room showing the photo, then a **glass summary card**: big total (`84` + "books on your shelves"), "29% read" in accent on the right, 4dp progress bar, a row "25 read · 59 waiting · 3 lent out". All numbers live from `Database` (total, read, lent; waiting = total − read).
- **Recently added**: section title + "See all" (→ Library). Horizontal `RecyclerView` of the newest books (highest id first, up to 10) as 104×156dp covers; tap → book detail. Add a parameterized `Database.getRecentBooks(int limit)`.
- **Shelves**: section title + wrapping glass chips, one per category with its count (largest first, show top 4 + "+N more" chip). Tap a shelf → Library filtered to that category. "+N more" → Categories screen.
- Empty library state: friendly serif message "Your shelves are empty" + primary button "Scan your first book".

### 5.2 Library (`ViewBooksActivity`)
Mockups: `A-Library.dc.html`, `AL-Library.dc.html`.
- Blurred photo background + overlay.
- Header: "Library" (Display italic 40sp) + "84 books" (muted, live count of the current result).
- Search row: glass pill text field (48dp, search icon, hint "Title, author or ISBN") + glass circle filter button opening the existing `FilterBottomSheet`, restyled (glass/lamplight look, chips instead of radio buttons where simple, primary "Apply" button). Filter icon shows an amber dot when filters are active. Keep the filter logic; keep search accent-insensitive as it is now.
- Quick filter chips (horizontal scroll): All · Unread · Read · Lent · one chip per category. They combine with the sheet's filters sensibly (chips set the same filter state the sheet uses).
- Grid: `RecyclerView` + `GridLayoutManager(3)`, gap 20dp vertical / 12dp horizontal. Item: cover (full column width, 2:3 aspect), then title (Manrope Bold 12sp, max 2 lines), then author (or category when no author) 11sp muted. Small status markers on the cover's bottom-right corner: a check for read, a small "lent" tag for lent books.
- Replace `BookView` with a proper `RecyclerView.Adapter` (`BookGridAdapter`) + ViewHolder layout. Use `ListAdapter`/`DiffUtil` if convenient.
- Empty result: muted message "No books match" + "Clear filters" text button.
- Opening with an extra `EXTRA_CATEGORY` pre-selects that category chip; `EXTRA_FOCUS_SEARCH` focuses search and opens the keyboard.

### 5.3 Book detail (`ViewOneBookActivity`)
Mockups: `A-Book.dc.html`, `AL-Book.dc.html`.
- Backdrop: the book's cover blurred and tinted (3.4). No bottom nav.
- Top row: glass circle Back, glass circle More (menu: Edit, Delete, Share title+author as text).
- Centered big cover 148×222dp with a strong shadow.
- Title (Cormorant Medium 34sp, centered, up to 3 lines), author below (muted 14sp).
- Status chips row: **Read** · **Lend** · **eBook**: toggle chips; selected state = primary style with a check. Toggling Read/eBook saves immediately via the existing `Database.updateBook(...)` (pass all other fields unchanged). Lend opens a small sheet asking "Lent to" (name field) and saves `lent=true`, `lentTo=name`; when lent, the chip reads "Lent to <name>" and tapping it offers "Mark as returned".
- Glass info card: 3-column grid of label/value pairs: Shelf, Pages, Copies, Publisher (span 2), Year. Labels 10sp uppercase muted with 0.12 letter spacing; values Manrope Bold 14sp. Hide fields that are empty (don't show "0" pages or blank publisher). Show ISBN only if present.
- "About" section (Cormorant 22sp) + description (13sp, line spacing 1.55): collapsed to 4 lines with a "More" toggle.
- Bottom buttons pinned: **Edit** (secondary glass) and **Delete** (danger, with a confirmation dialog). Keep existing edit/delete behaviour.

### 5.4 Add / edit book (`AddBookActivity`)
No mockup; design it in the same language:
- Background: blurred photo (like Library). Header: circle Back + title "New book" / "Edit book" (Display italic 34sp) + a primary **Save** pill in the top-right *and* a full-width Save button at the bottom.
- Top section: the cover (BookCoverView, 120×180) on the left with a small glass "Change cover" button under it (uses the existing image-pick logic + `CoverStore`); on the right, Title and Author fields.
- Fields as glass outlined inputs (Material `TextInputLayout` restyled: glass fill, 16dp radius, no underline, floating label in muted, accent focus stroke): Title, Author, Shelf (exposed dropdown of categories + "New shelf…" item that opens the add-category sheet), Description (multi-line), Publisher, Published date (date picker, as now), Pages (number), Copies (number, default 1).
- Toggles row: Read · eBook · Lent (chips); when Lent is on, a "Lent to" field appears.
- When opened from a scan, show a small glass banner at the top: "Found via <source>. Check the details and save." Use the source name if the orchestrator exposes it; otherwise just "Details filled from the ISBN."
- Keep all validation, the duplicate check, and save logic exactly as now. Only the UI changes.

### 5.5 Stats (`StatsActivity`)
Mockups: `A-Stats.dc.html`, `AL-Stats.dc.html`.
- Photo background (top of photo visible) + scrim.
- Title "Reading life" (Display italic 40sp).
- Glass hero card: ring chart (custom `RingProgressView`: 10dp stroke, `lp_glass_track` track, `lp_accent_fill` progress, round cap, percent in the centre in Cormorant SemiBold 38sp) + big total "84 / books in the library" + "25 read · 59 to go" in accent. Animate the ring from 0 on first show (600ms, decelerate).
- Row of 3 glass tiles: Read, Lent out, eBooks (big Cormorant number + label).
- Glass "By shelf" card: one row per category, sorted by count desc: name (132dp column), a 6dp amber bar proportional to the largest shelf, the count right-aligned. Add `Database.getCategoryCounts()` (parameterized/aggregate SQL) if there isn't one.
- Remove the EazeGraph and nineoldandroids dependencies once nothing uses them.

### 5.6 Categories / Shelves (`ViewCategoriesActivity`)
- Title "Shelves" with a back button (opened from Home's "+N more" and from Settings). Blurred photo background.
- List of glass rows (radius 18dp, 64dp tall): shelf name in Cormorant Medium 22sp, count on the right in accent, small chevron. Tap → Library filtered by that shelf. Long-press or a trailing "more" button → Rename (if supported by the existing data layer; otherwise skip rename) / Delete (only when empty, using the existing `hasBooksInCategory` check, with the same message as now when not empty).
- Floating primary "+ New shelf" pill bottom-right → **add-category bottom sheet** (one text field + Save), using the existing `addNewCategory`. This replaces `AddCategoryActivity`: remove that activity, its layout and manifest entry once nothing navigates to it. Keep the same validation as the old screen.

### 5.7 More / Settings (`ImportExportActivity` → rename to `SettingsActivity`; update manifest and all references)
Top-level screen with bottom nav ("More" tab). Blurred photo background. Title "Settings".
Glass grouped sections:
1. **Appearance**: segmented control: System · Light · Dark (applies immediately via `AppCompatDelegate`, saved in prefs). A "Your name" text field (used in the Home greeting; optional).
2. **Library**: "Shelves" row → Categories screen.
3. **Backup**: "Export library (ZIP with covers)" and "Import from ZIP or CSV" rows, with the *existing* export/import logic and messages, just restyled (icon, title, one-line muted description).
4. **About**: app version (from `BuildConfig.VERSION_NAME`), "Fonts: Cormorant Garamond & Manrope (SIL OFL)".

### 5.8 Other leftovers
- `MainActivity`: not the launcher anymore. Leave it compiling; restyle only if it's trivial, otherwise leave it.
- `CategoryView` custom view: replace with the new row layout/adapter if Categories needs it; delete unused classes at the end.
- App icon: keep the current launcher icon.
- Update `strings.xml`: move all user-visible text you touch into string resources.

---

## 6. Quality bar
- Every screen must look right in **both light and dark**: check each layout for hard-coded colours (there should be none outside the colour resources and the placeholder-cover palette).
- Text on photos is always over a scrim or glass. Nothing important sits directly on a busy part of the photo.
- Scroll containers: use `NestedScrollView` / RecyclerView so content never gets cut on small phones (360×640dp) or with large font settings. Test the layouts mentally at 360dp width: the 3-column grid and the stats rows must fit.
- No jank: no blur on scroll per frame except BlurView's own; blur backgrounds once per screen and cache.
- Accessibility: content descriptions on icon-only buttons, 44dp touch targets, chips are real checkable views.
- Keep existing features working: scan + lookup + cancel, add, edit, delete, duplicate check, filters, search, categories add/delete, import, export, stats numbers.

---

## 7. Phases (commit after each, build must pass)

1. **Spec in repo + foundation**: commit `.claude/` as is (first commit on the branch); then colours (light/night), theme, `MyBooksApp` + theme mode, edge-to-edge, fonts, text appearances, BlurView + `GlassPanel`, background drawables, vector icons, BlurHelper.
2. **Navigation shell**: bottom nav, `AbstractActivity` changes, Scan sheet + `ScanFlow` extracted from `ViewBooksActivity`.
3. **Home**.
4. **Library**: grid adapter, chips, restyled `FilterBottomSheet`.
5. **Book detail**: BookCoverView/placeholder cover, palette backdrop, status chips, lend sheet.
6. **Add/Edit book**.
7. **Stats**: RingProgressView, shelf bars, remove EazeGraph.
8. **Shelves + Settings**: Categories screen, add-category sheet, SettingsActivity, remove AddCategoryActivity.
9. **Dialogs & polish**: lookup progress dialog, alert dialog theme, empty states, unused resources/classes cleanup, lint, final full build (+ installDebug if a device is connected).

## 8. When you finish
- Write `.claude/redesign/DECISIONS.md`: every decision you took on your own, library versions, anything you couldn't do and why, and a short "How to swap the background photos" note (replace `res/drawable/bg_lamplight.jpg` and `res/drawable-night/bg_lamplight.jpg`; portrait, ≥1080×1920).
- Commit it. Make sure `git status` is clean, the branch is `redesign/lamplight`, and **nothing was pushed**.
- Print a short summary for Radu: what changed per screen, how to switch Light/Dark (Settings → Appearance), and how to run it from Android Studio (select the `redesign/lamplight` branch, Run ▶ `app`).
