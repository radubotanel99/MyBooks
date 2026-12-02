package com.firstapp.app.helperclasses.lookup;

public interface BookLookupSource {
    void lookup(String isbn, BookLookupCallback callback);
}
