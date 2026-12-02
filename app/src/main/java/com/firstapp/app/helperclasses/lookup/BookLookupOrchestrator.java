package com.firstapp.app.helperclasses.lookup;

import android.content.Context;

import com.firstapp.app.objects.Book;

import java.util.Arrays;
import java.util.List;

public class BookLookupOrchestrator {

    private final List<BookLookupSource> sources;

    public BookLookupOrchestrator(Context context) {
        sources = Arrays.asList(
                new GoogleBooksSource(context),
                new OpenLibrarySource(context),
                new ClbSource(context)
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
        sources.get(index).lookup(isbn, new BookLookupCallback() {
            @Override
            public void onBookFound(Book book) {
                callback.onBookFound(book);
            }

            @Override
            public void onNotFound() {
                tryNext(isbn, index + 1, callback);
            }
        });
    }
}
