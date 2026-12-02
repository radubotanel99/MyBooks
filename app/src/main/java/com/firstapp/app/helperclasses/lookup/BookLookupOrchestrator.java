package com.firstapp.app.helperclasses.lookup;

import android.content.Context;

import com.firstapp.app.helperclasses.CoverStore;
import com.firstapp.app.objects.Book;

import java.util.Arrays;
import java.util.List;

/** Tries the lookup sources in order. All methods and callbacks run on the main thread. */
public class BookLookupOrchestrator {

    public interface ProgressListener {
        /** A short description of the current step, e.g. "Searching Open Library…". */
        void onProgress(String message);
    }

    private final Context context;
    private final WebSearchSource webSearch;
    private final List<BookLookupSource> sources;
    /** Bumped by every lookup and by cancel(); results of an older lookup are dropped. */
    private int currentLookup;

    public BookLookupOrchestrator(Context context) {
        this.context = context;
        webSearch = new WebSearchSource(context);
        sources = Arrays.asList(
                new GoogleBooksSource(context),
                new OpenLibrarySource(context),
                new ClbSource(context),
                webSearch
        );
    }

    public void lookup(String isbn, ProgressListener progress, BookLookupCallback callback) {
        int lookupId = ++currentLookup;
        tryNext(isbn, 0, lookupId, progress, callback);
    }

    /** Stops the running lookup: no further sources are tried and no callback is called. */
    public void cancel() {
        currentLookup++;
    }

    private void tryNext(String isbn, int index, int lookupId, ProgressListener progress,
                         BookLookupCallback callback) {
        if (lookupId != currentLookup) return;
        if (index >= sources.size()) {
            callback.onNotFound();
            return;
        }
        BookLookupSource source = sources.get(index);
        progress.onProgress("Searching " + source.name() + "…");
        source.lookup(isbn, new BookLookupCallback() {
            @Override
            public void onBookFound(Book book) {
                if (lookupId != currentLookup) return;
                // Sources return the cover's web address in imagePath (or "").
                String coverUrl = book.getImagePath() != null ? book.getImagePath() : "";
                if (!coverUrl.isEmpty() || source == webSearch) {
                    deliverWithCover(book, coverUrl, lookupId, progress, callback);
                    return;
                }
                // Keep this source's details, but look on the web for the missing cover.
                progress.onProgress("Looking for a cover on the web…");
                webSearch.findCover(isbn,
                        imageUrl -> deliverWithCover(book, imageUrl, lookupId, progress, callback));
            }

            @Override
            public void onNotFound() {
                tryNext(isbn, index + 1, lookupId, progress, callback);
            }
        });
    }

    /**
     * Downloads the cover and hands the book on only once the file is saved, so the book form can
     * show it straight away. A failed download leaves the book without a cover.
     */
    private void deliverWithCover(Book book, String coverUrl, int lookupId, ProgressListener progress,
                                  BookLookupCallback callback) {
        if (lookupId != currentLookup) return;
        if (coverUrl.isEmpty()) {
            book.setImagePath("");
            callback.onBookFound(book);
            return;
        }
        progress.onProgress("Downloading the cover…");
        CoverStore.download(context.getApplicationContext(), coverUrl, path -> {
            if (lookupId != currentLookup) {
                CoverStore.delete(context.getApplicationContext(), path); // cancelled meanwhile
                return;
            }
            book.setImagePath(path);
            callback.onBookFound(book);
        });
    }
}
