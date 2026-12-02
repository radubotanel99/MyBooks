package com.firstapp.app.helperclasses.lookup;

import android.content.Context;

import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.firstapp.app.helperclasses.ImageDownloaderTask;
import com.firstapp.app.objects.Author;
import com.firstapp.app.objects.Book;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class ClbSource implements BookLookupSource {

    private static final String SEARCH_URL = "https://www.clb.ro/cauta/";
    private static final String BASE_URL = "https://www.clb.ro";

    private final Context context;

    public ClbSource(Context context) {
        this.context = context;
    }

    @Override
    public void lookup(String isbn, BookLookupCallback callback) {
        RequestQueue queue = Volley.newRequestQueue(context);
        StringRequest searchRequest = new StringRequest(com.android.volley.Request.Method.GET, SEARCH_URL + isbn,
                html -> {
                    try {
                        String productUrl = parseProductUrl(html);
                        if (productUrl == null) {
                            callback.onNotFound();
                            return;
                        }
                        fetchProductPage(productUrl, isbn, queue, callback);
                    } catch (Exception e) {
                        callback.onNotFound();
                    }
                },
                error -> callback.onNotFound()
        );
        queue.add(searchRequest);
    }

    private void fetchProductPage(String url, String isbn, RequestQueue queue, BookLookupCallback callback) {
        StringRequest productRequest = new StringRequest(com.android.volley.Request.Method.GET, url,
                html -> {
                    try {
                        Book book = parseBook(html, isbn);
                        if (book == null) {
                            callback.onNotFound();
                        } else {
                            callback.onBookFound(book);
                        }
                    } catch (Exception e) {
                        callback.onNotFound();
                    }
                },
                error -> callback.onNotFound()
        );
        queue.add(productRequest);
    }

    private String parseProductUrl(String html) {
        try {
            Document doc = Jsoup.parse(html);
            Element link = doc.selectFirst("a[href*=--p][href$=.html]");
            if (link == null) return null;
            String href = link.attr("href");
            if (href.isEmpty()) return null;
            return href.startsWith("http") ? href : BASE_URL + href;
        } catch (Exception e) {
            return null;
        }
    }

    private Book parseBook(String html, String isbn) {
        try {
            Document doc = Jsoup.parse(html);

            String title = text(doc.selectFirst("h1"));
            if (title.isEmpty()) return null;

            String author = text(doc.selectFirst("a[href*=/toate-produsele/filtre/autor-]"));
            String publisher = text(doc.selectFirst("a[href*=ft_pr_producator]"));
            String description = parseDescription(doc);
            int pageCount = parsePageCount(doc);
            String imagePath = downloadCover(doc, title, isbn);

            return new Book(0, title, new Author(author), description,
                    1, "", null, "", publisher, pageCount, isbn,
                    false, false, false, imagePath);
        } catch (Exception e) {
            return null;
        }
    }

    private String parseDescription(Document doc) {
        try {
            for (Element el : doc.select("div, p, section")) {
                String cls = el.className().toLowerCase();
                String id = el.id().toLowerCase();
                if (cls.contains("descriere") || id.contains("descriere")
                        || cls.contains("description") || id.contains("description")) {
                    String text = el.text().trim();
                    if (!text.isEmpty()) return text;
                }
            }
        } catch (Exception ignored) {}
        return "";
    }

    private int parsePageCount(Document doc) {
        try {
            for (Element el : doc.select("td, th, li, span, div")) {
                String text = el.text();
                if (text.contains("pagini") || text.contains("Pagini")) {
                    String digits = text.replaceAll("[^0-9]", "").trim();
                    if (!digits.isEmpty()) return Integer.parseInt(digits);
                }
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private String downloadCover(Document doc, String title, String isbn) {
        try {
            Element img = doc.selectFirst("img[src*=cdn.clb.ro]");
            if (img == null) return "";
            String imageUrl = img.attr("src");
            if (imageUrl.isEmpty()) return "";
            new ImageDownloaderTask(context.getApplicationContext()).execute(imageUrl, title, isbn);
            return context.getFilesDir() + "/books_Images/" + title + isbn + ".png";
        } catch (Exception e) {
            return "";
        }
    }

    private String text(Element element) {
        try {
            return element != null ? element.text().trim() : "";
        } catch (Exception e) {
            return "";
        }
    }
}
