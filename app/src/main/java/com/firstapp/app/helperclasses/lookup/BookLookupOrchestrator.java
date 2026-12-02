package com.firstapp.app.helperclasses.lookup;

import android.content.Context;

import com.firstapp.app.helperclasses.CoverStore;
import com.firstapp.app.objects.Book;

import java.util.Arrays;
import java.util.List;

public class BookLookupOrchestrator {

    private final Context context;
    private final WebSearchSource webSearch;
    private final List<BookLookupSource> sources;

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

    public void lookup(String isbn, BookLookupCallback callback) {
        tryNext(isbn, 0, callback);
    }

    private void tryNext(String isbn, int index, BookLookupCallback callback) {
        if (index >= sources.size()) {
            callback.onNotFound();
            return;
        }
        BookLookupSource source = sources.get(index);
        source.lookup(isbn, new BookLookupCallback() {
            @Override
            public void onBookFound(Book book) {
                // Sources return the cover's web address in imagePath (or "").
                String coverUrl = book.getImagePath() != null ? book.getImagePath() : "";
                if (!coverUrl.isEmpty() || source == webSearch) {
                    deliverWithCover(book, coverUrl, callback);
                    return;
                }
                // Keep this source's details, but look on the web for the missing cover.
                webSearch.findCover(isbn, imageUrl -> deliverWithCover(book, imageUrl, callback));
            }

            @Override
            public void onNotFound() {
                tryNext(isbn, index + 1, callback);
            }
        });
    }

    /**
     * Downloads the cover and hands the book on only once the file is saved, so the book form can
     * show it straight away. A failed download leaves the book without a cover.
     */
    private void deliverWithCover(Book book, String coverUrl, BookLookupCallback callback) {
        if (coverUrl.isEmpty()) {
            book.setImagePath("");
            callback.onBookFound(book);
            return;
        }
        CoverStore.download(context.getApplicationContext(), coverUrl, path -> {
            book.setImagePath(path);
            callback.onBookFound(book);
        });
    }
}
