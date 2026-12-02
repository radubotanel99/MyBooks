package com.firstapp.app.helperclasses.lookup;

import android.content.Context;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import com.firstapp.app.helperclasses.ImageDownloaderTask;
import com.firstapp.app.objects.Author;
import com.firstapp.app.objects.Book;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class OpenLibrarySource implements BookLookupSource {

    private final Context context;

    public OpenLibrarySource(Context context) {
        this.context = context;
    }

    @Override
    public void lookup(String isbn, BookLookupCallback callback) {
        String url = "https://openlibrary.org/api/books?bibkeys=ISBN:" + isbn + "&format=json&jscmd=data";
        RequestQueue queue = Volley.newRequestQueue(context);

        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET, url, null,
                response -> {
                    JSONObject bookData = response.optJSONObject("ISBN:" + isbn);
                    if (bookData == null) {
                        callback.onNotFound();
                        return;
                    }

                    String title = bookData.optString("title");
                    String author = parseAuthors(bookData);
                    String publisher = parsePublisher(bookData);
                    String publishedDate = bookData.optString("publish_date");
                    String description = parseDescription(bookData);
                    int pageCount = bookData.optInt("number_of_pages");

                    JSONObject cover = bookData.optJSONObject("cover");
                    String imagePath = downloadCover(cover, title, isbn);

                    callback.onBookFound(new Book(0, title, new Author(author), description,
                            1, "", null, publishedDate, publisher, pageCount, isbn,
                            false, false, false, imagePath));
                },
                error -> callback.onNotFound()
        );

        queue.add(request);
    }

    private String parseAuthors(JSONObject bookData) {
        try {
            JSONArray authors = bookData.getJSONArray("authors");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < authors.length(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(authors.getJSONObject(i).optString("name"));
            }
            return sb.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    private String parsePublisher(JSONObject bookData) {
        try {
            return bookData.getJSONArray("publishers").getJSONObject(0).optString("name");
        } catch (JSONException e) {
            return "";
        }
    }

    private String parseDescription(JSONObject bookData) {
        Object notes = bookData.opt("notes");
        if (notes instanceof String) return (String) notes;
        if (notes instanceof JSONObject) return ((JSONObject) notes).optString("value");
        return "";
    }

    private String downloadCover(JSONObject cover, String title, String isbn) {
        if (cover == null) return "";
        String imageUrl = cover.optString("medium");
        if (imageUrl.isEmpty()) imageUrl = cover.optString("large");
        if (imageUrl.isEmpty()) return "";
        new ImageDownloaderTask(context.getApplicationContext()).execute(imageUrl, title, isbn);
        return context.getFilesDir() + "/books_Images/" + title + isbn + ".png";
    }
}
