# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build Commands

All commands run from the project root via Gradle wrapper:

```bash
# Debug build
./gradlew assembleDebug

# Release build
./gradlew assembleRelease

# Run unit tests
./gradlew test

# Run instrumented (on-device) tests
./gradlew connectedAndroidTest

# Run a single test class
./gradlew test --tests "com.firstapp.app.ExampleUnitTest"

# Lint
./gradlew lint
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

SDK levels: compileSdk 33, minSdk 24, targetSdk 31 (Java, no Kotlin). The only tests are the generated `ExampleUnitTest` / `ExampleInstrumentedTest` stubs, so there is no real test coverage to rely on.

The app is developed and deployed via **Android Studio**. Connect a device or start an emulator, then run the `app` configuration.

## Architecture

### Data flow
`Activity` → `Database` (singleton facade) → `BookManager` / `CategoryManager` (singleton helpers) → `SQLiteDatabase`

`Database.java` is the single entry point for all persistence — activities never touch `BookManager` or `CategoryManager` directly. Both managers are stateless helpers instantiated once; `Database` holds the `SQLiteOpenHelper` lifecycle.

### Database schema (file `library`, v9)
Two tables:
- `book` — id, title, author, description, copies, lentTo, category (FK → category.id), published_date, publisher, pages, isbn, digital, lent, read, image
- `category` — id, name

Schema migrations live in `Database.onUpgrade`. Note: `isbn` is never written from the UI — `addNewBook` and `updateBook` always store an empty string for it; ISBN is only used during barcode-scan autofill (see the lookup sources below).

### Activity navigation
- `AdministrationActivity` — launcher/home screen, entry point to all sections (`MainActivity` is the former launcher and is no longer the entry point)
- `AbstractActivity` — base class for all activities; sets the custom action bar with a title button that navigates back to `AdministrationActivity`
- `ViewBooksActivity` — book list with filter sheet (`FilterBottomSheet`) and search
- `ViewOneBookActivity` — detail + edit/delete
- `AddBookActivity` — add/edit form; receives an optional `Book` extra (`BOOK_TO_EDIT`) pre-populated from barcode scan
- `StatsActivity` — charts using EazeGraph; queries aggregate counts (total, read, digital, lent) from `Database`
- `ImportExportActivity` — export via `ZipExporter` (Downloads/books.zip: `books.csv` with an `image` column + `images/<bookId>.jpg`); import via `ZipImporter`, which accepts that ZIP or a plain CSV (sniffs the `PK` header) and hands rows to `CSVReaderHelper` (RFC 4180 parsing; matches existing books on title+author+category+publisher and updates them, replacing the cover when the ZIP has one)

### External integrations
- **Barcode scanning** — `CaptureAct` (ZXing wrapper) returns an ISBN string; `ViewBooksActivity` passes it to `BookLookupOrchestrator`, which tries sources in order, falling through on `onNotFound`: `GoogleBooksSource` (Google Books API) → `OpenLibrarySource` (Open Library API) → `ClbSource` (scrapes the clb.ro search and product pages with Jsoup; brittle if the site's HTML changes) → `WebSearchSource` (searches the ISBN with Tavily, then DuckDuckGo's HTML page as backup, reads result pages that contain the ISBN via their schema.org JSON-LD / Open Graph tags, collects up to 3 good pages (data + cover) and picks the one whose title most others agree with, filling its gaps from them; runs on a background executor with Jsoup). When an earlier source finds a book without a cover, the orchestrator asks `WebSearchSource.findCover` for one. The other sources use Volley. API keys (`GOOGLE_BOOKS_API_KEY`, `TAVILY_API_KEY`) come from the git-ignored `local.properties` into `BuildConfig`; an empty key is skipped. The Google key cannot use an Android-app restriction (Books API then denies every request). Each source calls back with a pre-filled `Book` whose `imagePath` holds the cover's web address (or ""); the orchestrator then downloads it via `CoverStore.download` (`ImageDownloaderTask`, AsyncTask) and passes the book on only once the file is saved (path, or "" on failure), so `AddBookActivity` can show the cover immediately. While a lookup runs, `ViewBooksActivity` shows a progress dialog (`dialog_lookup_progress.xml`) fed by the orchestrator's `ProgressListener` (each source's `name()`); its Cancel calls `BookLookupOrchestrator.cancel()`, which drops all later results. `ViewBooksActivity` then launches `AddBookActivity`. New lookup sources implement `BookLookupSource` and are registered in `BookLookupOrchestrator`. All lookup code lives in `helperclasses/lookup/`.
- **Images** — `CoverStore` owns cover files in `filesDir/books_Images/`: new covers are `<uuid>.jpg` (JPEG q85); older ones may still be title-named PNGs. The DB `image` column stores the absolute path. Always create, import and delete covers through `CoverStore`; `AddBookActivity` writes a file only when the user picks an image, and deletes the cover it replaces. Picasso/BitmapFactory load covers from the stored path.

### Custom views
`BookView` and `CategoryView` are custom `View` subclasses used as card items in lists. `FilterBottomSheet` is a `BottomSheetDialogFragment` for filtering the book list.

### Known quirks
- `getFilteredBooks` builds raw SQL by string concatenation (no parameterization for author/category values) — avoid extending this pattern.
- `BookManager.getInstance()` synchronizes on `CategoryManager.class` by mistake (copy-paste bug) — harmless but worth noting.
- `Database.addNewBook` opens a `getReadableDatabase()` for a write operation — SQLite silently upgrades it, but prefer `getWritableDatabase()` for writes.
- **Scanning a book you already own (known, not fixed yet):**
  - The lookup never checks the database first, so it searches every source (possibly a Tavily search and a cover download) even for a book you own.
  - A scanned book has id 0, so saving goes through `addBook()`, never `updateBook()`. Existing books are never updated from a scan, and their copies count is not increased.
  - The only duplicate check is `getDuplicate(title, author, publisher, pages)`: an exact, case- and diacritic-sensitive match on all four fields. On a match, the save is refused ("You already have this book!"). Any difference (another source's author spelling, an edited title, a different page count) adds a second copy of the book.
  - The ISBN is known at scan time but never saved (see the schema note), so it cannot be used to recognise the book.
  - When the save is refused, the cover downloaded for the scan stays in `books_Images/`, unused.
  - Suggested fix (not decided yet): save the ISBN for scanned books; right after a scan, check the library by ISBN, or by title + author ignoring case and diacritics, before any lookup. On a match, offer: open the existing book / add another copy (copies + 1) / cancel.
