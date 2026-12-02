package com.firstapp.app.helperclasses.lookup;

/**
 * A place to look up a book by ISBN. A found book carries its cover's web address (or "") in
 * imagePath; {@link BookLookupOrchestrator} downloads it and replaces it with the local file path.
 */
public interface BookLookupSource {
    /** Shown to the user while this source is searched: "Searching " + name() + "…". */
    String name();

    void lookup(String isbn, BookLookupCallback callback);
}
