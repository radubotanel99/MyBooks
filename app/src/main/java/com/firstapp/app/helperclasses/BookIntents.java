package com.firstapp.app.helperclasses;

import static com.firstapp.app.helperclasses.GeneralConstants.*;

import android.content.Context;
import android.content.Intent;

import com.firstapp.app.activities.ViewBooksActivity;
import com.firstapp.app.activities.ViewOneBookActivity;
import com.firstapp.app.objects.Book;

/** Intents shared by several screens. */
public final class BookIntents {

    private BookIntents() {}

    /** Opens the book detail screen (same extras the old book list sent). */
    public static void openBook(Context context, Book book) {
        Intent i = new Intent(context, ViewOneBookActivity.class);
        i.putExtra(ID, book.getId());
        i.putExtra(TITLE, book.getTitle());
        i.putExtra(AUTHOR, book.getAuthor().getName());
        i.putExtra(DESCRIPTION, book.getDescription());
        i.putExtra(COPIES, book.getCopies());
        i.putExtra(LENT_TO, book.getLentTo());
        i.putExtra(CATEGORY, book.getCategory().getName());
        i.putExtra(PUBLISHED_DATE, book.getPublishedDate());
        i.putExtra(PUBLISHER, book.getPublisher());
        i.putExtra(PAGE_COUNT, book.getPages());
        i.putExtra(IS_DIGITAL, book.isDigital());
        i.putExtra(IS_LENT, book.isLent());
        i.putExtra(IS_READ, book.isRead());
        i.putExtra(IMAGE, book.getImagePath());
        context.startActivity(i);
    }

    /** Opens the Library, optionally filtered to one shelf or with the search field focused. */
    public static void openLibrary(Context context, String category, boolean focusSearch) {
        Intent i = new Intent(context, ViewBooksActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if (category != null) i.putExtra(ViewBooksActivity.EXTRA_CATEGORY, category);
        if (focusSearch) i.putExtra(ViewBooksActivity.EXTRA_FOCUS_SEARCH, true);
        if (category == null && !focusSearch) i.putExtra(ViewBooksActivity.EXTRA_CLEAR_FILTERS, true);
        context.startActivity(i);
    }
}
