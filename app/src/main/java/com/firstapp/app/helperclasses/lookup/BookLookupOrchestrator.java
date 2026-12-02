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
                boolean hasCover = book.getImagePath() != null && !book.getImagePath().isEmpty();
                if (hasCover || source == webSearch) {
                    callback.onBookFound(book);
                    return;
                }
                // Keep this source's details, but look on the web for the missing cover.
                webSearch.findCover(isbn, imageUrl -> {
                    if (!imageUrl.isEmpty()) {
                        book.setImagePath(CoverStore.download(context.getApplicationContext(), imageUrl));
                    }
                    callback.onBookFound(book);
                });
            }

            @Override
            public void onNotFound() {
                tryNext(isbn, index + 1, callback);
            }
        });
    }
}
