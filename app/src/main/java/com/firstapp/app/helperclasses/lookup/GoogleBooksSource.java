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

import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class GoogleBooksSource implements BookLookupSource {

    private final Context context;

    public GoogleBooksSource(Context context) {
        this.context = context;
    }

    @Override
    public void lookup(String isbn, BookLookupCallback callback) {
        String url = "https://www.googleapis.com/books/v1/volumes?q=isbn:" + isbn;
        RequestQueue queue = Volley.newRequestQueue(context);

        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET, url, null,
                response -> {
                    try {
                        JSONArray items = response.getJSONArray("items");
                        JSONObject volumeInfo = items.getJSONObject(items.length() - 1)
                                .getJSONObject("volumeInfo");

                        String title = volumeInfo.optString("title");
                        String author = parseAuthors(volumeInfo);
                        String publisher = volumeInfo.optString("publisher");
                        String publishedDate = volumeInfo.optString("publishedDate");
                        String description = volumeInfo.optString("description");
                        int pageCount = volumeInfo.optInt("pageCount");

                        JSONObject imageLinks = volumeInfo.optJSONObject("imageLinks");
                        String imagePath = downloadCover(imageLinks, title, isbn);

                        callback.onBookFound(new Book(0, title, new Author(author), description,
                                1, "", null, publishedDate, publisher, pageCount, isbn,
                                false, false, false, imagePath));
                    } catch (JSONException e) {
                        callback.onNotFound();
                    }
                },
                error -> callback.onNotFound()
        );

        queue.add(request);
    }

    private String parseAuthors(JSONObject volumeInfo) {
        try {
            JSONArray authorsArray = volumeInfo.getJSONArray("authors");
            return IntStream.range(0, authorsArray.length())
                    .mapToObj(i -> {
                        try {
                            return authorsArray.getString(i);
                        } catch (JSONException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .collect(Collectors.joining(", "));
        } catch (JSONException e) {
            return "";
        }
    }

    private String downloadCover(JSONObject imageLinks, String title, String isbn) {
        if (imageLinks == null) return "";
        String imageUrl = imageLinks.optString("thumbnail");
        if (imageUrl.isEmpty()) return "";
        new ImageDownloaderTask(context.getApplicationContext()).execute(imageUrl, title, isbn);
        return context.getFilesDir() + "/books_Images/" + title + isbn + ".png";
    }
}
