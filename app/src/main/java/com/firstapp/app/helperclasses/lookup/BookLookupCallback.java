package com.firstapp.app.helperclasses.lookup;

import com.firstapp.app.objects.Book;

public interface BookLookupCallback {
    void onBookFound(Book book);
    void onNotFound();
}
