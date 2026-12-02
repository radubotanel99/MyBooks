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
