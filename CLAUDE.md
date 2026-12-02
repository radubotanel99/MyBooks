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

### Database schema (`library.db`, v9)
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
- `ImportExportActivity` — CSV round-trip via `CsvExporter` / `CsvImporter`

### External integrations
- **Barcode scanning** — `CaptureAct` (ZXing wrapper) returns an ISBN string; `ViewBooksActivity` passes it to `BookLookupOrchestrator`, which tries sources in order, falling through on `onNotFound`: `GoogleBooksSource` (Google Books API) → `OpenLibrarySource` (Open Library API) → `ClbSource` (scrapes the clb.ro search and product pages with Jsoup; brittle if the site's HTML changes). All network calls use Volley. Each source downloads the cover thumbnail with `ImageDownloaderTask` (AsyncTask), saves it under `filesDir/books_Images/<title><isbn>.png`, and calls back with a pre-filled `Book`. `ViewBooksActivity` then launches `AddBookActivity`. New lookup sources implement `BookLookupSource` and are registered in `BookLookupOrchestrator`. All lookup code lives in `helperclasses/lookup/`.
- **Images** — Picasso loads cover images from the saved local path in `ViewOneBookActivity` and list items.

### Custom views
`BookView` and `CategoryView` are custom `View` subclasses used as card items in lists. `FilterBottomSheet` is a `BottomSheetDialogFragment` for filtering the book list.

### Known quirks
- `getFilteredBooks` builds raw SQL by string concatenation (no parameterization for author/category values) — avoid extending this pattern.
- `BookManager.getInstance()` synchronizes on `CategoryManager.class` by mistake (copy-paste bug) — harmless but worth noting.
- `Database.addNewBook` opens a `getReadableDatabase()` for a write operation — SQLite silently upgrades it, but prefer `getWritableDatabase()` for writes.
